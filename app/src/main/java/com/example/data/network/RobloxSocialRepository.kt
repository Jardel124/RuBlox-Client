package com.example.data.network

import com.example.data.model.FriendRequestItem
import com.example.data.model.FriendshipStatus
import com.example.data.model.PlayerPresenceType
import com.example.data.model.PresenceRequestBody
import com.example.data.model.RobloxPlayerSummary
import com.example.data.model.RobloxUserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Handles Roblox social graph: friends list, online presence, friend requests,
 * user search with pagination, friendship mutations (CSRF protected), and viewing player profiles.
 */
class RobloxSocialRepository(
    private val api: RobloxApiService,
    private val baseRepository: RobloxRepository,
) {
    suspend fun fetchFriendsWithPresence(
        userId: Long,
        cookie: String?,
    ): RepoResult<List<RobloxPlayerSummary>> = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
            val resp = api.getUserFriends(userId = userId, cookieHeader = cookieHeader)
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Não foi possível carregar amigos (${resp.code()}).")
            }
            val rawFriends = resp.body()?.data.orEmpty().filter { it.id != null }
            if (rawFriends.isEmpty()) return@withContext RepoResult.Success(emptyList())

            val ids = rawFriends.map { it.id!! }.take(100)
            val avatarsMap = fetchHeadshotsMap(ids)
            val presenceMap = fetchPresenceMap(ids, cookieHeader)

            val list = rawFriends.map { f ->
                val id = f.id!!
                val presence = presenceMap[id]
                val pType = when {
                    presence != null -> PlayerPresenceType.fromCode(presence.userPresenceType)
                    f.isOnline == true -> PlayerPresenceType.ONLINE
                    else -> PlayerPresenceType.OFFLINE
                }
                RobloxPlayerSummary(
                    userId = id,
                    username = f.name.orEmpty(),
                    displayName = f.displayName?.takeIf { it.isNotBlank() } ?: f.name.orEmpty(),
                    hasVerifiedBadge = f.hasVerifiedBadge ?: false,
                    avatarHeadshotUrl = avatarsMap[id],
                    presenceType = pType,
                    lastLocation = presence?.lastLocation,
                    currentPlaceId = presence?.placeId,
                )
            }.sortedWith(
                compareByDescending<RobloxPlayerSummary> {
                    when (it.presenceType) {
                        PlayerPresenceType.IN_GAME -> 3
                        PlayerPresenceType.ONLINE -> 2
                        PlayerPresenceType.IN_STUDIO -> 1
                        else -> 0
                    }
                }.thenBy { it.displayName.lowercase() }
            )

            RepoResult.Success(list)
        } catch (_: IOException) {
            RepoResult.Error("Sem conexão para carregar a lista de amigos.")
        } catch (_: Exception) {
            RepoResult.Error("Erro ao carregar amigos do Roblox.")
        }
    }

    suspend fun fetchIncomingFriendRequests(
        cookie: String,
    ): RepoResult<List<FriendRequestItem>> = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = ".ROBLOSECURITY=$cookie"
            val resp = api.getFriendRequests(cookieHeader = cookieHeader, limit = 25)
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Não foi possível carregar solicitações (${resp.code()}).")
            }
            val raw = resp.body()?.data.orEmpty().filter { it.id != null }
            if (raw.isEmpty()) return@withContext RepoResult.Success(emptyList())
            val avatars = fetchHeadshotsMap(raw.map { it.id!! })
            val items = raw.map { r ->
                val id = r.id!!
                FriendRequestItem(
                    userId = id,
                    username = r.name.orEmpty(),
                    displayName = r.displayName?.takeIf { it.isNotBlank() } ?: r.name.orEmpty(),
                    hasVerifiedBadge = r.hasVerifiedBadge ?: false,
                    avatarHeadshotUrl = avatars[id],
                    sentAtIso = r.friendRequest?.sentAt,
                    mutualFriendsCount = r.mutualFriendsList?.size,
                )
            }
            RepoResult.Success(items)
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao buscar solicitações.")
        } catch (_: Exception) {
            RepoResult.Error("Erro ao carregar solicitações de amizade.")
        }
    }

    suspend fun searchUsers(
        keyword: String,
        cursor: String? = null,
    ): RepoResult<PaginatedResult<RobloxPlayerSummary>> = withContext(Dispatchers.IO) {
        val clean = keyword.trim()
        if (clean.length < 2) {
            return@withContext RepoResult.Success(PaginatedResult(emptyList(), null))
        }
        try {
            val resp = api.searchUsers(keyword = clean, limit = 25, cursor = cursor)
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Erro na busca de jogadores (${resp.code()}).")
            }
            val body = resp.body()
            val raw = body?.data.orEmpty().filter { it.id != null }
            val avatars = if (raw.isEmpty()) emptyMap() else fetchHeadshotsMap(raw.map { it.id!! })
            val items = raw.map { u ->
                val id = u.id!!
                RobloxPlayerSummary(
                    userId = id,
                    username = u.name.orEmpty(),
                    displayName = u.displayName?.takeIf { it.isNotBlank() } ?: u.name.orEmpty(),
                    hasVerifiedBadge = u.hasVerifiedBadge ?: false,
                    avatarHeadshotUrl = avatars[id],
                )
            }
            RepoResult.Success(PaginatedResult(items, body?.nextPageCursor))
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao pesquisar jogadores.")
        } catch (_: Exception) {
            RepoResult.Error("Não foi possível pesquisar jogadores.")
        }
    }

    suspend fun fetchPlayerProfile(
        targetUserId: Long,
        viewerUserId: Long?,
        viewerCookie: String?,
    ): RepoResult<RobloxUserProfile> = withContext(Dispatchers.IO) {
        try {
            val profile = coroutineScope {
                val baseDef = async { baseRepository.fetchBaseProfile(userId = targetUserId) }
                val presenceDef = async {
                    val header = viewerCookie?.let { ".ROBLOSECURITY=$it" }
                    fetchPresenceMap(listOf(targetUserId), header)[targetUserId]
                }
                val statusDef = async {
                    if (viewerUserId == null || viewerCookie.isNullOrBlank()) {
                        FriendshipStatus.UNKNOWN
                    } else if (viewerUserId == targetUserId) {
                        FriendshipStatus.SELF
                    } else {
                        fetchFriendshipStatus(viewerUserId, targetUserId, viewerCookie)
                    }
                }
                val base = baseDef.await()
                val presence = presenceDef.await()
                base.copy(
                    friendshipStatus = statusDef.await(),
                    presenceType = PlayerPresenceType.fromCode(presence?.userPresenceType),
                    lastLocation = presence?.lastLocation,
                )
            }
            RepoResult.Success(profile)
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao carregar perfil do jogador.")
        } catch (_: Exception) {
            RepoResult.Error("Não foi possível carregar o perfil solicitado.")
        }
    }

    private suspend fun fetchFriendshipStatus(
        viewerUserId: Long,
        targetUserId: Long,
        cookie: String,
    ): FriendshipStatus {
        val resp = runCatching {
            api.getFriendshipStatuses(
                userId = viewerUserId,
                targetUserIds = targetUserId.toString(),
                cookieHeader = ".ROBLOSECURITY=$cookie",
            )
        }.getOrNull() ?: return FriendshipStatus.UNKNOWN
        return when (resp.body()?.data?.firstOrNull()?.status) {
            "Friends" -> FriendshipStatus.FRIENDS
            "RequestSent" -> FriendshipStatus.REQUEST_SENT
            "RequestReceived" -> FriendshipStatus.REQUEST_RECEIVED
            "NotFriends" -> FriendshipStatus.NOT_FRIENDS
            else -> FriendshipStatus.UNKNOWN
        }
    }

    suspend fun sendFriendRequest(targetUserId: Long, cookie: String): RepoResult<Unit> =
        performFriendMutation { api.sendFriendRequest(targetUserId, ".ROBLOSECURITY=$cookie") }

    suspend fun acceptFriendRequest(requesterUserId: Long, cookie: String): RepoResult<Unit> =
        performFriendMutation { api.acceptFriendRequest(requesterUserId, ".ROBLOSECURITY=$cookie") }

    suspend fun declineFriendRequest(requesterUserId: Long, cookie: String): RepoResult<Unit> =
        performFriendMutation { api.declineFriendRequest(requesterUserId, ".ROBLOSECURITY=$cookie") }

    suspend fun removeFriend(targetUserId: Long, cookie: String): RepoResult<Unit> =
        performFriendMutation { api.unfriendUser(targetUserId, ".ROBLOSECURITY=$cookie") }

    private suspend fun performFriendMutation(
        call: suspend () -> retrofit2.Response<*>,
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val resp = call()
            when {
                resp.isSuccessful -> RepoResult.Success(Unit)
                resp.code() == 401 -> RepoResult.Error("Sessão expirada. Faça login novamente.", isAuthError = true)
                resp.code() == 403 -> RepoResult.Error("Ação recusada pelo Roblox (verifique permissões ou CAPTCHA).")
                resp.code() == 429 -> RepoResult.Error("Muitas solicitações seguidas. Aguarde um instante.")
                else -> RepoResult.Error("Roblox retornou erro (${resp.code()}).")
            }
        } catch (_: IOException) {
            RepoResult.Error("Sem conexão para concluir a ação social.")
        } catch (_: Exception) {
            RepoResult.Error("Erro inesperado na operação de amizade.")
        }
    }

    private suspend fun fetchHeadshotsMap(userIds: List<Long>): Map<Long, String> {
        if (userIds.isEmpty()) return emptyMap()
        val resp = runCatching {
            api.getUserAvatarHeadshot(userIds.distinct().take(100).joinToString(","))
        }.getOrNull() ?: return emptyMap()
        return resp.body()?.data.orEmpty()
            .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
            .associate { it.targetId!! to it.imageUrl!! }
    }

    private suspend fun fetchPresenceMap(
        userIds: List<Long>,
        cookieHeader: String?,
    ): Map<Long, com.example.data.model.UserPresenceDto> {
        if (userIds.isEmpty()) return emptyMap()
        val resp = runCatching {
            api.getUsersPresence(
                body = PresenceRequestBody(userIds.distinct().take(100)),
                cookieHeader = cookieHeader,
            )
        }.getOrNull() ?: return emptyMap()
        return resp.body()?.userPresences.orEmpty()
            .filter { it.userId != null }
            .associateBy { it.userId!! }
    }
}
