package com.example.data.model

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class AuthMethod {
    ROBLOX_WEBVIEW,
    COOKIE,
}

data class StoredSession(
    val cookieValue: String,
    val method: AuthMethod,
)

// --- Experiences ---

data class RobloxGame(
    val universeId: Long,
    val rootPlaceId: Long,
    val name: String,
    val description: String,
    val creatorName: String,
    val creatorId: Long,
    val creatorType: String,
    val creatorVerified: Boolean,
    val playing: Long,
    val visits: Long,
    val favorites: Long,
    val genre: String,
    val iconUrl: String?,
    val thumbnailUrl: String?,
    val upVotes: Long? = null,
    val downVotes: Long? = null,
    val isSponsored: Boolean = false,
) {
    val bestImageUrl: String?
        get() = thumbnailUrl ?: iconUrl

    val ratingPercent: Int?
        get() {
            val up = upVotes ?: return null
            val down = downVotes ?: return null
            val total = up + down
            if (total <= 0L) return null
            return ((up * 100.0) / total).toInt().coerceIn(0, 100)
        }
}

data class HomeCatalog(
    val featured: List<RobloxGame>,
    val popular: List<RobloxGame>,
    val mostPlayed: List<RobloxGame>,
    val recommendations: List<RobloxGame>,
    val continuePlaying: List<RobloxGame> = emptyList(),
    val sponsored: List<RobloxGame> = emptyList(),
) {
    val isEmpty: Boolean
        get() = featured.isEmpty() && popular.isEmpty() && mostPlayed.isEmpty() && recommendations.isEmpty()
}

// --- Social / Users / Presence ---

enum class PlayerPresenceType(val code: Int) {
    OFFLINE(0),
    ONLINE(1),
    IN_GAME(2),
    IN_STUDIO(3),
    INVISIBLE(4);

    companion object {
        fun fromCode(code: Int?): PlayerPresenceType =
            entries.firstOrNull { it.code == code } ?: OFFLINE
    }
}

enum class FriendshipStatus {
    SELF,
    FRIENDS,
    NOT_FRIENDS,
    REQUEST_SENT,
    REQUEST_RECEIVED,
    UNKNOWN,
}

data class RobloxPlayerSummary(
    val userId: Long,
    val username: String,
    val displayName: String,
    val hasVerifiedBadge: Boolean = false,
    val avatarHeadshotUrl: String? = null,
    val presenceType: PlayerPresenceType = PlayerPresenceType.OFFLINE,
    val lastLocation: String? = null,
    val currentPlaceId: Long? = null,
)

data class FriendRequestItem(
    val userId: Long,
    val username: String,
    val displayName: String,
    val hasVerifiedBadge: Boolean = false,
    val avatarHeadshotUrl: String? = null,
    val sentAtIso: String? = null,
    val mutualFriendsCount: Int? = null,
)

data class RobloxUserProfile(
    val userId: Long,
    val username: String,
    val displayName: String,
    val description: String,
    val createdIso: String?,
    val isBanned: Boolean,
    val hasVerifiedBadge: Boolean,
    val avatarHeadshotUrl: String?,
    val avatarFullUrl: String?,
    val friendsCount: Int?,
    val followersCount: Int?,
    val followingCount: Int?,
    val authMethod: AuthMethod? = null,
    val friendshipStatus: FriendshipStatus = FriendshipStatus.UNKNOWN,
    val createdExperiences: List<RobloxGame> = emptyList(),
    val presenceType: PlayerPresenceType = PlayerPresenceType.OFFLINE,
    val lastLocation: String? = null,
)

// --- Avatar & Avatar Editor ---

enum class AvatarType {
    R6,
    R15;

    companion object {
        fun fromString(value: String?): AvatarType =
            if (value.equals("R6", ignoreCase = true)) R6 else R15
    }
}

data class AvatarBodyColors(
    val headColorId: Int = 24,
    val torsoColorId: Int = 23,
    val rightArmColorId: Int = 24,
    val leftArmColorId: Int = 24,
    val rightLegColorId: Int = 119,
    val leftLegColorId: Int = 119,
)

data class AvatarAssetItem(
    val id: Long,
    val name: String,
    val assetTypeId: Int,
    val assetTypeName: String,
    val thumbnailUrl: String? = null,
    val isEquipped: Boolean = false,
    val isOwned: Boolean = true,
    val meta: AvatarAccessoryMeta? = null,
    val isUnavailable: Boolean = false,
)

data class AvatarConfig(
    val avatarType: AvatarType = AvatarType.R15,
    val bodyColors: AvatarBodyColors = AvatarBodyColors(),
    val bodyColorsRgb: ResolvedBodyColorsRgb? = null,
    val wearingAssets: List<AvatarAssetItem> = emptyList(),
    val scales: AvatarScales = AvatarScales(),
    val defaultShirtApplied: Boolean = false,
    val defaultPantsApplied: Boolean = false,
) {
    val heightScale: Float get() = scales.height
    val widthScale: Float get() = scales.width
    val headScale: Float get() = scales.head

    fun toAvatarLook(): AvatarLook = AvatarLook.fromConfig(this, bodyColorsRgb)
}

data class CatalogItem(
    val id: Long,
    val itemType: String,
    val name: String,
    val description: String,
    val creatorName: String,
    val creatorVerified: Boolean,
    val price: Int?,
    val assetTypeId: Int?,
    val thumbnailUrl: String? = null,
)

enum class AvatarEditorCategory(
    val labelResName: String,
    val catalogCategory: Int,
    val catalogSubcategory: Int?,
    val inventoryAssetTypeId: Int?,
    val keywordFallback: String,
) {
    CHARACTERS("avatar_cat_characters", 17, null, null, "character bundle"),
    HEAD("avatar_cat_head", 4, 15, 17, "head"),
    FACE("avatar_cat_face", 4, 10, 18, "face"),
    HAIR("avatar_cat_hair", 4, 20, 41, "hair"),
    HATS("avatar_cat_hats", 11, 9, 8, "hat"),
    ACCESSORIES("avatar_cat_accessories", 11, null, 42, "accessory"),
    CLASSIC_CLOTHING("avatar_cat_classic", 3, 56, 2, "classic t-shirt"),
    LAYERED_CLOTHING("avatar_cat_layered", 3, 64, 67, "jacket"),
    SHIRTS("avatar_cat_shirts", 3, 56, 11, "shirt"),
    PANTS("avatar_cat_pants", 3, 57, 12, "pants"),
    ANIMATIONS("avatar_cat_animations", 12, 38, 48, "animation"),
    BODY("avatar_cat_body", 4, null, null, "body"),
}

// --- Real 3D Avatar (OBJ/MTL/Textures from thumbnails/v1/users/avatar-3d) ---

data class Vec3Data(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f)

data class Avatar3DCamera(
    val position: Vec3Data = Vec3Data(0f, 3f, 9f),
    val direction: Vec3Data = Vec3Data(0f, 0f, -1f),
    val fov: Float = 35f,
)

data class Avatar3DAabb(
    val min: Vec3Data = Vec3Data(-1.5f, 0f, -1.5f),
    val max: Vec3Data = Vec3Data(1.5f, 5.5f, 1.5f),
)

data class Avatar3DManifest(
    val camera: Avatar3DCamera,
    val aabb: Avatar3DAabb,
    val objHash: String,
    val mtlHash: String,
    val textureHashes: List<String>,
)

data class Avatar3DAssetBundle(
    val manifest: Avatar3DManifest,
    val objContent: String,
    val mtlContent: String,
    val textureFiles: Map<String, String>, // hash -> absolute cached local file path
)

sealed class Avatar3DLoadResult {
    data class Success(val bundle: Avatar3DAssetBundle) : Avatar3DLoadResult()
    data class AuthRestricted(val message: String) : Avatar3DLoadResult()
    data class Unavailable(val message: String) : Avatar3DLoadResult()
}

data class LoadedAsset3DMesh(
    val assetId: Long,
    val objContent: String,
    val mtlContent: String,
    val textureFiles: Map<String, String>,
)

data class Mat3Data(
    val r00: Float = 1f, val r01: Float = 0f, val r02: Float = 0f,
    val r10: Float = 0f, val r11: Float = 1f, val r12: Float = 0f,
    val r20: Float = 0f, val r21: Float = 0f, val r22: Float = 1f,
)

data class ParsedAccessorySpec(
    val assetId: Long,
    val attachmentName: String? = null,
    val attachmentPos: Vec3Data = Vec3Data(0f, 0f, 0f),
    val meshScale: Vec3Data = Vec3Data(1f, 1f, 1f),
    val meshId: Long? = null,
    val textureId: Long? = null,
    val partSize: Vec3Data? = null,
    val attachmentRot: Mat3Data? = null,
)

data class AvatarVisualAssets(
    val asset3DMeshes: Map<Long, LoadedAsset3DMesh> = emptyMap(),
    val accessorySpecs: Map<Long, ParsedAccessorySpec> = emptyMap(),
    val faceTexturePath: String? = null,
    val tShirtTexturePath: String? = null,
    val shirtTexturePath: String? = null,
    val pantsTexturePath: String? = null,
    val unavailableAssetIds: Set<Long> = emptySet(),
    val restrictedCount: Int = 0,
)

data class PublicGameServer(
    val jobId: String,
    val playing: Int,
    val maxPlayers: Int,
    val fps: Float?,
    val pingMs: Int?,
    val name: String? = null,
)

data class ServerEndpointTarget(
    val address: String,
    val port: Int,
    val isUdmuxProxy: Boolean,
    val dataCenterId: Int? = null,
)

data class ServerUdpProbeResult(
    val targetAddress: String,
    val targetPort: Int,
    val isUdmuxProxy: Boolean,
    val pongReceived: Boolean,
    val handshakeReplyReceived: Boolean,
    val rttMs: Long?,
    val summary: String,
)

sealed interface GameJoinProbeResult {
    data class TicketIssued(
        val httpStatus: Int,
        val internalStatus: Int,
        val hasJobId: Boolean,
        val hasJoinScriptUrl: Boolean,
        val hasAuthenticationTicket: Boolean,
        val queuePosition: Int,
        val message: String?,
        val serverTarget: ServerEndpointTarget? = null,
        val udpProbe: ServerUdpProbeResult? = null,
    ) : GameJoinProbeResult

    data class Rejected(
        val httpStatus: Int,
        val internalStatus: Int?,
        val reason: String,
    ) : GameJoinProbeResult

    data class AuthRequired(val reason: String) : GameJoinProbeResult
    data class NetworkError(val reason: String) : GameJoinProbeResult
}

// --- BrickColor Palette (authentic Roblox skin/body tone IDs) ---

data class BrickColorEntry(val id: Int, val name: String, val hex: Long)

object RobloxBrickColorPalette {
    val bodyToneColors: List<BrickColorEntry> = listOf(
        BrickColorEntry(1001, "Institutional white", 0xFFF8F8F8),
        BrickColorEntry(1, "White", 0xFFF2F3F3),
        BrickColorEntry(208, "Light stone grey", 0xFFE5E4DF),
        BrickColorEntry(194, "Medium stone grey", 0xFFA3A2A5),
        BrickColorEntry(199, "Dark stone grey", 0xFF635F62),
        BrickColorEntry(26, "Black", 0xFF1B2A35),
        BrickColorEntry(125, "Light orange", 0xFFEAB892),
        BrickColorEntry(18, "Nougat", 0xFFCC8E69),
        BrickColorEntry(1009, "Light yellow", 0xFFFDEA8D),
        BrickColorEntry(24, "Bright yellow", 0xFFF5CD30),
        BrickColorEntry(106, "Bright orange", 0xFFDA8541),
        BrickColorEntry(133, "Neon orange", 0xFFD5733D),
        BrickColorEntry(21, "Bright red", 0xFFC4281C),
        BrickColorEntry(101, "Medium red", 0xFFDA867A),
        BrickColorEntry(221, "Bright violet", 0xFF6B327C),
        BrickColorEntry(23, "Bright blue", 0xFF0D69AC),
        BrickColorEntry(102, "Medium blue", 0xFF6E99CA),
        BrickColorEntry(45, "Light blue", 0xFFB4D2E4),
        BrickColorEntry(37, "Bright green", 0xFF4B974B),
        BrickColorEntry(119, "Br. yellowish green", 0xFFA4BD47),
        BrickColorEntry(28, "Dark green", 0xFF287F47),
        BrickColorEntry(192, "Reddish brown", 0xFF694028),
        BrickColorEntry(217, "Brown", 0xFF7C5C46),
        BrickColorEntry(364, "Dark taupe", 0xFF5A4C42),
    )

    private val lookupMap = bodyToneColors.associateBy { it.id }

    fun colorHexForId(id: Int, fallbackHex: Long = 0xFFA3A2A5): Long {
        return lookupMap[id]?.hex ?: when (id) {
            5 -> 0xFFD7C59A
            1003 -> 0xFF111111
            1004 -> 0xFFFF0000
            1010 -> 0xFF0000FF
            1017 -> 0xFFFFAF00
            1020 -> 0xFF00FF00
            1024 -> 0xFFAFDDFF
            1026 -> 0xFFB1A7FF
            1030 -> 0xFFFFCC99
            1031 -> 0xFF6225D1
            else -> fallbackHex
        }
    }

    fun lookupColor(nameOrId: String): Int {
        val id = nameOrId.toIntOrNull()
        if (id != null) {
            return colorHexForId(id).toInt()
        }
        val entry = bodyToneColors.firstOrNull { it.name.equals(nameOrId.trim(), ignoreCase = true) }
        if (entry != null) {
            return entry.hex.toInt()
        }
        return 0xFFA3A2A5.toInt()
    }
}

object RuBloxFormatters {
    private val ptBrLocale = Locale.forLanguageTag("pt-BR")

    fun formatCompactCount(count: Long): String {
        return when {
            count >= 1_000_000_000L -> String.format(ptBrLocale, "%.1f bi", count / 1_000_000_000.0)
            count >= 1_000_000L -> String.format(ptBrLocale, "%.1f mi", count / 1_000_000.0)
            count >= 1_000L -> String.format(ptBrLocale, "%.1f mil", count / 1_000.0)
            else -> NumberFormat.getIntegerInstance(ptBrLocale).format(count)
        }
    }

    fun formatDate(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return "—"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        )
        for (pattern in patterns) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = parser.parse(isoDate)
                if (date != null) {
                    return SimpleDateFormat("dd/MM/yyyy", ptBrLocale).format(date)
                }
            } catch (_: Exception) {
                // try next
            }
        }
        return isoDate.take(10)
    }
}
