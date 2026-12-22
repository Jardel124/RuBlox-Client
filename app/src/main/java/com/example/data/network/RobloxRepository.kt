package com.example.data.network

import com.example.data.model.AuthMethod
import com.example.data.model.HomeCatalog
import com.example.data.model.RobloxGame
import com.example.data.model.RobloxUserProfile
import com.example.data.model.StoredSession
import com.example.data.security.RobloxDomainValidator
import com.example.data.security.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

sealed class RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>()
    data class Error(val message: String, val isAuthError: Boolean = false) : RepoResult<Nothing>()
}

data class PaginatedResult<T>(
    val items: List<T>,
    val nextToken: String? = null,
)

/**
 * Handles authentication validation, real live game catalog, votes/ratings, and game search.
 */
class RobloxRepository(
    private val api: RobloxApiService,
    private val sessionStore: SecureSessionStore,
) {
    private val sessionId: String = UUID.randomUUID().toString()

    suspend fun loadSavedSession(): StoredSession? = sessionStore.loadSession()

    suspend fun persistSession(session: StoredSession) {
        sessionStore.saveSession(session)
    }

    suspend fun clearSavedSession() {
        sessionStore.clearSession()
        RobloxNetworkModule.clearCsrfToken()
        RobloxDomainValidator.clearWebViewRobloxCookies()
    }

    suspend fun authenticateAndFetchProfile(
        rawCookie: String,
        method: AuthMethod,
        persist: Boolean = true,
    ): RepoResult<Pair<StoredSession, RobloxUserProfile>> = withContext(Dispatchers.IO) {
        val cleanCookie = RobloxDomainValidator.sanitizeCookieInput(rawCookie)
            ?: return@withContext RepoResult.Error(
                message = "Formato de cookie inválido. Verifique o valor informado.",
                isAuthError = true,
            )

        try {
            val cookieHeader = ".ROBLOSECURITY=$cleanCookie"
            val authResp = api.getAuthenticatedUser(cookieHeader)

            if (authResp.code() == 401 || authResp.code() == 403) {
                return@withContext RepoResult.Error(
                    message = "Sessão inválida ou expirada. O Roblox recusou a autorização.",
                    isAuthError = true,
                )
            }
            if (!authResp.isSuccessful) {
                return@withContext RepoResult.Error(
                    message = "Roblox respondeu com erro (${authResp.code()}). Tente novamente.",
                )
            }

            val authBody = authResp.body()
            val userId = authBody?.id
            if (userId == null || userId <= 0L) {
                return@withContext RepoResult.Error(
                    message = "Não foi possível confirmar sua identidade na resposta do Roblox.",
                    isAuthError = true,
                )
            }

            val session = StoredSession(cookieValue = cleanCookie, method = method)
            if (persist) {
                sessionStore.saveSession(session)
            }

            val profile = fetchBaseProfile(
                userId = userId,
                fallbackUsername = authBody.name.orEmpty(),
                fallbackDisplayName = authBody.displayName.orEmpty(),
                authMethod = method,
            )
            RepoResult.Success(session to profile)
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao conectar ao Roblox. Verifique sua conexão.")
        } catch (_: Exception) {
            RepoResult.Error("Erro inesperado ao validar a sessão.")
        }
    }

    suspend fun fetchBaseProfile(
        userId: Long,
        fallbackUsername: String = "",
        fallbackDisplayName: String = "",
        authMethod: AuthMethod? = null,
    ): RobloxUserProfile = coroutineScope {
        val publicUserDef = async { runCatching { api.getPublicUser(userId) }.getOrNull() }
        val friendsDef = async { runCatching { api.getFriendsCount(userId) }.getOrNull() }
        val followersDef = async { runCatching { api.getFollowersCount(userId) }.getOrNull() }
        val followingDef = async { runCatching { api.getFollowingCount(userId) }.getOrNull() }
        val headshotDef = async { runCatching { api.getUserAvatarHeadshot(userId.toString()) }.getOrNull() }
        val fullAvatarDef = async { runCatching { api.getUserAvatarFull(userId.toString()) }.getOrNull() }
        val gamesDef = async { runCatching { fetchUserPublicGames(userId) }.getOrNull() }

        val publicUser = publicUserDef.await()?.body()
        val headshotUrl = headshotDef.await()?.body()?.data?.firstOrNull()?.imageUrl
        val fullAvatarUrl = fullAvatarDef.await()?.body()?.data?.firstOrNull()?.imageUrl

        RobloxUserProfile(
            userId = userId,
            username = publicUser?.name?.takeIf { it.isNotBlank() } ?: fallbackUsername,
            displayName = publicUser?.displayName?.takeIf { it.isNotBlank() }
                ?: fallbackDisplayName.ifBlank { fallbackUsername },
            description = publicUser?.description.orEmpty().trim(),
            createdIso = publicUser?.created,
            isBanned = publicUser?.isBanned ?: false,
            hasVerifiedBadge = publicUser?.hasVerifiedBadge ?: false,
            avatarHeadshotUrl = headshotUrl,
            avatarFullUrl = fullAvatarUrl ?: headshotUrl,
            friendsCount = friendsDef.await()?.body()?.count,
            followersCount = followersDef.await()?.body()?.count,
            followingCount = followingDef.await()?.body()?.count,
            authMethod = authMethod,
            createdExperiences = gamesDef.await().orEmpty(),
        )
    }

    suspend fun fetchUserPublicGames(userId: Long): List<RobloxGame> = withContext(Dispatchers.IO) {
        val resp = runCatching { api.getUserPublicGames(userId = userId, limit = 10) }.getOrNull()
            ?: return@withContext emptyList()
        val ids = resp.body()?.data.orEmpty().mapNotNull { it.id }.distinct()
        if (ids.isEmpty()) return@withContext emptyList()
        enrichUniverses(ids)
    }

    suspend fun fetchHomeCatalog(): RepoResult<HomeCatalog> = withContext(Dispatchers.IO) {
        try {
            val fromExplore = tryFetchFromExploreApi()
            if (fromExplore != null && !fromExplore.isEmpty) {
                return@withContext RepoResult.Success(fromExplore)
            }
            val fromSearch = tryFetchCatalogViaPublicSearch()
            if (!fromSearch.isEmpty) {
                return@withContext RepoResult.Success(fromSearch)
            }
            RepoResult.Error("O Roblox não retornou experiências públicas no momento. Tente novamente.")
        } catch (_: IOException) {
            RepoResult.Error("Sem conexão com o Roblox. Verifique sua internet e tente novamente.")
        } catch (_: Exception) {
            RepoResult.Error("Não foi possível carregar o catálogo público do Roblox.")
        }
    }

    private suspend fun tryFetchFromExploreApi(): HomeCatalog? = coroutineScope {
        val sortsResp = runCatching { api.getExploreSorts(sessionId = sessionId) }.getOrNull()
        val sorts = sortsResp?.body()?.sorts?.filter {
            !it.sortId.isNullOrBlank() && (it.contentType == null || it.contentType.equals("Games", ignoreCase = true))
        }.orEmpty()
        if (sorts.isEmpty()) return@coroutineScope null

        val picked = sorts.take(8)
        data class SortChunk(
            val title: String,
            val id: String,
            val universeIds: List<Long>,
            val sponsoredIds: Set<Long>,
        )

        val sortContents = picked.map { sort ->
            async {
                val rawGames = sort.games.orEmpty().ifEmpty {
                    runCatching {
                        api.getExploreSortContent(sessionId = sessionId, sortId = sort.sortId!!)
                    }.getOrNull()?.body()?.games.orEmpty()
                }
                val title = (sort.topic ?: sort.sortDisplayName ?: sort.sortId).orEmpty().lowercase()
                val sponsoredSet = rawGames.filter { it.isSponsored == true }.mapNotNull { it.universeId }.toSet()
                SortChunk(title, sort.sortId.orEmpty(), rawGames.mapNotNull { it.universeId }.distinct().take(12), sponsoredSet)
            }
        }.map { it.await() }.filter { it.universeIds.isNotEmpty() }

        if (sortContents.isEmpty()) return@coroutineScope null

        val allIds = sortContents.flatMap { it.universeIds }.distinct().take(50)
        val allSponsored = sortContents.flatMap { it.sponsoredIds }.toSet()
        val enrichedMap = enrichUniverses(allIds, allSponsored).associateBy { it.universeId }
        if (enrichedMap.isEmpty()) return@coroutineScope null

        fun pickByKeywords(keywords: List<String>, fallbackIndex: Int): List<RobloxGame> {
            val match = sortContents.firstOrNull { chunk ->
                keywords.any { kw -> chunk.title.contains(kw) || chunk.id.lowercase().contains(kw) }
            }
            val ids = match?.universeIds ?: sortContents.getOrNull(fallbackIndex)?.universeIds.orEmpty()
            return ids.mapNotNull { enrichedMap[it] }
        }

        val popular = pickByKeywords(listOf("popular", "top", "trending", "up-and-coming"), 0)
        val mostPlayed = pickByKeywords(listOf("playing", "most", "concurrent"), 1)
            .sortedByDescending { it.playing }
        val featured = pickByKeywords(listOf("featured", "fun", "choice", "highlight"), 2)
        val continueList = pickByKeywords(listOf("continue"), -1)
        val sponsoredList = pickByKeywords(listOf("sponsored"), -1).ifEmpty {
            enrichedMap.values.filter { it.isSponsored }
        }

        val recSeed = popular.firstOrNull()?.universeId ?: mostPlayed.firstOrNull()?.universeId
        val recommendations = if (recSeed != null) {
            fetchRecommendationsInternal(recSeed)
                .ifEmpty { pickByKeywords(listOf("recommend", "discover", "adventure"), 3) }
        } else {
            pickByKeywords(listOf("recommend", "discover", "adventure"), 3)
        }

        HomeCatalog(
            featured = featured.ifEmpty { popular.take(8) }.take(10),
            popular = popular.ifEmpty { mostPlayed }.take(12),
            mostPlayed = mostPlayed.ifEmpty { enrichedMap.values.sortedByDescending { it.playing } }.take(12),
            recommendations = recommendations.ifEmpty { enrichedMap.values.toList().reversed() }.take(12),
            continuePlaying = continueList.take(10),
            sponsored = sponsoredList.take(10),
        )
    }

    private suspend fun tryFetchCatalogViaPublicSearch(): HomeCatalog = coroutineScope {
        val popDef = async { searchIdsInternal("popular", null).first }
        val advDef = async { searchIdsInternal("adventure", null).first }
        val simDef = async { searchIdsInternal("simulator", null).first }
        val obbyDef = async { searchIdsInternal("obby", null).first }

        val popIds = popDef.await()
        val advIds = advDef.await()
        val simIds = simDef.await()
        val obbyIds = obbyDef.await()
        val allIds = (popIds + advIds + simIds + obbyIds).distinct().take(48)
        if (allIds.isEmpty()) {
            return@coroutineScope HomeCatalog(emptyList(), emptyList(), emptyList(), emptyList())
        }

        val map = enrichUniverses(allIds).associateBy { it.universeId }
        val popular = popIds.mapNotNull { map[it] }.ifEmpty { map.values.toList() }
        val featured = advIds.mapNotNull { map[it] }.ifEmpty { popular.take(10) }
        val mostPlayed = map.values.sortedByDescending { it.playing }.take(12)
        val recSeed = mostPlayed.firstOrNull()?.universeId
        val recs = if (recSeed != null) {
            fetchRecommendationsInternal(recSeed).ifEmpty { (simIds + obbyIds).distinct().mapNotNull { map[it] } }
        } else {
            (simIds + obbyIds).distinct().mapNotNull { map[it] }
        }

        HomeCatalog(
            featured = featured.take(10),
            popular = popular.take(12),
            mostPlayed = mostPlayed.take(12),
            recommendations = recs.ifEmpty { mostPlayed.reversed() }.take(12),
        )
    }

    suspend fun searchExperiences(
        query: String,
        pageToken: String? = null,
    ): RepoResult<PaginatedResult<RobloxGame>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext RepoResult.Success(PaginatedResult(emptyList(), null))
        try {
            val (ids, nextToken) = searchIdsInternal(clean, pageToken)
            val games = if (ids.isEmpty()) emptyList() else enrichUniverses(ids.take(24))
            RepoResult.Success(PaginatedResult(games, nextToken))
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao pesquisar experiências.")
        } catch (_: Exception) {
            RepoResult.Error("Erro ao pesquisar experiências no Roblox.")
        }
    }

    suspend fun fetchRecommendations(universeId: Long): RepoResult<List<RobloxGame>> =
        withContext(Dispatchers.IO) {
            try {
                RepoResult.Success(fetchRecommendationsInternal(universeId))
            } catch (_: IOException) {
                RepoResult.Error("Sem conexão para carregar recomendações.")
            } catch (_: Exception) {
                RepoResult.Error("Não foi possível carregar recomendações.")
            }
        }

    private suspend fun searchIdsInternal(query: String, pageToken: String?): Pair<List<Long>, String?> {
        val resp = api.omniSearch(searchQuery = query, sessionId = sessionId, pageToken = pageToken)
        if (!resp.isSuccessful) return emptyList<Long>() to null
        val body = resp.body()
        val ids = body?.searchResults.orEmpty().flatMap { group ->
            group.contents.orEmpty().mapNotNull { it.universeId }
        }.distinct()
        return ids to body?.nextPageToken
    }

    private suspend fun fetchRecommendationsInternal(universeId: Long): List<RobloxGame> {
        val resp = runCatching {
            api.getGameRecommendations(universeId = universeId, maxRows = 12)
        }.getOrNull() ?: return emptyList()
        val ids = resp.body()?.games.orEmpty().mapNotNull { it.universeId }.distinct().take(12)
        if (ids.isEmpty()) return emptyList()
        return enrichUniverses(ids)
    }

    suspend fun enrichUniverses(
        universeIds: List<Long>,
        sponsoredIds: Set<Long> = emptySet(),
    ): List<RobloxGame> = coroutineScope {
        if (universeIds.isEmpty()) return@coroutineScope emptyList()
        val unique = universeIds.distinct().take(50)
        val joined = unique.joinToString(",")

        val detailsDef = async { runCatching { api.getGamesDetails(joined) }.getOrNull() }
        val votesDef = async { runCatching { api.getGamesVotes(joined) }.getOrNull() }
        val iconsDef = async { runCatching { api.getGameIcons(joined) }.getOrNull() }
        val thumbsDef = async { runCatching { api.getGameThumbnails(joined) }.getOrNull() }

        val detailsMap = detailsDef.await()?.body()?.data.orEmpty()
            .filter { it.id != null }.associateBy { it.id!! }
        val votesMap = votesDef.await()?.body()?.data.orEmpty()
            .filter { it.id != null }.associateBy { it.id!! }
        val iconsMap = iconsDef.await()?.body()?.data.orEmpty()
            .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
            .associate { it.targetId!! to it.imageUrl!! }
        val thumbsMap = thumbsDef.await()?.body()?.data.orEmpty()
            .filter { it.universeId != null }
            .mapNotNull { entry ->
                val url = entry.thumbnails?.firstOrNull { !it.imageUrl.isNullOrBlank() }?.imageUrl
                if (url != null) entry.universeId!! to url else null
            }.toMap()

        unique.mapNotNull { id ->
            val d = detailsMap[id] ?: return@mapNotNull null
            val rootPlaceId = d.rootPlaceId ?: return@mapNotNull null
            if (rootPlaceId <= 0L) return@mapNotNull null
            val vote = votesMap[id]
            RobloxGame(
                universeId = id,
                rootPlaceId = rootPlaceId,
                name = d.name?.takeIf { it.isNotBlank() } ?: "Experiência Roblox",
                description = d.description.orEmpty().trim(),
                creatorName = d.creator?.name?.takeIf { it.isNotBlank() } ?: "Criador Roblox",
                creatorId = d.creator?.id ?: 0L,
                creatorType = d.creator?.type.orEmpty(),
                creatorVerified = d.creator?.hasVerifiedBadge ?: false,
                playing = d.playing ?: 0L,
                visits = d.visits ?: 0L,
                favorites = d.favoritedCount ?: 0L,
                genre = d.genreL1?.takeIf { it.isNotBlank() } ?: d.genre.orEmpty(),
                iconUrl = iconsMap[id],
                thumbnailUrl = thumbsMap[id],
                upVotes = vote?.upVotes,
                downVotes = vote?.downVotes,
                isSponsored = id in sponsoredIds,
            )
        }
    }
}
