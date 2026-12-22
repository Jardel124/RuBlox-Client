package com.example.data.model

/**
 * Structured representation of a Roblox player's complete visual appearance,
 * conceptually adapted from RuStudio's `AvatarLook` (`crates/rustudio-engine/src/avatar.rs`),
 * separating body colors, scales, rig type, head/face, clothing, accessories (with adjustment meta),
 * layered clothing, and animations cleanly from networking DTOs.
 */
data class AvatarScales(
    val height: Float = 1.0f,
    val width: Float = 1.0f,
    val head: Float = 1.0f,
    val depth: Float = 1.0f,
    val proportion: Float = 0.0f,
    val bodyType: Float = 0.0f,
) {
    fun clamped(): AvatarScales = AvatarScales(
        height = height.coerceIn(0.85f, 1.15f),
        width = width.coerceIn(0.70f, 1.15f),
        head = head.coerceIn(0.80f, 1.25f),
        depth = depth.coerceIn(0.70f, 1.20f),
        proportion = proportion.coerceIn(0.0f, 1.0f),
        bodyType = bodyType.coerceIn(0.0f, 1.0f),
    )
}

data class AvatarAccessoryMeta(
    val order: Int = 0,
    val puffiness: Float = 1.0f,
    val position: Vec3Data = Vec3Data(),
    val rotation: Vec3Data = Vec3Data(),
    val scale: Vec3Data = Vec3Data(1f, 1f, 1f),
)

enum class AvatarAssetSlot {
    HEAD,
    DYNAMIC_HEAD,
    FACE,
    TORSO_PART,
    LEFT_ARM_PART,
    RIGHT_ARM_PART,
    LEFT_LEG_PART,
    RIGHT_LEG_PART,
    CLASSIC_TSHIRT,
    CLASSIC_SHIRT,
    CLASSIC_PANTS,
    HAT,
    HAIR,
    FACE_ACCESSORY,
    NECK_ACCESSORY,
    SHOULDER_ACCESSORY,
    FRONT_ACCESSORY,
    BACK_ACCESSORY,
    WAIST_ACCESSORY,
    LAYERED_JACKET,
    LAYERED_SWEATER,
    LAYERED_SHIRT,
    LAYERED_PANTS,
    LAYERED_SHORTS,
    LAYERED_DRESS,
    LAYERED_SHOES,
    ANIMATION,
    OTHER;

    companion object {
        /** Maps official Roblox AssetType IDs (matching avatar_apply.luau / Roblox docs). */
        fun fromAssetTypeId(id: Int): AvatarAssetSlot = when (id) {
            2 -> CLASSIC_TSHIRT
            8 -> HAT
            11 -> CLASSIC_SHIRT
            12 -> CLASSIC_PANTS
            17 -> HEAD
            18 -> FACE
            27 -> TORSO_PART
            28 -> RIGHT_ARM_PART
            29 -> LEFT_ARM_PART
            30 -> LEFT_LEG_PART
            31 -> RIGHT_LEG_PART
            41 -> HAIR
            42 -> FACE_ACCESSORY
            43 -> NECK_ACCESSORY
            44 -> SHOULDER_ACCESSORY
            45 -> FRONT_ACCESSORY
            46 -> BACK_ACCESSORY
            47 -> WAIST_ACCESSORY
            48, 50, 51, 52, 53, 54, 55, 78 -> ANIMATION
            64 -> LAYERED_SHIRT
            65 -> LAYERED_PANTS
            66 -> LAYERED_PANTS
            67 -> LAYERED_JACKET
            68 -> LAYERED_SWEATER
            69 -> LAYERED_SHORTS
            70, 71 -> LAYERED_SHOES
            72 -> LAYERED_DRESS
            79 -> DYNAMIC_HEAD
            else -> OTHER
        }
    }
}

data class ResolvedBodyColorsRgb(
    val head: Int = 0xFFF5CD30.toInt(),
    val torso: Int = 0xFF0D69AC.toInt(),
    val rightArm: Int = 0xFFF5CD30.toInt(),
    val leftArm: Int = 0xFFF5CD30.toInt(),
    val rightLeg: Int = 0xFFA4BD47.toInt(),
    val leftLeg: Int = 0xFFA4BD47.toInt(),
)

data class AvatarLook(
    val rigType: AvatarType = AvatarType.R15,
    val bodyColors: AvatarBodyColors = AvatarBodyColors(),
    val bodyColorsRgb: ResolvedBodyColorsRgb = ResolvedBodyColorsRgb(
        head = 0xFFF5CD30.toInt(),
        torso = 0xFF0D69AC.toInt(),
        rightArm = 0xFFF5CD30.toInt(),
        leftArm = 0xFFF5CD30.toInt(),
        rightLeg = 0xFFA4BD47.toInt(),
        leftLeg = 0xFFA4BD47.toInt(),
    ),
    val scales: AvatarScales = AvatarScales(),
    val headAsset: AvatarAssetItem? = null,
    val hasDynamicHead: Boolean = false,
    val faceAsset: AvatarAssetItem? = null,
    val classicTShirt: AvatarAssetItem? = null,
    val classicShirt: AvatarAssetItem? = null,
    val classicPants: AvatarAssetItem? = null,
    val hairAssets: List<AvatarAssetItem> = emptyList(),
    val hatAssets: List<AvatarAssetItem> = emptyList(),
    val accessories: List<AvatarAssetItem> = emptyList(),
    val layeredClothing: List<AvatarAssetItem> = emptyList(),
    val animationAssets: List<AvatarAssetItem> = emptyList(),
    val defaultShirtApplied: Boolean = false,
    val defaultPantsApplied: Boolean = false,
    val unavailableAssetIds: List<Long> = emptyList(),
) {
    val totalAccessoriesCount: Int
        get() = hairAssets.size + hatAssets.size + accessories.size

    companion object {
        /**
         * Equivalent to RuStudio's `info_from_json` + `look_from_info`:
         * parses BrickColor IDs, optional RGB strings from `bodyColorsModel`,
         * scales, typed clothing/accessories, and adjustment meta safely.
         */
        fun fromConfig(config: AvatarConfig, rgbOverrides: ResolvedBodyColorsRgb? = null): AvatarLook {
            val assets = config.wearingAssets
            val head = assets.firstOrNull {
                val s = AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)
                s == AvatarAssetSlot.DYNAMIC_HEAD || s == AvatarAssetSlot.HEAD
            }
            val dynamicHead = assets.any {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.DYNAMIC_HEAD
            }
            val face = assets.firstOrNull {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.FACE
            }
            val tShirt = assets.firstOrNull {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.CLASSIC_TSHIRT
            }
            val shirt = assets.firstOrNull {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.CLASSIC_SHIRT
            }
            val pants = assets.firstOrNull {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.CLASSIC_PANTS
            }
            val hair = assets.filter {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.HAIR
            }
            val hats = assets.filter {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.HAT
            }
            val accs = assets.filter {
                when (AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)) {
                    AvatarAssetSlot.FACE_ACCESSORY,
                    AvatarAssetSlot.NECK_ACCESSORY,
                    AvatarAssetSlot.SHOULDER_ACCESSORY,
                    AvatarAssetSlot.FRONT_ACCESSORY,
                    AvatarAssetSlot.BACK_ACCESSORY,
                    AvatarAssetSlot.WAIST_ACCESSORY,
                    -> true
                    else -> false
                }
            }
            val layered = assets.filter {
                when (AvatarAssetSlot.fromAssetTypeId(it.assetTypeId)) {
                    AvatarAssetSlot.LAYERED_JACKET,
                    AvatarAssetSlot.LAYERED_SWEATER,
                    AvatarAssetSlot.LAYERED_SHIRT,
                    AvatarAssetSlot.LAYERED_PANTS,
                    AvatarAssetSlot.LAYERED_SHORTS,
                    AvatarAssetSlot.LAYERED_DRESS,
                    AvatarAssetSlot.LAYERED_SHOES,
                    -> true
                    else -> false
                }
            }.sortedBy { it.meta?.order ?: 0 }
            val anims = assets.filter {
                AvatarAssetSlot.fromAssetTypeId(it.assetTypeId) == AvatarAssetSlot.ANIMATION
            }
            val bc = config.bodyColors
            val resolvedRgb = rgbOverrides ?: ResolvedBodyColorsRgb(
                head = RobloxBrickColorPalette.colorHexForId(bc.headColorId).toInt(),
                torso = RobloxBrickColorPalette.colorHexForId(bc.torsoColorId).toInt(),
                rightArm = RobloxBrickColorPalette.colorHexForId(bc.rightArmColorId).toInt(),
                leftArm = RobloxBrickColorPalette.colorHexForId(bc.leftArmColorId).toInt(),
                rightLeg = RobloxBrickColorPalette.colorHexForId(bc.rightLegColorId).toInt(),
                leftLeg = RobloxBrickColorPalette.colorHexForId(bc.leftLegColorId).toInt(),
            )
            return AvatarLook(
                rigType = config.avatarType,
                bodyColors = bc,
                bodyColorsRgb = resolvedRgb,
                scales = config.scales.clamped(),
                headAsset = head,
                hasDynamicHead = dynamicHead,
                faceAsset = face,
                classicTShirt = tShirt,
                classicShirt = shirt,
                classicPants = pants,
                hairAssets = hair,
                hatAssets = hats,
                accessories = accs,
                layeredClothing = layered,
                animationAssets = anims,
                defaultShirtApplied = config.defaultShirtApplied,
                defaultPantsApplied = config.defaultPantsApplied,
                unavailableAssetIds = assets.filter { it.isUnavailable }.map { it.id },
            )
        }

        /** Parses Roblox `bodyColorsModel` RGB strings like `"243, 234, 150"`, `"#RRGGBB"`, or `"RRGGBB"`. */
        fun parseRgbColor(raw: String?, fallbackBrickId: Int): Int {
            val clean = raw?.trim().orEmpty()
            val hexCandidate = clean.removePrefix("#")
            if (hexCandidate.length == 6 && hexCandidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                val rgb = hexCandidate.toIntOrNull(16)
                if (rgb != null) return (0xFF shl 24) or rgb
            }
            if (hexCandidate.length == 8 && hexCandidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                val argb = hexCandidate.toLongOrNull(16)
                if (argb != null) return argb.toInt()
            }
            val parts = clean.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (parts.size == 3 && parts.all { it in 0..255 }) {
                return (0xFF shl 24) or (parts[0] shl 16) or (parts[1] shl 8) or parts[2]
            }
            return RobloxBrickColorPalette.colorHexForId(fallbackBrickId).toInt()
        }

        /** Maps DTO directly into [AvatarLook] (RuStudio `info_from_json`). */
        fun fromDto(dto: AvatarStateResponse): AvatarLook {
            val bcDto = dto.bodyColors
            val modelDto = dto.bodyColorsModel
            val bc = AvatarBodyColors(
                headColorId = bcDto?.headColorId ?: modelDto?.headColorId ?: 24,
                torsoColorId = bcDto?.torsoColorId ?: modelDto?.torsoColorId ?: 23,
                rightArmColorId = bcDto?.rightArmColorId ?: modelDto?.rightArmColorId ?: 24,
                leftArmColorId = bcDto?.leftArmColorId ?: modelDto?.leftArmColorId ?: 24,
                rightLegColorId = bcDto?.rightLegColorId ?: modelDto?.rightLegColorId ?: 119,
                leftLegColorId = bcDto?.leftLegColorId ?: modelDto?.leftLegColorId ?: 119,
            )
            val rgb = ResolvedBodyColorsRgb(
                head = parseRgbColor(modelDto?.headColor, bc.headColorId),
                torso = parseRgbColor(modelDto?.torsoColor, bc.torsoColorId),
                rightArm = parseRgbColor(modelDto?.rightArmColor, bc.rightArmColorId),
                leftArm = parseRgbColor(modelDto?.leftArmColor, bc.leftArmColorId),
                rightLeg = parseRgbColor(modelDto?.rightLegColor, bc.rightLegColorId),
                leftLeg = parseRgbColor(modelDto?.leftLegColor, bc.leftLegColorId),
            )
            val scales = AvatarScales(
                height = dto.scales?.height ?: 1f,
                width = dto.scales?.width ?: 1f,
                head = dto.scales?.head ?: 1f,
                depth = dto.scales?.depth ?: 1f,
                proportion = dto.scales?.proportion ?: 0f,
                bodyType = dto.scales?.bodyType ?: 0f,
            ).clamped()
            val assets = dto.assets.orEmpty().filter { it.id != null }.map { a ->
                val metaDto = a.meta
                AvatarAssetItem(
                    id = a.id!!,
                    name = a.name?.takeIf { it.isNotBlank() } ?: "Item #${a.id}",
                    assetTypeId = a.assetType?.id ?: 0,
                    assetTypeName = a.assetType?.name.orEmpty(),
                    isEquipped = true,
                    isOwned = true,
                    meta = metaDto?.let {
                        AvatarAccessoryMeta(
                            order = it.order ?: 0,
                            puffiness = it.puffiness ?: 1f,
                            position = Vec3Data(it.position?.x ?: 0f, it.position?.y ?: 0f, it.position?.z ?: 0f),
                            rotation = Vec3Data(it.rotation?.x ?: 0f, it.rotation?.y ?: 0f, it.rotation?.z ?: 0f),
                            scale = Vec3Data(it.scale?.x ?: 1f, it.scale?.y ?: 1f, it.scale?.z ?: 1f),
                        )
                    },
                )
            }
            val cfg = AvatarConfig(
                avatarType = AvatarType.fromString(dto.playerAvatarType),
                bodyColors = bc,
                bodyColorsRgb = rgb,
                wearingAssets = assets,
                scales = scales,
                defaultShirtApplied = dto.defaultShirtApplied ?: false,
                defaultPantsApplied = dto.defaultPantsApplied ?: false,
            )
            return fromConfig(cfg, rgbOverrides = rgb)
        }
    }
}
