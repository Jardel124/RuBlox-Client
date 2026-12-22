package com.example.avatar3d

import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.Vec3Data

/**
 * Pure-Kotlin, XXE-safe parser for Roblox XML (`<roblox>`) asset payloads returned via
 * `assetdelivery.roblox.com/v2/assetId/{id}`.
 *
 * Resolves:
 * - Classic `Shirt` -> `ShirtTemplate` underlying 585x559 PNG asset ID
 * - Classic `Pants` -> `PantsTemplate` underlying 585x559 PNG asset ID
 * - Classic `ShirtGraphic` (T-Shirt) -> `Graphic` underlying PNG asset ID
 * - Classic `Decal` (Face) -> `Texture` transparent PNG asset ID
 * - `Accessory` / `Hat` -> `AttachmentPoint` (`AttachmentPos`), `MeshId`, `TextureId`, `Scale`
 */
object RobloxAssetXmlParser {

    private val CONTENT_URL_ID_REGEX = Regex("""(?:id=|rbxassetid://)(\d{4,15})""", RegexOption.IGNORE_CASE)

    fun extractAssetIdFromReference(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        val match = CONTENT_URL_ID_REGEX.find(trimmed) ?: return null
        return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
    }

    fun isRobloxXml(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        val header = String(bytes, 0, minOf(bytes.size, 96), Charsets.UTF_8).trimStart()
        return header.startsWith("<roblox", ignoreCase = true) || header.startsWith("<?xml", ignoreCase = true)
    }

    fun extractClothingOrFaceImageId(xml: String): Long? {
        val propertyNames = listOf("ShirtTemplate", "PantsTemplate", "Graphic", "Texture", "TextureId", "ColorMap")
        for (prop in propertyNames) {
            val contentValue = extractContentProperty(xml, prop) ?: extractStringProperty(xml, prop)
            val id = extractAssetIdFromReference(contentValue)
            if (id != null) return id
        }
        return null
    }

    fun parseAccessorySpec(assetId: Long, xml: String): ParsedAccessorySpec {
        val attachmentName = Regex("""<Item\s+class="Attachment"[^>]*>.*?<string\s+name="Name">([^<]+)</string>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

        val attachmentPos = extractCoordinateFramePos(xml, "AttachmentPoint")
            ?: extractVector3Property(xml, "AttachmentPos")
            ?: Vec3Data(0f, 0f, 0f)

        val meshScale = extractVector3Property(xml, "Scale") ?: Vec3Data(1f, 1f, 1f)
        val meshId = extractAssetIdFromReference(
            extractContentProperty(xml, "MeshId") ?: extractStringProperty(xml, "MeshId")
        )
        val textureId = extractAssetIdFromReference(
            extractContentProperty(xml, "TextureId") ?: extractStringProperty(xml, "TextureId")
        )

        return ParsedAccessorySpec(
            assetId = assetId,
            attachmentName = attachmentName,
            attachmentPos = attachmentPos,
            meshScale = meshScale,
            meshId = meshId,
            textureId = textureId,
        )
    }

    private fun extractContentProperty(xml: String, propName: String): String? {
        val pattern = Regex(
            """<Content\s+name="$propName"[^>]*>\s*(?:<url>([^<]+)</url>|([^<]+))""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val match = pattern.find(xml) ?: return null
        return match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
    }

    private fun extractStringProperty(xml: String, propName: String): String? {
        val pattern = Regex("""<string\s+name="$propName"[^>]*>([^<]+)</string>""")
        return pattern.find(xml)?.groupValues?.get(1)?.trim()
    }

    private fun extractVector3Property(xml: String, propName: String): Vec3Data? {
        val pattern = Regex(
            """<Vector3\s+name="$propName"[^>]*>.*?<X>([^<]+)</X>.*?<Y>([^<]+)</Y>.*?<Z>([^<]+)</Z>.*?</Vector3>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val m = pattern.find(xml) ?: return null
        val x = m.groupValues[1].trim().toFloatOrNull() ?: return null
        val y = m.groupValues[2].trim().toFloatOrNull() ?: return null
        val z = m.groupValues[3].trim().toFloatOrNull() ?: return null
        return Vec3Data(x, y, z)
    }

    private fun extractCoordinateFramePos(xml: String, propName: String): Vec3Data? {
        val pattern = Regex(
            """<CoordinateFrame\s+name="$propName"[^>]*>.*?<X>([^<]+)</X>.*?<Y>([^<]+)</Y>.*?<Z>([^<]+)</Z>.*?</CoordinateFrame>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val m = pattern.find(xml) ?: return null
        val x = m.groupValues[1].trim().toFloatOrNull() ?: return null
        val y = m.groupValues[2].trim().toFloatOrNull() ?: return null
        val z = m.groupValues[3].trim().toFloatOrNull() ?: return null
        return Vec3Data(x, y, z)
    }
}
