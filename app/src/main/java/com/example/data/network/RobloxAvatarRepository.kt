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
        val look = com.example.data.model.AvatarLook.fromDto(dto)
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
        val mappedAssets = rawAssets.map { a ->
            val id = a.id!!
            val metaDto = a.meta
            AvatarAssetItem(
                id = id,
                name = a.name?.takeIf { it.isNotBlank() } ?: "Item #$id",
                assetTypeId = a.assetType?.id ?: 0,
                assetTypeName = a.assetType?.name.orEmpty(),
                thumbnailUrl = thumbMap[id],
                isEquipped = true,
                isOwned = true,
                meta = metaDto?.let {
                    com.example.data.model.AvatarAccessoryMeta(
                        order = it.order ?: 0,
                        puffiness = it.puffiness ?: 1f,
                        position = Vec3Data(it.position?.x ?: 0f, it.position?.y ?: 0f, it.position?.z ?: 0f),
                        rotation = Vec3Data(it.rotation?.x ?: 0f, it.rotation?.y ?: 0f, it.rotation?.z ?: 0f),
                        scale = Vec3Data(it.scale?.x ?: 1f, it.scale?.y ?: 1f, it.scale?.z ?: 1f),
                    )
                },
            )
        }
        return AvatarConfig(
            avatarType = look.rigType,
            bodyColors = look.bodyColors,
            bodyColorsRgb = look.bodyColorsRgb,
            wearingAssets = mappedAssets,
            scales = look.scales,
            defaultShirtApplied = look.defaultShirtApplied,
            defaultPantsApplied = look.defaultPantsApplied,
        )
    }

    /**
     * Fetches the real 3D Avatar OBJ + MTL + PNG textures from Roblox's official endpoint:
     *   GET https://thumbnails.roblox.com/v1/users/avatar-3d?userId={userId}
     * Polls briefly when Roblox returns state=Pending.
     * Transparently reports AuthRestricted when Roblox requires authentication.
     */
    suspend fun fetchAvatar3DBundle(
        userId: Long,
        cookie: String?,
    ): Avatar3DLoadResult = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
            var payload = api.getUserAvatar3D(userId = userId, cookieHeader = cookieHeader).let { resp ->
                if (resp.code() == 401 || resp.code() == 403) {
                    return@withContext Avatar3DLoadResult.AuthRestricted(
                        "Avatar 3D externo requer sessão válida no Roblox. Exibindo rig 3D real com cores, escalas e itens."
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext Avatar3DLoadResult.Unavailable(
                        "Modelo 3D externo indisponível (HTTP ${resp.code()})."
                    )
                }
                resp.body()
            }

            // Poll up to 3 times if Roblox is still rendering the avatar-3d manifest
            var attempts = 0
            while (payload?.state.equals("Pending", ignoreCase = true) && attempts < 3) {
                attempts++
                kotlinx.coroutines.delay(900L * attempts)
                val pollResp = api.getUserAvatar3D(userId = userId, cookieHeader = cookieHeader)
                if (!pollResp.isSuccessful) break
                payload = pollResp.body()
            }

            val state = payload?.state.orEmpty()
            val manifestUrl = payload?.imageUrl

            if (state.equals("Pending", ignoreCase = true)) {
                return@withContext Avatar3DLoadResult.Unavailable(
                    "O Roblox ainda está gerando o modelo 3D. Toque em atualizar em alguns segundos."
                )
            }
            if (!state.equals("Completed", ignoreCase = true) || manifestUrl.isNullOrBlank()) {
                return@withContext Avatar3DLoadResult.Unavailable(
                    "Modelo 3D completo ainda não disponível (${state.ifBlank { "indisponível" }})."
                )
            }

            val manifestJson = assetCache.fetchTextByUrl(manifestUrl)
                ?: return@withContext Avatar3DLoadResult.Unavailable(
                    "Falha ao baixar manifesto 3D em rbxcdn.com."
                )
            val dto = manifestAdapter.fromJson(manifestJson)
                ?: return@withContext Avatar3DLoadResult.Unavailable("Manifesto 3D inválido.")
            val objHash = dto.obj.orEmpty()
            val mtlHash = dto.mtl.orEmpty()
            if (objHash.isBlank()) {
                return@withContext Avatar3DLoadResult.Unavailable("Malha OBJ ausente no manifesto 3D.")
            }

            val texHashes = dto.textures.orEmpty().distinct().take(16)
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
            Avatar3DLoadResult.Unavailable("Sem conexão para baixar o modelo 3D.")
        } catch (_: Exception) {
            Avatar3DLoadResult.Unavailable("Erro ao processar o modelo 3D recebido.")
        }
    }

    /**
     * Fetches real Roblox 3D assets (accessories, hats, hair, custom body parts) via
     * `thumbnails.roblox.com/v1/assets-thumbnail-3d` (with Pending polling) +
     * `assetdelivery.roblox.com/v2/assetId/{id}` XML resolution for exact AttachmentPos,
     * real 585x559 Classic Shirt & Pants PNG templates, and transparent Face & T-Shirt decals.
     * Transparently tracks unavailable/restricted asset IDs.
     */
    suspend fun fetchAvatarVisualAssets(
        config: AvatarConfig,
        cookie: String?,
    ): com.example.data.model.AvatarVisualAssets = withContext(Dispatchers.IO) {
        val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
        val meshTargets = config.wearingAssets.filter { item ->
            when (com.example.data.model.AvatarAssetSlot.fromAssetTypeId(item.assetTypeId)) {
                com.example.data.model.AvatarAssetSlot.HAT,
                com.example.data.model.AvatarAssetSlot.HAIR,
                com.example.data.model.AvatarAssetSlot.FACE_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.NECK_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.SHOULDER_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.FRONT_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.BACK_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.WAIST_ACCESSORY,
                com.example.data.model.AvatarAssetSlot.DYNAMIC_HEAD,
                com.example.data.model.AvatarAssetSlot.HEAD,
                -> true
                else -> false
            }
        }.distinctBy { it.id }.take(12)

        val faceItem = config.wearingAssets.firstOrNull {
            com.example.data.model.AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == com.example.data.model.AvatarAssetSlot.FACE
        }
        val tShirtItem = config.wearingAssets.firstOrNull {
            com.example.data.model.AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == com.example.data.model.AvatarAssetSlot.CLASSIC_TSHIRT
        }
        val shirtItem = config.wearingAssets.firstOrNull {
            com.example.data.model.AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == com.example.data.model.AvatarAssetSlot.CLASSIC_SHIRT
        }
        val pantsItem = config.wearingAssets.firstOrNull {
            com.example.data.model.AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == com.example.data.model.AvatarAssetSlot.CLASSIC_PANTS
        }

        val loadedMeshes = mutableMapOf<Long, com.example.data.model.LoadedAsset3DMesh>()
        val accessorySpecs = mutableMapOf<Long, com.example.data.model.ParsedAccessorySpec>()
        val unavailableIds = mutableSetOf<Long>()
        var restrictedCount = 0

        coroutineScope {
            // 1. Fetch Accessory 3D OBJ/MTL (with Pending polling) + AssetDelivery XML specs + FileMesh fallback
            val meshJobs = meshTargets.map { item ->
                async {
                    val xmlSpec = fetchAccessoryXmlSpec(item.id, cookieHeader)
                    var (mesh, wasRestricted) = fetchAsset3DMeshWithPolling(item.id, cookieHeader)
                    if (mesh == null && xmlSpec?.meshId != null) {
                        val meshBytes = fetchAssetDeliveryBytes(xmlSpec.meshId, cookieHeader)
                        val objStr = meshBytes?.takeIf { com.example.avatar3d.RobloxFileMeshParser.isRobloxFileMesh(it) }
                            ?.let { com.example.avatar3d.RobloxFileMeshParser.toObjString(it) }
                        if (!objStr.isNullOrBlank()) {
                            val texKey = "rbx_tex_${xmlSpec.textureId ?: item.id}"
                            val texPath = xmlSpec.textureId?.let { tid ->
                                resolveClothingOrDecalPng(tid, cookieHeader)
                            }
                            val mtl = if (texPath != null) "newmtl rbx_mesh\nKd 1 1 1\nmap_Kd $texKey" else ""
                            mesh = com.example.data.model.LoadedAsset3DMesh(
                                assetId = item.id,
                                objContent = objStr,
                                mtlContent = mtl,
                                textureFiles = if (texPath != null) mapOf(texKey to texPath) else emptyMap(),
                            )
                            wasRestricted = false
                        }
                    }
                    Triple(item.id, Pair(mesh, xmlSpec), wasRestricted)
                }
            }

            // 2. Fetch real underlying clothing & face transparent PNGs via AssetDelivery XML -> image CDN
            val facePathDef = async {
                faceItem?.let { resolveClothingOrDecalPng(it.id, cookieHeader) }
            }
            val tShirtPathDef = async {
                tShirtItem?.let { resolveClothingOrDecalPng(it.id, cookieHeader) }
            }
            val shirtPathDef = async {
                shirtItem?.let { resolveClothingOrDecalPng(it.id, cookieHeader) }
            }
            val pantsPathDef = async {
                pantsItem?.let { resolveClothingOrDecalPng(it.id, cookieHeader) }
            }

            // Fallback thumbnails (420x420) if AssetDelivery XML requires cookie or fails for Face/T-Shirt
            val thumbIds = listOfNotNull(faceItem?.id, tShirtItem?.id).distinct()
            val thumbFallbackDef = async {
                if (thumbIds.isEmpty()) emptyMap()
                else runCatching {
                    api.getAssetThumbnails(
                        assetIds = thumbIds.joinToString(","),
                        size = "420x420",
                        format = "Png",
                    )
                }.getOrNull()?.body()?.data.orEmpty()
                    .filter { it.targetId != null && !it.imageUrl.isNullOrBlank() }
                    .associate { it.targetId!! to it.imageUrl!! }
            }

            meshJobs.forEach { job ->
                val (assetId, pair, wasRestricted) = job.await()
                val (mesh, xmlSpec) = pair
                if (xmlSpec != null) {
                    accessorySpecs[assetId] = xmlSpec
                }
                if (mesh != null) {
                    loadedMeshes[assetId] = mesh
                } else {
                    unavailableIds.add(assetId)
                    if (wasRestricted) restrictedCount++
                }
            }

            val thumbUrls = thumbFallbackDef.await()
            val resolvedFace = facePathDef.await() ?: faceItem?.id?.let { id ->
                thumbUrls[id]?.let { assetCache.fetchFileByUrl(it)?.absolutePath }
            }
            val resolvedTShirt = tShirtPathDef.await() ?: tShirtItem?.id?.let { id ->
                thumbUrls[id]?.let { assetCache.fetchFileByUrl(it)?.absolutePath }
            }
            val resolvedShirt = shirtPathDef.await()
            val resolvedPants = pantsPathDef.await()

            com.example.data.model.AvatarVisualAssets(
                asset3DMeshes = loadedMeshes,
                accessorySpecs = accessorySpecs,
                faceTexturePath = resolvedFace,
                tShirtTexturePath = resolvedTShirt,
                shirtTexturePath = resolvedShirt,
                pantsTexturePath = resolvedPants,
                unavailableAssetIds = unavailableIds,
                restrictedCount = restrictedCount,
            )
        }
    }

    private suspend fun fetchAsset3DMeshWithPolling(
        assetId: Long,
        cookieHeader: String?,
    ): Pair<com.example.data.model.LoadedAsset3DMesh?, Boolean> {
        try {
            var resp = api.getAssetThumbnail3D(assetId, cookieHeader)
            if (resp.code() == 401 || resp.code() == 403) {
                return null to true
            }
            if (!resp.isSuccessful) {
                return null to false
            }
            var payload = resp.body()
            var pollAttempt = 0
            while (payload?.state.equals("Pending", ignoreCase = true) && pollAttempt < 3) {
                pollAttempt++
                kotlinx.coroutines.delay(550L * pollAttempt)
                resp = api.getAssetThumbnail3D(assetId, cookieHeader)
                if (!resp.isSuccessful) break
                payload = resp.body()
            }
            val manifestUrl = payload?.imageUrl
            if (!payload?.state.equals("Completed", ignoreCase = true) || manifestUrl.isNullOrBlank()) {
                return null to false
            }
            val manifestJson = assetCache.fetchTextByUrl(manifestUrl) ?: return null to false
            val dto = manifestAdapter.fromJson(manifestJson) ?: return null to false
            val objHash = dto.obj.orEmpty()
            if (objHash.isBlank()) return null to false
            val mtlHash = dto.mtl.orEmpty()
            val objText = assetCache.fetchTextByHash(objHash) ?: return null to false
            val mtlText = if (mtlHash.isNotBlank()) assetCache.fetchTextByHash(mtlHash).orEmpty() else ""
            val texMap = dto.textures.orEmpty().distinct().take(6).mapNotNull { hash ->
                assetCache.fetchFileByHash(hash)?.absolutePath?.let { path -> hash to path }
            }.toMap()
            return com.example.data.model.LoadedAsset3DMesh(
                assetId = assetId,
                objContent = objText,
                mtlContent = mtlText,
                textureFiles = texMap,
            ) to false
        } catch (_: Exception) {
            return null to false
        }
    }

    /**
     * Fetches real Roblox asset bytes via:
     * 1. `assetdelivery.roblox.com/v2/assetId/{id}` -> CDN location (no cookies sent to CDN)
     * 2. Fallback to `assetdelivery.roblox.com/v1/asset/?id={id}` (handling manual 301..308 Location redirect safely)
     */
    suspend fun fetchAssetDeliveryBytes(assetId: Long, cookieHeader: String?): ByteArray? = withContext(Dispatchers.IO) {
        if (assetId <= 0L) return@withContext null
        // 1. Try v2 JSON location endpoint
        runCatching {
            val v2 = api.getAssetDeliveryV2(assetId, cookieHeader)
            if (v2.isSuccessful) {
                val loc = v2.body()?.locations?.firstOrNull()?.location
                if (!loc.isNullOrBlank()) {
                    assetCache.fetchRawBytesByUrl(loc)?.let { return@withContext it }
                }
            }
        }
        // 2. Fallback to v1 endpoint (manual redirect because followRedirects=false preserves security)
        runCatching {
            val v1 = api.getAssetDeliveryV1(assetId = assetId, cookieHeader = cookieHeader)
            when {
                v1.code() in 301..308 -> {
                    val redirectUrl = v1.headers()["Location"]
                    if (com.example.data.security.RobloxDomainValidator.isOfficialAssetDownloadUrl(redirectUrl)) {
                        assetCache.fetchRawBytesByUrl(redirectUrl!!)?.let { return@withContext it }
                    }
                }
                v1.isSuccessful -> {
                    v1.body()?.use { body ->
                        val bytes = body.bytes()
                        if (bytes.isNotEmpty()) return@withContext bytes
                    }
                }
            }
        }
        null
    }

    suspend fun fetchKeyframeSequenceByRbxAssetId(
        uriOrId: String,
        rigType: AvatarType,
        cookie: String?,
    ): RepoResult<com.example.avatar3d.RbxKeyframeSequence> = withContext(Dispatchers.IO) {
        val parsed = com.example.avatar3d.RbxAssetUri.parse(uriOrId)
            ?: return@withContext RepoResult.Error("ID rbxasset:// inválido.")

        // Follow built-in official Roblox animation table first (instant, zero latency)
        com.example.avatar3d.RobloxOfficialAnimations.resolveBuiltInByUri(parsed.canonicalUri, rigType)?.let {
            return@withContext RepoResult.Success(it)
        }

        val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
        val bytes = fetchAssetDeliveryBytes(parsed.id, cookieHeader)
            ?: return@withContext RepoResult.Error(
                "Não foi possível baixar ${parsed.canonicalUri} (asset privado, indisponível ou sem conexão)."
            )

        val isSupportedContainer = com.example.avatar3d.RobloxAssetXmlParser.isRobloxXml(bytes) ||
            com.example.avatar3d.RobloxRbxmBinaryParser.isBinaryRbxm(bytes)
        if (!isSupportedContainer) {
            return@withContext RepoResult.Error(
                "O asset ${parsed.canonicalUri} não é um KeyframeSequence ou Animation do Roblox compatível."
            )
        }

        // Direct KeyframeSequence (XML or Binary RBXM with LZ4/raw chunks)
        com.example.avatar3d.KeyframeSequenceParser.parseBytes(
            bytes = bytes,
            rbxAssetId = parsed.canonicalUri,
            rigTypeHint = rigType,
        )?.let { seq ->
            return@withContext RepoResult.Success(seq)
        }

        // Follow <Item class="Animation"> pointer (`AnimationId`) in XML or Binary RBXM
        val innerUri = com.example.avatar3d.KeyframeSequenceParser.extractTargetAnimationIdFromBytes(bytes)
            ?: return@withContext RepoResult.Error(
                "O asset ${parsed.canonicalUri} não contém KeyframeSequence legível (ou usa compressão ZSTD não suportada)."
            )

        com.example.avatar3d.RobloxOfficialAnimations.resolveBuiltInByUri(innerUri.canonicalUri, rigType)?.let {
            return@withContext RepoResult.Success(it.copy(rbxAssetId = parsed.canonicalUri))
        }

        val innerBytes = fetchAssetDeliveryBytes(innerUri.id, cookieHeader)
            ?: return@withContext RepoResult.Error("Falha ao baixar KeyframeSequence ${innerUri.canonicalUri}.")

        val seq = com.example.avatar3d.KeyframeSequenceParser.parseBytes(
            bytes = innerBytes,
            rbxAssetId = parsed.canonicalUri,
            rigTypeHint = rigType,
        ) ?: return@withContext RepoResult.Error(
            "Falha ao ler keyframes de ${innerUri.canonicalUri}."
        )

        RepoResult.Success(seq)
    }

    suspend fun fetchPlaceFileBytes(placeId: Long, cookie: String?): ByteArray? = withContext(Dispatchers.IO) {
        if (placeId <= 0L) return@withContext null
        val cookieHeader = cookie?.let { ".ROBLOSECURITY=$it" }
        // 1. Try standard AssetDelivery v2 & v1
        val bytes = fetchAssetDeliveryBytes(placeId, cookieHeader)
        if (bytes != null && bytes.size >= 16) {
            return@withContext bytes
        }
        null
    }

    suspend fun fetchPublicPlaceXml(placeId: Long, cookie: String?): String? = withContext(Dispatchers.IO) {
        val bytes = fetchPlaceFileBytes(placeId, cookie) ?: return@withContext null
        if (!com.example.avatar3d.RobloxAssetXmlParser.isRobloxXml(bytes)) return@withContext null
        String(bytes, Charsets.UTF_8)
    }

    private suspend fun fetchAccessoryXmlSpec(
        assetId: Long,
        cookieHeader: String?,
    ): com.example.data.model.ParsedAccessorySpec? {
        val bytes = fetchAssetDeliveryBytes(assetId, cookieHeader) ?: return null
        if (com.example.avatar3d.RobloxAssetXmlParser.isRobloxXml(bytes)) {
            val xml = String(bytes, Charsets.UTF_8)
            return com.example.avatar3d.RobloxAssetXmlParser.parseAccessorySpec(assetId, xml)
        }
        return com.example.avatar3d.RobloxAssetXmlParser.parseBinaryRbxmFallback(assetId, bytes)
    }

    private suspend fun resolveClothingOrDecalPng(
        assetId: Long,
        cookieHeader: String?,
    ): String? {
        val bytes = fetchAssetDeliveryBytes(assetId, cookieHeader) ?: return null
        val underlyingImageId: Long? = when {
            com.example.avatar3d.RobloxAssetXmlParser.isRobloxXml(bytes) -> {
                val xml = String(bytes, Charsets.UTF_8)
                com.example.avatar3d.RobloxAssetXmlParser.extractClothingOrFaceImageId(xml)
            }
            com.example.avatar3d.RobloxRbxmBinaryParser.isBinaryRbxm(bytes) -> {
                com.example.avatar3d.RobloxRbxmBinaryParser.extractClothingOrFaceImageId(bytes)
            }
            else -> null
        }
        if (underlyingImageId != null && underlyingImageId > 0L) {
            val imgBytes = fetchAssetDeliveryBytes(underlyingImageId, cookieHeader) ?: return null
            return if (isImagePayload(imgBytes)) {
                assetCache.saveRawBytes("img_asset_$underlyingImageId", imgBytes)?.absolutePath
            } else null
        }
        if (isImagePayload(bytes)) {
            return assetCache.saveRawBytes("img_asset_$assetId", bytes)?.absolutePath
        }
        return null
    }

    private fun isImagePayload(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        return isPng || isJpeg
    }

    suspend fun fetchPublicServers(placeId: Long): RepoResult<List<com.example.data.model.PublicGameServer>> =
        withContext(Dispatchers.IO) {
            if (placeId <= 0L) return@withContext RepoResult.Error("placeId inválido.")
            try {
                val resp = api.getPublicGameServers(placeId = placeId, limit = 10)
                if (!resp.isSuccessful) {
                    return@withContext RepoResult.Error("Falha ao listar servidores (HTTP ${resp.code()}).")
                }
                val list = resp.body()?.data.orEmpty().mapNotNull { s ->
                    val id = s.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    com.example.data.model.PublicGameServer(
                        jobId = id,
                        playing = s.playing ?: 0,
                        maxPlayers = s.maxPlayers ?: 0,
                        fps = s.fps,
                        pingMs = s.ping,
                        name = s.name,
                    )
                }
                RepoResult.Success(list)
            } catch (_: IOException) {
                RepoResult.Error("Sem conexão para listar servidores públicos.")
            } catch (_: Exception) {
                RepoResult.Error("Erro ao interpretar servidores públicos.")
            }
        }

    /**
     * Real game-join negotiation against `gamejoin.roblox.com` (`/v1/join-game` or
     * `/v1/join-game-instance`), followed by a real RakNet UDP socket probe against the
     * returned server (`MachineAddress:ServerPort` or `UdmuxEndpoints`).
     * NEVER logs cookies, CSRF tokens, or returned authentication tickets.
     */
    suspend fun probeGameJoin(
        placeId: Long,
        cookie: String?,
        targetJobId: String? = null,
    ): com.example.data.model.GameJoinProbeResult = withContext(Dispatchers.IO) {
        if (placeId <= 0L) {
            return@withContext com.example.data.model.GameJoinProbeResult.Rejected(
                httpStatus = 0,
                internalStatus = null,
                reason = "placeId inválido ($placeId).",
            )
        }
        if (cookie.isNullOrBlank()) {
            return@withContext com.example.data.model.GameJoinProbeResult.AuthRequired(
                "Sessão Roblox ausente. O endpoint gamejoin.roblox.com exige autenticação."
            )
        }
        try {
            val attemptId = java.util.UUID.randomUUID().toString()
            val referer = "https://www.roblox.com/games/$placeId/"
            val cookieHeader = ".ROBLOSECURITY=$cookie"
            val resp = if (!targetJobId.isNullOrBlank()) {
                api.requestGameJoinInstance(
                    cookieHeader = cookieHeader,
                    referer = referer,
                    body = com.example.data.model.GameJoinInstanceRequestBody(
                        placeId = placeId,
                        gameId = targetJobId,
                        gameJoinAttemptId = attemptId,
                    ),
                )
            } else {
                api.requestGameJoin(
                    cookieHeader = cookieHeader,
                    referer = referer,
                    body = com.example.data.model.GameJoinRequestBody(
                        placeId = placeId,
                        gameJoinAttemptId = attemptId,
                    ),
                )
            }
            if (resp.code() == 401) {
                return@withContext com.example.data.model.GameJoinProbeResult.AuthRequired(
                    "Sessão expirada ou inválida (HTTP 401)."
                )
            }
            if (!resp.isSuccessful) {
                val reason = when (resp.code()) {
                    403 -> "Roblox bloqueou a solicitação (HTTP 403 — CSRF, desafio ou restrição de cliente externo)."
                    429 -> "Muitas tentativas rápidas de entrada (HTTP 429)."
                    else -> "Endpoint gamejoin retornou HTTP ${resp.code()}."
                }
                return@withContext com.example.data.model.GameJoinProbeResult.Rejected(
                    httpStatus = resp.code(),
                    internalStatus = null,
                    reason = reason,
                )
            }
            val body = resp.body()
            val internalStatus = body?.status ?: -1
            if (internalStatus == 0 || internalStatus == 2) {
                val js = body?.joinScript
                val udmux = js?.UdmuxEndpoints?.firstOrNull { !it.Address.isNullOrBlank() && (it.Port ?: 0) in 1..65535 }
                val target = when {
                    udmux != null -> com.example.data.model.ServerEndpointTarget(
                        address = udmux.Address!!,
                        port = udmux.Port!!,
                        isUdmuxProxy = true,
                        dataCenterId = js?.DataCenterId,
                    )
                    !js?.MachineAddress.isNullOrBlank() && (js?.ServerPort ?: 0) in 1..65535 -> {
                        com.example.data.model.ServerEndpointTarget(
                            address = js!!.MachineAddress!!,
                            port = js.ServerPort!!,
                            isUdmuxProxy = false,
                            dataCenterId = js.DataCenterId,
                        )
                    }
                    else -> null
                }
                val udpProbe = target?.let { RobloxServerConnector.probeServerUdp(it) }

                com.example.data.model.GameJoinProbeResult.TicketIssued(
                    httpStatus = resp.code(),
                    internalStatus = internalStatus,
                    hasJobId = !body?.jobId.isNullOrBlank() || !js?.JobId.isNullOrBlank(),
                    hasJoinScriptUrl = !body?.joinScriptUrl.isNullOrBlank(),
                    hasAuthenticationTicket = !body?.authenticationTicket.isNullOrBlank(),
                    queuePosition = body?.queuePosition ?: 0,
                    message = body?.message,
                    serverTarget = target,
                    udpProbe = udpProbe,
                )
            } else {
                com.example.data.model.GameJoinProbeResult.Rejected(
                    httpStatus = resp.code(),
                    internalStatus = internalStatus,
                    reason = body?.message?.takeIf { it.isNotBlank() }
                        ?: "Roblox recusou a entrada (status interno $internalStatus).",
                )
            }
        } catch (_: IOException) {
            com.example.data.model.GameJoinProbeResult.NetworkError("Sem conexão com gamejoin.roblox.com.")
        } catch (_: Exception) {
            com.example.data.model.GameJoinProbeResult.NetworkError("Erro ao interpretar resposta de gamejoin.roblox.com.")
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
     * Saves only changed avatar properties (rig type, body colors, scales, equipped assets)
     * to Roblox using CSRF-protected endpoints. Prevents unnecessary 429 rate-limit errors.
     * Never simulates success if Roblox rejects any operation.
     */
    suspend fun saveAvatarChanges(
        cookie: String,
        originalConfig: AvatarConfig,
        targetType: AvatarType,
        targetColors: AvatarBodyColors,
        targetScales: com.example.data.model.AvatarScales,
        wearingAssetIds: List<Long>,
    ): RepoResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = ".ROBLOSECURITY=$cookie"

            if (targetType != originalConfig.avatarType) {
                val typeResp = api.setPlayerAvatarType(
                    cookieHeader = cookieHeader,
                    body = SetAvatarTypeRequest(targetType.name),
                )
                if (!typeResp.isSuccessful) {
                    return@withContext mapMutationError("alterar R6/R15", typeResp.code())
                }
            }

            if (targetColors != originalConfig.bodyColors) {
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
            }

            val clampedScales = targetScales.clamped()
            if (clampedScales != originalConfig.scales.clamped()) {
                val scalesResp = api.setAvatarScales(
                    cookieHeader = cookieHeader,
                    body = com.example.data.model.SetScalesRequest(
                        height = clampedScales.height,
                        width = clampedScales.width,
                        head = clampedScales.head,
                        depth = clampedScales.depth,
                        proportion = clampedScales.proportion,
                        bodyType = clampedScales.bodyType,
                    ),
                )
                if (!scalesResp.isSuccessful) {
                    return@withContext mapMutationError("salvar escalas do corpo", scalesResp.code())
                }
            }

            val originalIds = originalConfig.wearingAssets.map { it.id }.toSet()
            val targetIds = wearingAssetIds.distinct()
            if (targetIds.toSet() != originalIds) {
                val assetsResp = api.setWearingAssets(
                    cookieHeader = cookieHeader,
                    body = SetWearingAssetsRequest(targetIds),
                )
                if (!assetsResp.isSuccessful) {
                    return@withContext mapMutationError("salvar itens equipados", assetsResp.code())
                }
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
