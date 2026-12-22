package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.example.avatar3d.ObjMeshParser
import com.example.data.assets.AssetCacheManager
import com.example.data.assets.SearchHistoryStore
import com.example.data.model.AuthMethod
import com.example.data.model.Avatar3DLoadResult
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarType
import com.example.data.model.CatalogItem
import com.example.data.model.FriendshipStatus
import com.example.data.model.RobloxGame
import com.example.data.model.StoredSession
import com.example.data.network.RepoResult
import com.example.data.network.RobloxAvatarRepository
import com.example.data.network.RobloxNetworkModule
import com.example.data.network.RobloxRepository
import com.example.data.network.RobloxSocialRepository
import com.example.data.security.SecureSessionStore
import com.example.data.updater.GitHubUpdateRepository
import com.example.data.updater.UpdateCheckResult
import com.example.data.updater.UpdateInstallResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class RuBloxViewModel(application: Application) : AndroidViewModel(application) {

    private val okHttpClient = RobloxNetworkModule.createOkHttpClient(application)
    private val assetClient = RobloxNetworkModule.createAssetClient()
    private val apiService = RobloxNetworkModule.createApiService(okHttpClient)
    private val sessionStore = SecureSessionStore(application)
    private val assetCache = AssetCacheManager(application, assetClient)
    private val searchHistoryStore = SearchHistoryStore(application)

    private val gamesRepo = RobloxRepository(apiService, sessionStore)
    private val socialRepo = RobloxSocialRepository(apiService, gamesRepo)
    private val avatarRepo = RobloxAvatarRepository(apiService, assetCache)
    private val updateRepo = GitHubUpdateRepository(application)

    val imageLoader: ImageLoader = RobloxNetworkModule.createImageLoader(application)

    @Volatile
    private var activeSession: StoredSession? = null

    private val _uiState = MutableStateFlow(
        RuBloxUiState(
            discover = DiscoverState(history = searchHistoryStore.loadHistory()),
            updateState = UpdateUiState(repoSlug = updateRepo.getConfiguredRepo()),
        )
    )
    val uiState: StateFlow<RuBloxUiState> = _uiState.asStateFlow()

    private var discoverSearchJob: Job? = null
    private var friendsSearchJob: Job? = null
    private var relatedJob: Job? = null
    private var avatarCategoryJob: Job? = null
    private var updateDownloadJob: Job? = null

    init {
        RobloxNetworkModule.setCookieRotationListener { rotatedCookie ->
            val current = activeSession ?: return@setCookieRotationListener
            if (current.cookieValue == rotatedCookie) return@setCookieRotationListener
            val updated = current.copy(cookieValue = rotatedCookie)
            activeSession = updated
            viewModelScope.launch {
                runCatching { gamesRepo.persistSession(updated) }
            }
        }
        initializeApp()
        if (updateRepo.getConfiguredRepo().isNotBlank()) {
            checkForUpdates(manual = false)
        }
    }

    override fun onCleared() {
        RobloxNetworkModule.setCookieRotationListener(null)
        super.onCleared()
    }

    private fun initializeApp() {
        viewModelScope.launch {
            val saved = gamesRepo.loadSavedSession()
            if (saved != null) {
                when (val result = gamesRepo.authenticateAndFetchProfile(
                    rawCookie = saved.cookieValue,
                    method = saved.method,
                    persist = false,
                )) {
                    is RepoResult.Success -> {
                        activeSession = result.data.first
                        _uiState.update {
                            it.copy(
                                route = AppRoute.MAIN,
                                activeTab = MainTab.HOME,
                                userProfile = result.data.second,
                                isGuestMode = false,
                            )
                        }
                        onAuthenticatedDataBootstrap(result.data.second.userId)
                        return@launch
                    }
                    is RepoResult.Error -> {
                        if (result.isAuthError) gamesRepo.clearSavedSession()
                    }
                }
            }
            delay(950)
            _uiState.update { it.copy(route = AppRoute.AUTH_WELCOME) }
        }
    }

    private fun onAuthenticatedDataBootstrap(userId: Long) {
        loadCatalog()
        loadFriends()
        loadFriendRequests()
        loadAvatarEditorData(userId)
    }

    // --- Navigation ---

    fun navigateToCookieLogin() {
        _uiState.update { it.copy(route = AppRoute.COOKIE_LOGIN, cookieAuthFeedback = AuthFeedbackState.Idle) }
    }

    fun navigateToRobloxWebLogin() {
        _uiState.update { it.copy(route = AppRoute.ROBLOX_WEB_LOGIN, webAuthFeedback = AuthFeedbackState.Idle) }
    }

    fun navigateBackToAuthOrMain() {
        _uiState.update { state ->
            val target = if (state.userProfile != null || state.isGuestMode) AppRoute.MAIN else AppRoute.AUTH_WELCOME
            state.copy(route = target, cookieAuthFeedback = AuthFeedbackState.Idle, webAuthFeedback = AuthFeedbackState.Idle)
        }
    }

    fun enterGuestCatalog() {
        _uiState.update { it.copy(route = AppRoute.MAIN, activeTab = MainTab.HOME, isGuestMode = true) }
        if (_uiState.value.catalogState !is CatalogUiState.Success) loadCatalog()
        if (_uiState.value.avatarEditor.catalogItems.isEmpty()) {
            selectAvatarCategory(AvatarEditorCategory.HATS)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab, profileMessage = null, viewedPlayer = null) }
        if (tab == MainTab.AVATAR && _uiState.value.avatarEditor.catalogItems.isEmpty() && !_uiState.value.avatarEditor.isLoadingCategory) {
            selectAvatarCategory(_uiState.value.avatarEditor.selectedCategory)
        }
        if (tab == MainTab.FRIENDS && _uiState.value.userProfile != null && _uiState.value.friends.friends.isEmpty() && !_uiState.value.friends.isLoadingFriends) {
            loadFriends()
        }
    }

    fun openAuthScreenFromGuest() {
        _uiState.update { it.copy(route = AppRoute.AUTH_WELCOME, cookieAuthFeedback = AuthFeedbackState.Idle, webAuthFeedback = AuthFeedbackState.Idle) }
    }

    // --- Authentication ---

    fun authenticateWithCookie(rawCookie: String) {
        if (rawCookie.isBlank()) {
            _uiState.update {
                it.copy(cookieAuthFeedback = AuthFeedbackState.Error("Informe um cookie de sessão válido antes de continuar."))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(cookieAuthFeedback = AuthFeedbackState.Loading) }
            when (val result = gamesRepo.authenticateAndFetchProfile(rawCookie, AuthMethod.COOKIE, persist = true)) {
                is RepoResult.Success -> {
                    activeSession = result.data.first
                    val user = result.data.second
                    _uiState.update {
                        it.copy(
                            userProfile = user,
                            isGuestMode = false,
                            cookieAuthFeedback = AuthFeedbackState.Success("Autenticado como ${user.displayName} (@${user.username})"),
                        )
                    }
                    onAuthenticatedDataBootstrap(user.userId)
                    delay(650)
                    _uiState.update {
                        it.copy(route = AppRoute.MAIN, activeTab = MainTab.HOME, cookieAuthFeedback = AuthFeedbackState.Idle)
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(cookieAuthFeedback = AuthFeedbackState.Error(result.message)) }
                }
            }
        }
    }

    fun verifyWebViewSession(cookieValue: String?) {
        if (cookieValue.isNullOrBlank()) {
            _uiState.update {
                it.copy(webAuthFeedback = AuthFeedbackState.Error("Nenhuma sessão válida detectada ainda. Conclua o login na página oficial do Roblox."))
            }
            return
        }
        if (_uiState.value.webAuthFeedback is AuthFeedbackState.Loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(webAuthFeedback = AuthFeedbackState.Loading) }
            when (val result = gamesRepo.authenticateAndFetchProfile(cookieValue, AuthMethod.ROBLOX_WEBVIEW, persist = true)) {
                is RepoResult.Success -> {
                    activeSession = result.data.first
                    val user = result.data.second
                    _uiState.update {
                        it.copy(
                            userProfile = user,
                            isGuestMode = false,
                            route = AppRoute.MAIN,
                            activeTab = MainTab.HOME,
                            webAuthFeedback = AuthFeedbackState.Idle,
                        )
                    }
                    onAuthenticatedDataBootstrap(user.userId)
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(webAuthFeedback = AuthFeedbackState.Error(result.message)) }
                }
            }
        }
    }

    fun clearWebAuthFeedback() {
        _uiState.update { it.copy(webAuthFeedback = AuthFeedbackState.Idle) }
    }

    fun logout() {
        viewModelScope.launch {
            gamesRepo.clearSavedSession()
            activeSession = null
            _uiState.update { prev ->
                RuBloxUiState(
                    route = AppRoute.AUTH_WELCOME,
                    discover = DiscoverState(history = searchHistoryStore.loadHistory()),
                    updateState = prev.updateState,
                )
            }
        }
    }

    // --- Home Catalog ---

    fun loadCatalog(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                if (isRefresh && it.catalogState is CatalogUiState.Success) {
                    it.copy(isRefreshingCatalog = true)
                } else {
                    it.copy(catalogState = CatalogUiState.Loading, isRefreshingCatalog = false)
                }
            }
            when (val result = gamesRepo.fetchHomeCatalog()) {
                is RepoResult.Success -> {
                    _uiState.update { it.copy(catalogState = CatalogUiState.Success(result.data), isRefreshingCatalog = false) }
                }
                is RepoResult.Error -> {
                    _uiState.update { it.copy(catalogState = CatalogUiState.Error(result.message), isRefreshingCatalog = false) }
                }
            }
        }
    }

    // --- Discover & Multi-Category Search ---

    fun selectDiscoverCategory(category: DiscoverCategory) {
        _uiState.update { it.copy(discover = it.discover.copy(category = category, error = null)) }
        val q = _uiState.value.discover.query.trim()
        if (q.isNotEmpty()) {
            executeDiscoverSearch(q, append = false)
        } else if (category == DiscoverCategory.AVATAR_ITEMS && _uiState.value.discover.avatarItems.isEmpty()) {
            executeDiscoverSearch("", append = false)
        }
    }

    fun selectDiscoverAvatarFilter(filter: AvatarEditorCategory?) {
        _uiState.update { it.copy(discover = it.discover.copy(selectedAvatarCategory = filter)) }
        executeDiscoverSearch(_uiState.value.discover.query.trim(), append = false)
    }

    fun onDiscoverQueryChanged(query: String) {
        _uiState.update { it.copy(discover = it.discover.copy(query = query, error = null)) }
        discoverSearchJob?.cancel()
        if (query.trim().isEmpty()) return
        discoverSearchJob = viewModelScope.launch {
            delay(400)
            executeDiscoverSearch(query.trim(), append = false)
        }
    }

    fun submitDiscoverSearch(query: String = _uiState.value.discover.query) {
        discoverSearchJob?.cancel()
        val clean = query.trim()
        val updatedHistory = if (clean.isNotEmpty()) searchHistoryStore.addQuery(clean) else _uiState.value.discover.history
        _uiState.update { it.copy(discover = it.discover.copy(query = clean, history = updatedHistory)) }
        executeDiscoverSearch(clean, append = false)
    }

    fun loadMoreDiscoverResults() {
        val d = _uiState.value.discover
        if (d.isLoading || d.isLoadingMore) return
        executeDiscoverSearch(d.query.trim(), append = true)
    }

    fun removeSearchHistoryItem(term: String) {
        _uiState.update { it.copy(discover = it.discover.copy(history = searchHistoryStore.removeQuery(term))) }
    }

    fun clearSearchHistory() {
        searchHistoryStore.clearHistory()
        _uiState.update { it.copy(discover = it.discover.copy(history = emptyList())) }
    }

    private fun executeDiscoverSearch(query: String, append: Boolean) {
        val d = _uiState.value.discover
        if (d.category != DiscoverCategory.AVATAR_ITEMS && query.isEmpty()) return

        discoverSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    discover = it.discover.copy(
                        isLoading = !append,
                        isLoadingMore = append,
                        error = null,
                    )
                )
            }

            when (d.category) {
                DiscoverCategory.EXPERIENCES -> {
                    val token = if (append) d.experiencesNextToken else null
                    when (val res = gamesRepo.searchExperiences(query, token)) {
                        is RepoResult.Success -> _uiState.update {
                            val merged = if (append) (it.discover.experiences + res.data.items).distinctBy { g -> g.universeId } else res.data.items
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    isLoadingMore = false,
                                    experiences = merged,
                                    experiencesNextToken = res.data.nextToken,
                                )
                            )
                        }
                        is RepoResult.Error -> _uiState.update {
                            it.copy(discover = it.discover.copy(isLoading = false, isLoadingMore = false, error = res.message))
                        }
                    }
                }
                DiscoverCategory.PEOPLE -> {
                    val cursor = if (append) d.peopleNextCursor else null
                    when (val res = socialRepo.searchUsers(query, cursor)) {
                        is RepoResult.Success -> _uiState.update {
                            val merged = if (append) (it.discover.people + res.data.items).distinctBy { u -> u.userId } else res.data.items
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    isLoadingMore = false,
                                    people = merged,
                                    peopleNextCursor = res.data.nextToken,
                                )
                            )
                        }
                        is RepoResult.Error -> _uiState.update {
                            it.copy(discover = it.discover.copy(isLoading = false, isLoadingMore = false, error = res.message))
                        }
                    }
                }
                DiscoverCategory.AVATAR_ITEMS -> {
                    val cursor = if (append) d.avatarItemsNextCursor else null
                    when (val res = avatarRepo.searchCatalogItems(query, d.selectedAvatarCategory, cursor)) {
                        is RepoResult.Success -> _uiState.update {
                            val merged = if (append) (it.discover.avatarItems + res.data.items).distinctBy { i -> i.id } else res.data.items
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    isLoadingMore = false,
                                    avatarItems = merged,
                                    avatarItemsNextCursor = res.data.nextToken,
                                )
                            )
                        }
                        is RepoResult.Error -> _uiState.update {
                            it.copy(discover = it.discover.copy(isLoading = false, isLoadingMore = false, error = res.message))
                        }
                    }
                }
            }
        }
    }

    // --- Social / Friends ---

    fun selectFriendsSubTab(tab: FriendsSubTab) {
        _uiState.update { it.copy(friends = it.friends.copy(activeSubTab = tab, actionFeedback = null)) }
        if (tab == FriendsSubTab.REQUESTS && _uiState.value.friends.requests.isEmpty() && activeSession != null) {
            loadFriendRequests()
        }
    }

    fun loadFriends() {
        val user = _uiState.value.userProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(friends = it.friends.copy(isLoadingFriends = true, friendsError = null)) }
            when (val res = socialRepo.fetchFriendsWithPresence(user.userId, activeSession?.cookieValue)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(friends = it.friends.copy(isLoadingFriends = false, friends = res.data))
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(friends = it.friends.copy(isLoadingFriends = false, friendsError = res.message))
                }
            }
        }
    }

    fun loadFriendRequests() {
        val cookie = activeSession?.cookieValue ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(friends = it.friends.copy(isLoadingRequests = true, requestsError = null)) }
            when (val res = socialRepo.fetchIncomingFriendRequests(cookie)) {
                is RepoResult.Success -> _uiState.update {
                    it.copy(friends = it.friends.copy(isLoadingRequests = false, requests = res.data))
                }
                is RepoResult.Error -> _uiState.update {
                    it.copy(friends = it.friends.copy(isLoadingRequests = false, requestsError = res.message))
                }
            }
        }
    }

    fun onFriendsSearchQueryChanged(query: String) {
        _uiState.update { it.copy(friends = it.friends.copy(searchQuery = query)) }
        friendsSearchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(friends = it.friends.copy(searchResults = emptyList(), searchNextCursor = null)) }
            return
        }
        friendsSearchJob = viewModelScope.launch {
            delay(400)
            executeFriendsPeopleSearch(query.trim())
        }
    }

    fun submitFriendsPeopleSearch() {
        friendsSearchJob?.cancel()
        val q = _uiState.value.friends.searchQuery.trim()
        if (q.length < 2) return
        friendsSearchJob = viewModelScope.launch { executeFriendsPeopleSearch(q, cursor = null) }
    }

    fun loadMoreFriendsSearch() {
        val f = _uiState.value.friends
        val q = f.searchQuery.trim()
        val cursor = f.searchNextCursor ?: return
        if (q.length < 2 || f.isSearchingPeople) return
        friendsSearchJob?.cancel()
        friendsSearchJob = viewModelScope.launch { executeFriendsPeopleSearch(q, cursor = cursor) }
    }

    private suspend fun executeFriendsPeopleSearch(query: String, cursor: String? = null) {
        _uiState.update { it.copy(friends = it.friends.copy(isSearchingPeople = true, actionFeedback = null)) }
        when (val res = socialRepo.searchUsers(query, cursor)) {
            is RepoResult.Success -> _uiState.update { state ->
                val merged = if (cursor != null) {
                    (state.friends.searchResults + res.data.items).distinctBy { it.userId }
                } else {
                    res.data.items
                }
                state.copy(
                    friends = state.friends.copy(
                        isSearchingPeople = false,
                        searchResults = merged,
                        searchNextCursor = res.data.nextToken,
                    )
                )
            }
            is RepoResult.Error -> _uiState.update {
                it.copy(friends = it.friends.copy(isSearchingPeople = false, actionFeedback = res.message))
            }
        }
    }

    fun sendFriendRequest(targetUserId: Long) {
        val cookie = activeSession?.cookieValue ?: return
        viewModelScope.launch {
            updateViewedPlayerActionLoading(true)
            when (val res = socialRepo.sendFriendRequest(targetUserId, cookie)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        val updatedViewed = state.viewedPlayer?.takeIf { it.profile?.userId == targetUserId }?.let { vp ->
                            vp.copy(
                                isPerformingAction = false,
                                actionFeedback = "Solicitação enviada!",
                                profile = vp.profile?.copy(friendshipStatus = FriendshipStatus.REQUEST_SENT),
                            )
                        } ?: state.viewedPlayer
                        state.copy(
                            friends = state.friends.copy(actionFeedback = "Solicitação de amizade enviada!"),
                            viewedPlayer = updatedViewed,
                        )
                    }
                }
                is RepoResult.Error -> showSocialError(res.message)
            }
        }
    }

    fun acceptFriendRequest(requesterUserId: Long) {
        val cookie = activeSession?.cookieValue ?: return
        viewModelScope.launch {
            updateViewedPlayerActionLoading(true)
            when (val res = socialRepo.acceptFriendRequest(requesterUserId, cookie)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        val updatedViewed = state.viewedPlayer?.takeIf { it.profile?.userId == requesterUserId }?.let { vp ->
                            vp.copy(
                                isPerformingAction = false,
                                actionFeedback = "Agora vocês são amigos!",
                                profile = vp.profile?.copy(friendshipStatus = FriendshipStatus.FRIENDS),
                            )
                        } ?: state.viewedPlayer
                        state.copy(
                            friends = state.friends.copy(
                                requests = state.friends.requests.filterNot { it.userId == requesterUserId },
                                actionFeedback = "Solicitação aceita!",
                            ),
                            viewedPlayer = updatedViewed,
                        )
                    }
                    loadFriends()
                    refreshProfile()
                }
                is RepoResult.Error -> showSocialError(res.message)
            }
        }
    }

    fun declineFriendRequest(requesterUserId: Long) {
        val cookie = activeSession?.cookieValue ?: return
        viewModelScope.launch {
            updateViewedPlayerActionLoading(true)
            when (val res = socialRepo.declineFriendRequest(requesterUserId, cookie)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        val updatedViewed = state.viewedPlayer?.takeIf { it.profile?.userId == requesterUserId }?.let { vp ->
                            vp.copy(
                                isPerformingAction = false,
                                actionFeedback = "Solicitação recusada.",
                                profile = vp.profile?.copy(friendshipStatus = FriendshipStatus.NOT_FRIENDS),
                            )
                        } ?: state.viewedPlayer
                        state.copy(
                            friends = state.friends.copy(
                                requests = state.friends.requests.filterNot { it.userId == requesterUserId },
                                actionFeedback = "Solicitação recusada.",
                            ),
                            viewedPlayer = updatedViewed,
                        )
                    }
                }
                is RepoResult.Error -> showSocialError(res.message)
            }
        }
    }

    fun removeFriend(targetUserId: Long) {
        val cookie = activeSession?.cookieValue ?: return
        viewModelScope.launch {
            updateViewedPlayerActionLoading(true)
            when (val res = socialRepo.removeFriend(targetUserId, cookie)) {
                is RepoResult.Success -> {
                    _uiState.update { state ->
                        val updatedViewed = state.viewedPlayer?.takeIf { it.profile?.userId == targetUserId }?.let { vp ->
                            vp.copy(
                                isPerformingAction = false,
                                actionFeedback = "Amigo removido.",
                                profile = vp.profile?.copy(friendshipStatus = FriendshipStatus.NOT_FRIENDS),
                            )
                        } ?: state.viewedPlayer
                        state.copy(
                            friends = state.friends.copy(
                                friends = state.friends.friends.filterNot { it.userId == targetUserId },
                                actionFeedback = "Amigo removido da lista.",
                            ),
                            viewedPlayer = updatedViewed,
                        )
                    }
                    refreshProfile()
                }
                is RepoResult.Error -> showSocialError(res.message)
            }
        }
    }

    private fun updateViewedPlayerActionLoading(loading: Boolean) {
        _uiState.update { state ->
            state.copy(viewedPlayer = state.viewedPlayer?.copy(isPerformingAction = loading))
        }
    }

    private fun showSocialError(msg: String) {
        _uiState.update { state ->
            state.copy(
                friends = state.friends.copy(actionFeedback = msg),
                viewedPlayer = state.viewedPlayer?.copy(isPerformingAction = false, actionFeedback = msg),
            )
        }
    }

    // --- Viewing Player Profile (Self & Other Players) ---

    fun openPlayerProfile(userId: Long) {
        if (userId <= 0L) return
        if (userId == _uiState.value.userProfile?.userId) {
            _uiState.update { it.copy(activeTab = MainTab.PROFILE, viewedPlayer = null) }
            return
        }
        _uiState.update {
            it.copy(
                selectedGame = null,
                viewedPlayer = ViewedPlayerState(userId = userId, isLoading = true, isLoading3D = true),
            )
        }
        viewModelScope.launch {
            val res = socialRepo.fetchPlayerProfile(
                targetUserId = userId,
                viewerUserId = _uiState.value.userProfile?.userId,
                viewerCookie = activeSession?.cookieValue,
            )
            when (res) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(viewedPlayer = it.viewedPlayer?.copy(userId = userId, isLoading = false, profile = res.data))
                    }
                    // Load avatar config (R6/R15 + BrickColors + scales) & attempt real OBJ 3D model
                    val cfgRes = avatarRepo.fetchAvatarConfig(userId, activeSession?.cookieValue, isSelf = false)
                    if (cfgRes is RepoResult.Success) {
                        _uiState.update { it.copy(viewedPlayer = it.viewedPlayer?.copy(avatarConfig = cfgRes.data)) }
                    }
                    val objRes = avatarRepo.fetchAvatar3DBundle(userId, activeSession?.cookieValue)
                    applyViewedPlayer3DResult(objRes)
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(viewedPlayer = ViewedPlayerState(userId = userId, isLoading = false, error = res.message))
                    }
                }
            }
        }
    }

    fun retryViewedPlayerProfile() {
        val targetId = _uiState.value.viewedPlayer?.let { it.profile?.userId ?: it.userId } ?: return
        if (targetId > 0L) openPlayerProfile(targetId)
    }

    private fun applyViewedPlayer3DResult(result: Avatar3DLoadResult) {
        when (result) {
            is Avatar3DLoadResult.Success -> {
                val manifest = result.bundle.manifest
                val centerX = (manifest.aabb.min.x + manifest.aabb.max.x) * 0.5f
                val centerZ = (manifest.aabb.min.z + manifest.aabb.max.z) * 0.5f
                val parsed = ObjMeshParser.parseObj(
                    objContent = result.bundle.objContent,
                    mtlContent = result.bundle.mtlContent,
                    textureFiles = result.bundle.textureFiles,
                    cameraPosX = manifest.camera.position.x,
                    cameraPosZ = manifest.camera.position.z,
                    aabbCenterX = centerX,
                    aabbCenterZ = centerZ,
                )
                _uiState.update {
                    it.copy(
                        viewedPlayer = it.viewedPlayer?.copy(
                            isLoading3D = false,
                            real3DModel = parsed,
                            avatar3DNotice = if (parsed == null) "Não foi possível processar a malha OBJ recebida." else null,
                        )
                    )
                }
            }
            is Avatar3DLoadResult.AuthRestricted -> {
                _uiState.update {
                    it.copy(viewedPlayer = it.viewedPlayer?.copy(isLoading3D = false, avatar3DNotice = result.message))
                }
            }
            is Avatar3DLoadResult.Unavailable -> {
                _uiState.update {
                    it.copy(viewedPlayer = it.viewedPlayer?.copy(isLoading3D = false, avatar3DNotice = result.message))
                }
            }
        }
    }

    fun closeViewedPlayerProfile() {
        _uiState.update { it.copy(viewedPlayer = null) }
    }

    fun refreshProfile() {
        val current = _uiState.value.userProfile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true, profileMessage = null) }
            try {
                val updated = gamesRepo.fetchBaseProfile(
                    userId = current.userId,
                    fallbackUsername = current.username,
                    fallbackDisplayName = current.displayName,
                    authMethod = current.authMethod,
                )
                _uiState.update {
                    it.copy(userProfile = updated, isRefreshingProfile = false, profileMessage = "Perfil atualizado.")
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isRefreshingProfile = false, profileMessage = "Falha ao atualizar perfil.") }
            }
        }
    }

    // --- Avatar 3D & Editor ---

    fun loadAvatarEditorData(userId: Long? = _uiState.value.userProfile?.userId) {
        if (userId == null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(avatarEditor = it.avatarEditor.copy(isLoadingConfig = true, isLoading3D = true, saveFeedback = null))
            }
            when (val cfgRes = avatarRepo.fetchAvatarConfig(userId, activeSession?.cookieValue, isSelf = true)) {
                is RepoResult.Success -> {
                    val cfg = cfgRes.data
                    _uiState.update {
                        it.copy(
                            avatarEditor = it.avatarEditor.copy(
                                isLoadingConfig = false,
                                originalConfig = cfg,
                                draftType = cfg.avatarType,
                                draftBodyColors = cfg.bodyColors,
                                draftScales = cfg.scales.clamped(),
                                draftWearingIds = cfg.wearingAssets.map { a -> a.id }.toSet(),
                                wearingAssetsMap = cfg.wearingAssets.associateBy { a -> a.id },
                            )
                        )
                    }
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(avatarEditor = it.avatarEditor.copy(isLoadingConfig = false, categoryNotice = cfgRes.message))
                    }
                }
            }
            fetchRealSelf3DModel(userId)
            selectAvatarCategory(_uiState.value.avatarEditor.selectedCategory)
        }
    }

    fun fetchRealSelf3DModel(userId: Long? = _uiState.value.userProfile?.userId) {
        if (userId == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(avatarEditor = it.avatarEditor.copy(isLoading3D = true)) }
            when (val objRes = avatarRepo.fetchAvatar3DBundle(userId, activeSession?.cookieValue)) {
                is Avatar3DLoadResult.Success -> {
                    val manifest = objRes.bundle.manifest
                    val centerX = (manifest.aabb.min.x + manifest.aabb.max.x) * 0.5f
                    val centerZ = (manifest.aabb.min.z + manifest.aabb.max.z) * 0.5f
                    val parsed = ObjMeshParser.parseObj(
                        objContent = objRes.bundle.objContent,
                        mtlContent = objRes.bundle.mtlContent,
                        textureFiles = objRes.bundle.textureFiles,
                        cameraPosX = manifest.camera.position.x,
                        cameraPosZ = manifest.camera.position.z,
                        aabbCenterX = centerX,
                        aabbCenterZ = centerZ,
                    )
                    _uiState.update {
                        it.copy(
                            selfAvatar3DModel = parsed,
                            selfAvatar3DNotice = if (parsed == null) "Erro ao ler geometria OBJ." else null,
                            avatarEditor = it.avatarEditor.copy(
                                isLoading3D = false,
                                real3DModel = parsed,
                                viewMode = if (parsed != null) AvatarViewMode.REAL_OBJ_3D else AvatarViewMode.RIG_3D,
                                avatar3DNotice = if (parsed == null) "Erro ao ler geometria OBJ." else null,
                            ),
                        )
                    }
                }
                is Avatar3DLoadResult.AuthRestricted -> _uiState.update {
                    it.copy(
                        selfAvatar3DNotice = objRes.message,
                        avatarEditor = it.avatarEditor.copy(
                            isLoading3D = false,
                            viewMode = AvatarViewMode.RIG_3D,
                            avatar3DNotice = objRes.message,
                        ),
                    )
                }
                is Avatar3DLoadResult.Unavailable -> _uiState.update {
                    it.copy(
                        selfAvatar3DNotice = objRes.message,
                        avatarEditor = it.avatarEditor.copy(
                            isLoading3D = false,
                            viewMode = AvatarViewMode.RIG_3D,
                            avatar3DNotice = objRes.message,
                        ),
                    )
                }
            }
        }
    }

    fun setAvatarViewMode(mode: AvatarViewMode) {
        _uiState.update { it.copy(avatarEditor = it.avatarEditor.copy(viewMode = mode)) }
    }

    fun setDraftAvatarType(type: AvatarType) {
        _uiState.update {
            it.copy(
                avatarEditor = it.avatarEditor.copy(
                    draftType = type,
                    viewMode = AvatarViewMode.RIG_3D, // switch to live rig so user sees R6<->R15 immediately
                    saveFeedback = null,
                )
            )
        }
    }

    fun setDraftBodyColor(part: String, brickColorId: Int) {
        _uiState.update { state ->
            val current = state.avatarEditor.draftBodyColors
            val updated = when (part) {
                "all" -> AvatarBodyColors(brickColorId, brickColorId, brickColorId, brickColorId, brickColorId, brickColorId)
                "head" -> current.copy(headColorId = brickColorId)
                "torso" -> current.copy(torsoColorId = brickColorId)
                "arms" -> current.copy(leftArmColorId = brickColorId, rightArmColorId = brickColorId)
                "legs" -> current.copy(leftLegColorId = brickColorId, rightLegColorId = brickColorId)
                else -> current
            }
            state.copy(
                avatarEditor = state.avatarEditor.copy(
                    draftBodyColors = updated,
                    viewMode = AvatarViewMode.RIG_3D,
                    saveFeedback = null,
                )
            )
        }
    }

    fun toggleDraftAsset(asset: AvatarAssetItem) {
        _uiState.update { state ->
            val currentSet = state.avatarEditor.draftWearingIds.toMutableSet()
            val map = state.avatarEditor.wearingAssetsMap.toMutableMap()
            if (currentSet.contains(asset.id)) {
                currentSet.remove(asset.id)
            } else {
                currentSet.add(asset.id)
                map[asset.id] = asset
            }
            state.copy(
                avatarEditor = state.avatarEditor.copy(
                    draftWearingIds = currentSet,
                    wearingAssetsMap = map,
                    saveFeedback = null,
                )
            )
        }
    }

    fun setAvatarSubMode(mode: AvatarEditorSubMode) {
        _uiState.update { it.copy(avatarEditor = it.avatarEditor.copy(subMode = mode)) }
    }

    fun selectCatalogItemDetail(item: CatalogItem?) {
        _uiState.update { it.copy(avatarEditor = it.avatarEditor.copy(selectedCatalogItem = item)) }
    }

    fun setDraftScale(updater: (AvatarScales) -> AvatarScales) {
        _uiState.update { state ->
            state.copy(
                avatarEditor = state.avatarEditor.copy(
                    draftScales = updater(state.avatarEditor.draftScales).clamped(),
                    viewMode = AvatarViewMode.RIG_3D,
                    saveFeedback = null,
                )
            )
        }
    }

    fun resetDraftScales() {
        _uiState.update { state ->
            state.copy(
                avatarEditor = state.avatarEditor.copy(
                    draftScales = AvatarScales(),
                    viewMode = AvatarViewMode.RIG_3D,
                    saveFeedback = null,
                )
            )
        }
    }

    fun resetAvatarDraft() {
        _uiState.update { state ->
            val orig = state.avatarEditor.originalConfig
            state.copy(
                avatarEditor = state.avatarEditor.copy(
                    draftType = orig.avatarType,
                    draftBodyColors = orig.bodyColors,
                    draftScales = orig.scales.clamped(),
                    draftWearingIds = orig.wearingAssets.map { it.id }.toSet(),
                    wearingAssetsMap = orig.wearingAssets.associateBy { it.id },
                    saveFeedback = null,
                    saveError = false,
                )
            )
        }
    }

    fun selectAvatarCategory(category: AvatarEditorCategory) {
        avatarCategoryJob?.cancel()
        _uiState.update {
            it.copy(
                avatarEditor = it.avatarEditor.copy(
                    selectedCategory = category,
                    isLoadingCategory = category != AvatarEditorCategory.BODY,
                    categoryNotice = null,
                    ownedItems = emptyList(),
                    catalogItems = emptyList(),
                    catalogNextCursor = null,
                )
            )
        }
        if (category == AvatarEditorCategory.BODY) return

        avatarCategoryJob = viewModelScope.launch {
            val userId = _uiState.value.userProfile?.userId
            val cookie = activeSession?.cookieValue
            val invDeferred = if (userId != null) {
                async { avatarRepo.fetchOwnedInventoryByCategory(userId, category, cookie) }
            } else null
            val catDeferred = async { avatarRepo.searchCatalogItems(null, category) }

            val invRes = invDeferred?.await()
            val catRes = catDeferred.await()

            _uiState.update { state ->
                var ed = state.avatarEditor.copy(isLoadingCategory = false)
                when (invRes) {
                    is RepoResult.Success -> ed = ed.copy(ownedItems = invRes.data)
                    is RepoResult.Error -> ed = ed.copy(categoryNotice = invRes.message)
                    null -> Unit
                }
                when (catRes) {
                    is RepoResult.Success -> ed = ed.copy(
                        catalogItems = catRes.data.items,
                        catalogNextCursor = catRes.data.nextToken,
                    )
                    is RepoResult.Error -> ed = ed.copy(
                        categoryNotice = ed.categoryNotice ?: catRes.message,
                    )
                }
                state.copy(avatarEditor = ed)
            }
        }
    }

    fun saveAvatarChanges() {
        val cookie = activeSession?.cookieValue ?: run {
            _uiState.update {
                it.copy(avatarEditor = it.avatarEditor.copy(saveFeedback = "Faça login para salvar alterações no Roblox.", saveError = true))
            }
            return
        }
        val ed = _uiState.value.avatarEditor
        viewModelScope.launch {
            _uiState.update { it.copy(avatarEditor = it.avatarEditor.copy(isSaving = true, saveFeedback = null, saveError = false)) }
            when (
                val res = avatarRepo.saveAvatarChanges(
                    cookie = cookie,
                    originalConfig = ed.originalConfig,
                    targetType = ed.draftType,
                    targetColors = ed.draftBodyColors,
                    targetScales = ed.draftScales,
                    wearingAssetIds = ed.draftWearingIds.toList(),
                )
            ) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            avatarEditor = it.avatarEditor.copy(
                                isSaving = false,
                                saveFeedback = "Avatar salvo no Roblox!",
                                saveError = false,
                            )
                        )
                    }
                    loadAvatarEditorData(_uiState.value.userProfile?.userId)
                    refreshProfile()
                }
                is RepoResult.Error -> {
                    _uiState.update {
                        it.copy(avatarEditor = it.avatarEditor.copy(isSaving = false, saveFeedback = res.message, saveError = true))
                    }
                }
            }
        }
    }

    // --- GitHub Releases Auto-Updater ---

    fun checkForUpdates(manual: Boolean = true) {
        if (_uiState.value.updateState.isChecking) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        isChecking = true,
                        showDialog = if (manual) true else it.updateState.showDialog,
                        statusMessage = if (manual) "Verificando releases…" else null,
                        isError = false,
                    )
                )
            }
            when (val res = updateRepo.checkForUpdates()) {
                is UpdateCheckResult.RepoNotConfigured -> _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isChecking = false,
                            availableUpdate = null,
                            statusMessage = if (manual) "Configure o repositório GitHub (usuario/repositorio)." else null,
                            isError = false,
                        )
                    )
                }
                is UpdateCheckResult.UpToDate -> _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isChecking = false,
                            availableUpdate = null,
                            statusMessage = if (manual) "Você já está na versão mais recente (v${res.currentVersion})." else null,
                            isError = false,
                        )
                    )
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    val dismissed = updateRepo.getDismissedVersion()
                    val hideBanner = !manual && dismissed == res.update.versionTag
                    _uiState.update {
                        it.copy(
                            updateState = it.updateState.copy(
                                isChecking = false,
                                availableUpdate = res.update,
                                bannerDismissed = hideBanner,
                                statusMessage = null,
                                isError = false,
                            )
                        )
                    }
                }
                is UpdateCheckResult.Error -> _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isChecking = false,
                            statusMessage = if (manual) res.message else null,
                            isError = manual,
                        )
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        _uiState.update { it.copy(updateState = it.updateState.copy(showDialog = true, isError = false)) }
    }

    fun closeUpdateDialog() {
        if (_uiState.value.updateState.isDownloading) return
        _uiState.update { it.copy(updateState = it.updateState.copy(showDialog = false)) }
    }

    fun dismissUpdateBanner() {
        val tag = _uiState.value.updateState.availableUpdate?.versionTag
        if (!tag.isNullOrBlank()) updateRepo.dismissVersion(tag)
        _uiState.update { it.copy(updateState = it.updateState.copy(bannerDismissed = true)) }
    }

    fun saveUpdateRepoSlug(slug: String) {
        val ok = updateRepo.setConfiguredRepo(slug)
        if (!ok) {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        statusMessage = "Formato inválido. Use usuario/repositorio.",
                        isError = true,
                    )
                )
            }
            return
        }
        val clean = updateRepo.getConfiguredRepo()
        _uiState.update {
            it.copy(
                updateState = it.updateState.copy(
                    repoSlug = clean,
                    availableUpdate = null,
                    readyApkPath = null,
                    sha256Verified = false,
                    statusMessage = if (clean.isBlank()) "Repositório removido." else "Repositório salvo.",
                    isError = false,
                )
            )
        }
        if (clean.isNotBlank()) checkForUpdates(manual = true)
    }

    fun startUpdateDownload() {
        val update = _uiState.value.updateState.availableUpdate ?: return
        if (_uiState.value.updateState.isDownloading) return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = it.updateState.copy(
                        showDialog = true,
                        isDownloading = true,
                        downloadProgress = null,
                        readyApkPath = null,
                        sha256Verified = false,
                        sha256Hex = null,
                        statusMessage = "Baixando atualização…",
                        isError = false,
                    )
                )
            }
            when (
                val res = updateRepo.downloadAndVerifyUpdate(update) { progress ->
                    _uiState.update {
                        it.copy(updateState = it.updateState.copy(downloadProgress = progress))
                    }
                }
            ) {
                is UpdateInstallResult.ReadyToInstall -> _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isDownloading = false,
                            readyApkPath = res.apkFile.absolutePath,
                            sha256Verified = res.sha256Verified,
                            sha256Hex = res.sha256Hex,
                            statusMessage = "Download concluído e verificado. Confirme para instalar.",
                            isError = false,
                        )
                    )
                }
                is UpdateInstallResult.Error -> _uiState.update {
                    it.copy(
                        updateState = it.updateState.copy(
                            isDownloading = false,
                            downloadProgress = null,
                            readyApkPath = null,
                            statusMessage = res.message,
                            isError = true,
                        )
                    )
                }
            }
        }
    }

    fun confirmInstallUpdate() {
        val path = _uiState.value.updateState.readyApkPath ?: return
        if (!_uiState.value.updateState.sha256Verified) {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(statusMessage = "Verificação SHA-256 obrigatória antes de instalar.", isError = true))
            }
            return
        }
        val file = File(path)
        if (!file.exists()) {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(readyApkPath = null, statusMessage = "Arquivo não encontrado. Baixe novamente.", isError = true))
            }
            return
        }
        val launched = updateRepo.launchSystemInstaller(file)
        if (!launched) {
            _uiState.update {
                it.copy(updateState = it.updateState.copy(statusMessage = "Não foi possível abrir o instalador do Android.", isError = true))
            }
        }
    }

    // --- Game Details ---

    fun openGameDetails(game: RobloxGame) {
        _uiState.update {
            it.copy(selectedGame = game, relatedRecommendations = emptyList(), isLoadingRelated = true)
        }
        relatedJob?.cancel()
        relatedJob = viewModelScope.launch {
            when (val result = gamesRepo.fetchRecommendations(game.universeId)) {
                is RepoResult.Success -> {
                    _uiState.update {
                        it.copy(
                            relatedRecommendations = result.data.filter { r -> r.universeId != game.universeId }.take(8),
                            isLoadingRelated = false,
                        )
                    }
                }
                is RepoResult.Error -> _uiState.update { it.copy(isLoadingRelated = false) }
            }
        }
    }

    fun closeGameDetails() {
        relatedJob?.cancel()
        _uiState.update { it.copy(selectedGame = null, relatedRecommendations = emptyList(), isLoadingRelated = false) }
    }
}
