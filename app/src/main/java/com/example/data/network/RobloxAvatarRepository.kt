package com.example.data.network

import com.example.data.assets.AssetCacheManager
import com.example.data.model.Avatar3DAabb
import com.example.data.model.Avatar3DAssetBundle
import com.example.data.model.Avatar3DCamera
import com.example.data.model.Avatar3DLoadResult
import com.example.data.model.Avatar3DManifest
import com.example.data.model.Avatar3DManifestDto
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarEditorCategory
import com.example.data.model.AvatarStateResponse
import com.example.data.model.AvatarType
import com.example.data.model.CatalogItem
import com.example.data.model.SetAvatarTypeRequest
import com.example.data.model.SetBodyColorsRequest
import com.example.data.model.SetWearingAssetsRequest
import com.example.data.model.Vec3Data
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Handles Roblox Avatar configuration (v1/v4), real 3D OBJ/MTL/texture bundle fetching
 * (with transparent reporting of auth requirements since March 2026), catalog search,
 * user inventory, and CSRF-protected Avatar Editor saves.
 */
class RobloxAvatarRepository(
    private val api: RobloxApiService,
    private val assetCache: AssetCacheManager,
) {
    private val manifestAdapter = RobloxNetworkModule.createMoshi()
        .adapter(Avatar3DManifestDto::class.java)

    suspend fun fetchAvatarConfig(
        userId: Long,
        cookie: String?,
        isSelf: Boolean,
    ): RepoResult<AvatarConfig> = withContext(Dispatchers.IO) {
        try {
            val response = if (isSelf && !cookie.isNullOrBlank()) {
                api.getMyAvatar(".ROBLOSECURITY=$cookie")
            } else {
                // Try v4 first (official modern endpoint), fall back to v1 public user avatar
                val v4 = runCatching { api.getUserAvatarV4(userId) }.getOrNull()
                if (v4 != null && v4.isSuccessful && v4.body() != null) {
                    v4
                } else {
                    api.getUserAvatarV1(userId)
                }
            }

            if (!response.isSuccessful) {
                return@withContext RepoResult.Error(
                    "Não foi possível carregar dados do avatar (${response.code()}).",
                    isAuthError = response.code() == 401,
                )
            }
            val body = response.body() ?: return@withContext RepoResult.Error("Resposta de avatar vazia.")
            val config = mapAvatarConfig(body)
            RepoResult.Success(config)
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao carregar o avatar.")
        } catch (_: Exception) {
            RepoResult.Error("Erro ao interpretar os dados do avatar.")
        }
    }

    private suspend fun mapAvatarConfig(dto: AvatarStateResponse): AvatarConfig {
        val rawAssets = dto.assets.orEmpty().filter { it.id != null }
        val thumbMap = if (rawAssets.isEmpty()) {
            emptyMap()
        } else {
            runCatching {
                api.getAssetThumbnails(rawAssets.map { it.id!! }.take(50).joinToString(","))
            }.getOrNull()?.body()?.data.orEmpty()
                .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
                .associate { it.targetId!! to it.imageUrl!! }
        }
        val bc = dto.bodyColors
        return AvatarConfig(
            avatarType = AvatarType.fromString(dto.playerAvatarType),
            bodyColors = AvatarBodyColors(
                headColorId = bc?.headColorId ?: 24,
                torsoColorId = bc?.torsoColorId ?: 23,
                rightArmColorId = bc?.rightArmColorId ?: 24,
                leftArmColorId = bc?.leftArmColorId ?: 24,
                rightLegColorId = bc?.rightLegColorId ?: 119,
                leftLegColorId = bc?.leftLegColorId ?: 119,
            ),
            wearingAssets = rawAssets.map { a ->
                val id = a.id!!
                AvatarAssetItem(
                    id = id,
                    name = a.name?.takeIf { it.isNotBlank() } ?: "Item #$id",
                    assetTypeId = a.assetType?.id ?: 0,
                    assetTypeName = a.assetType?.name.orEmpty(),
                    thumbnailUrl = thumbMap[id],
                    isEquipped = true,
                    isOwned = true,
                )
            },
            heightScale = dto.scales?.height ?: 1f,
            widthScale = dto.scales?.width ?: 1f,
            headScale = dto.scales?.head ?: 1f,
        )
    }

    /**
     * Fetches the real 3D Avatar OBJ + MTL + PNG textures from Roblox's official endpoint:
     *   GET https://thumbnails.roblox.com/v1/users/avatar-3d?userId={userId}
     * Transparently reports AuthRestricted when Roblox requires authentication (post-March 2026 rule).
     */
    suspend fun fetchAvatar3DBundle(
        userId: Long,
        cookie: String?,
    ): Avatar3DLoadResult = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
            val resp = api.getUserAvatar3D(userId = userId, cookieHeader = cookieHeader)
            if (resp.code() == 401 || resp.code() == 403) {
                return@withContext Avatar3DLoadResult.AuthRestricted(
                    "O endpoint avatar-3d do Roblox exige autenticação válida nesta sessão. Exibindo rig 3D interativo com as cores reais do avatar."
                )
            }
            if (!resp.isSuccessful) {
                return@withContext Avatar3DLoadResult.Unavailable(
                    "Endpoint avatar-3d indisponível no momento (HTTP ${resp.code()})."
                )
            }

            val payload = resp.body()
            val state = payload?.state.orEmpty()
            val manifestUrl = payload?.imageUrl

            if (state.equals("Pending", ignoreCase = true)) {
                return@withContext Avatar3DLoadResult.Unavailable(
                    "O Roblox ainda está gerando o modelo 3D deste avatar. Toque em atualizar em alguns segundos."
                )
            }
            if (!state.equals("Completed", ignoreCase = true) || manifestUrl.isNullOrBlank()) {
                return@withContext Avatar3DLoadResult.Unavailable(
                    "O Roblox não retornou modelo 3D completo (estado: ${state.ifBlank { "desconhecido" }})."
                )
            }

            val manifestJson = assetCache.fetchTextByUrl(manifestUrl)
                ?: return@withContext Avatar3DLoadResult.Unavailable(
                    "Não foi possível baixar o manifesto 3D em rbxcdn.com."
                )
            val dto = manifestAdapter.fromJson(manifestJson)
                ?: return@withContext Avatar3DLoadResult.Unavailable("Manifesto 3D inválido.")
            val objHash = dto.obj.orEmpty()
            val mtlHash = dto.mtl.orEmpty()
            if (objHash.isBlank()) {
                return@withContext Avatar3DLoadResult.Unavailable("Hash OBJ ausente no manifesto 3D.")
            }

            val texHashes = dto.textures.orEmpty().distinct().take(12)
            val bundle = coroutineScope {
                val objDef = async { assetCache.fetchTextByHash(objHash) }
                val mtlDef = async { if (mtlHash.isNotBlank()) assetCache.fetchTextByHash(mtlHash) else "" }
                val texDefs = texHashes.map { hash ->
                    async { hash to assetCache.fetchFileByHash(hash)?.absolutePath }
                }

                val objText = objDef.await()
                if (objText.isNullOrBlank()) return@coroutineScope null
                val mtlText = mtlDef.await().orEmpty()
                val texMap = texDefs.mapNotNull { def ->
                    val pair = def.await()
                    val path = pair.second
                    if (path != null) pair.first to path else null
                }.toMap()

                val manifest = Avatar3DManifest(
                    camera = Avatar3DCamera(
                        position = Vec3Data(
                            dto.camera?.position?.x ?: 0f,
                            dto.camera?.position?.y ?: 3f,
                            dto.camera?.position?.z ?: 9f,
                        ),
                        direction = Vec3Data(
                            dto.camera?.direction?.x ?: 0f,
                            dto.camera?.direction?.y ?: 0f,
                            dto.camera?.direction?.z ?: -1f,
                        ),
                        fov = dto.camera?.fov ?: 35f,
                    ),
                    aabb = Avatar3DAabb(
                        min = Vec3Data(
                            dto.aabb?.min?.x ?: -1.5f,
                            dto.aabb?.min?.y ?: 0f,
                            dto.aabb?.min?.z ?: -1.5f,
                        ),
                        max = Vec3Data(
                            dto.aabb?.max?.x ?: 1.5f,
                            dto.aabb?.max?.y ?: 5.5f,
                            dto.aabb?.max?.z ?: 1.5f,
                        ),
                    ),
                    objHash = objHash,
                    mtlHash = mtlHash,
                    textureHashes = texHashes,
                )
                Avatar3DAssetBundle(
                    manifest = manifest,
                    objContent = objText,
                    mtlContent = mtlText,
                    textureFiles = texMap,
                )
            }

            if (bundle == null) {
                Avatar3DLoadResult.Unavailable("Falha ao baixar malha OBJ do CDN do Roblox.")
            } else {
                Avatar3DLoadResult.Success(bundle)
            }
        } catch (_: IOException) {
            Avatar3DLoadResult.Unavailable("Sem conexão para baixar o modelo 3D real do avatar.")
        } catch (_: Exception) {
            Avatar3DLoadResult.Unavailable("Não foi possível processar os assets 3D retornados.")
        }
    }

    suspend fun searchCatalogItems(
        keyword: String?,
        category: AvatarEditorCategory? = null,
        cursor: String? = null,
    ): RepoResult<PaginatedResult<CatalogItem>> = withContext(Dispatchers.IO) {
        try {
            val resp = api.searchCatalogItems(
                keyword = keyword?.trim()?.takeIf { it.isNotEmpty() },
                category = category?.catalogCategory,
                subcategory = category?.catalogSubcategory,
                limit = 28,
                cursor = cursor,
            )
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Erro ao buscar catálogo (${resp.code()}).")
            }
            val body = resp.body()
            val raw = body?.data.orEmpty().filter { it.id != null }
            val assetIds = raw.filter { it.itemType.equals("Asset", ignoreCase = true) || it.itemType == null }
                .map { it.id!! }.take(50)
            val thumbMap = if (assetIds.isEmpty()) {
                emptyMap()
            } else {
                runCatching { api.getAssetThumbnails(assetIds.joinToString(",")) }
                    .getOrNull()?.body()?.data.orEmpty()
                    .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
                    .associate { it.targetId!! to it.imageUrl!! }
            }
            val items = raw.map { item ->
                val id = item.id!!
                CatalogItem(
                    id = id,
                    itemType = item.itemType ?: "Asset",
                    name = item.name?.takeIf { it.isNotBlank() } ?: "Item #$id",
                    description = item.description.orEmpty().trim(),
                    creatorName = item.creatorName?.takeIf { it.isNotBlank() } ?: "Roblox",
                    creatorVerified = item.creatorHasVerifiedBadge ?: false,
                    price = item.price ?: item.lowestPrice,
                    assetTypeId = item.assetType,
                    thumbnailUrl = thumbMap[id],
                )
            }
            RepoResult.Success(PaginatedResult(items, body?.nextPageCursor))
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao buscar itens de avatar.")
        } catch (_: Exception) {
            RepoResult.Error("Não foi possível carregar itens do catálogo.")
        }
    }

    suspend fun fetchOwnedInventoryByCategory(
        userId: Long,
        category: AvatarEditorCategory,
        cookie: String?,
    ): RepoResult<List<AvatarAssetItem>> = withContext(Dispatchers.IO) {
        val assetTypeId = category.inventoryAssetTypeId ?: return@withContext RepoResult.Success(emptyList())
        try {
            val resp = api.getUserInventoryByType(
                userId = userId,
                assetTypeId = assetTypeId,
                limit = 25,
                cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" },
            )
            if (resp.code() == 403) {
                return@withContext RepoResult.Error("Inventário privado nesta conta.")
            }
            if (!resp.isSuccessful) {
                return@withContext RepoResult.Error("Não foi possível carregar inventário (${resp.code()}).")
            }
            val raw = resp.body()?.data.orEmpty().filter { it.assetId != null }
            val ids = raw.map { it.assetId!! }.take(50)
            val thumbMap = if (ids.isEmpty()) emptyMap() else {
                runCatching { api.getAssetThumbnails(ids.joinToString(",")) }
                    .getOrNull()?.body()?.data.orEmpty()
                    .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
                    .associate { it.targetId!! to it.imageUrl!! }
            }
            val items = raw.map { it ->
                val id = it.assetId!!
                AvatarAssetItem(
                    id = id,
                    name = (it.name ?: it.assetName)?.takeIf { n -> n.isNotBlank() } ?: "Item #$id",
                    assetTypeId = it.assetType ?: assetTypeId,
                    assetTypeName = "",
                    thumbnailUrl = thumbMap[id],
                    isOwned = true,
                )
            }
            RepoResult.Success(items)
        } catch (_: IOException) {
            RepoResult.Error("Falha de rede ao consultar inventário.")
        } catch (_: Exception) {
            RepoResult.Error("Erro ao carregar itens do inventário.")
        }
    }

    /**
     * Saves avatar changes (rig type, body colors, equipped asset IDs) to Roblox using CSRF-protected endpoints.
     * Never simulates success if Roblox rejects any operation.
     */
    suspend fun saveAvatarChanges(
        cookie: String,
        targetType: AvatarType,
        targetColors: AvatarBodyColors,
        wearingAssetIds: List<Long>,
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = ".ROBLOSECURITY=$cookie"

            val typeResp = api.setPlayerAvatarType(
                cookieHeader = cookieHeader,
                body = SetAvatarTypeRequest(targetType.name),
            )
            if (!typeResp.isSuccessful) {
                return@withContext mapMutationError("alterar R6/R15", typeResp.code())
            }

            val colorsResp = api.setBodyColors(
                cookieHeader = cookieHeader,
                body = SetBodyColorsRequest(
                    headColorId = targetColors.headColorId,
                    torsoColorId = targetColors.torsoColorId,
                    rightArmColorId = targetColors.rightArmColorId,
                    leftArmColorId = targetColors.leftArmColorId,
                    rightLegColorId = targetColors.rightLegColorId,
                    leftLegColorId = targetColors.leftLegColorId,
                ),
            )
            if (!colorsResp.isSuccessful) {
                return@withContext mapMutationError("salvar cores do corpo", colorsResp.code())
            }

            val assetsResp = api.setWearingAssets(
                cookieHeader = cookieHeader,
                body = SetWearingAssetsRequest(wearingAssetIds.distinct()),
            )
            if (!assetsResp.isSuccessful) {
                return@withContext mapMutationError("salvar itens equipados", assetsResp.code())
            }

            RepoResult.Success(Unit)
        } catch (_: IOException) {
            RepoResult.Error("Sem conexão para salvar alterações do avatar no Roblox.")
        } catch (_: Exception) {
            RepoResult.Error("Erro inesperado ao salvar avatar no Roblox.")
        }
    }

    private fun mapMutationError(action: String, code: Int): RepoResult.Error {
        return when (code) {
            401 -> RepoResult.Error("Sessão expirada ao $action. Faça login novamente.", isAuthError = true)
            403 -> RepoResult.Error("O Roblox recusou $action (permissão ou token CSRF rejeitado).")
            429 -> RepoResult.Error("Muitas alterações rápidas ao $action. Aguarde alguns segundos.")
            else -> RepoResult.Error("Falha ao $action no Roblox (HTTP $code).")
        }
    }
}
