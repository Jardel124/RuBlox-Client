package com.example.avatar3d

import com.example.data.model.Mat3Data
import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.Vec3Data

/**
 * Pure-Kotlin, XXE-safe parser for Roblox XML (`<roblox>`) and binary RBXM (`<roblox!`) asset payloads
 * returned via `assetdelivery.roblox.com`.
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
        return (header.startsWith("<roblox", ignoreCase = true) && !header.startsWith("<roblox!", ignoreCase = true)) ||
            header.startsWith("<?xml", ignoreCase = true)
    }

    fun isRobloxBinary(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        val header = String(bytes, 0, minOf(bytes.size, 16), Charsets.US_ASCII)
        return header.startsWith("<roblox!")
    }

    fun extractClothingOrFaceImageId(xml: String): Long? {
        val propertyNames = listOf("ShirtTemplate", "PantsTemplate", "Graphic", "Texture", "TextureID", "TextureId", "ColorMap")
        for (prop in propertyNames) {
            val contentValue = extractContentProperty(xml, prop) ?: extractStringProperty(xml, prop)
            val id = extractAssetIdFromReference(contentValue)
            if (id != null && id > 0L) return id
        }
        return null
    }

    fun parseAccessorySpec(assetId: Long, xml: String): ParsedAccessorySpec {
        val attachmentName = Regex("""<Item\s+class="Attachment"[^>]*>.*?<string\s+name="Name">([^<]+)</string>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

        val cfPoint = extractCoordinateFrame(xml, "AttachmentPoint")
        val attachmentPos = cfPoint?.first
            ?: extractCoordinateFrame(xml, "CFrame")?.first
            ?: extractVector3Property(xml, "AttachmentPos")
            ?: Vec3Data(0f, 0f, 0f)

        val meshScale = extractVector3Property(xml, "Scale") ?: Vec3Data(1f, 1f, 1f)
        val partSize = extractVector3Property(xml, "Size")

        val meshId = listOf("MeshId", "MeshID").firstNotNullOfOrNull { prop ->
            extractAssetIdFromReference(extractContentProperty(xml, prop) ?: extractStringProperty(xml, prop))
        }
        val textureId = listOf("TextureId", "TextureID", "ColorMap", "Texture").firstNotNullOfOrNull { prop ->
            extractAssetIdFromReference(extractContentProperty(xml, prop) ?: extractStringProperty(xml, prop))
        }

        return ParsedAccessorySpec(
            assetId = assetId,
            attachmentName = attachmentName,
            attachmentPos = attachmentPos,
            meshScale = meshScale,
            meshId = meshId,
            textureId = textureId,
            partSize = partSize,
            attachmentRot = cfPoint?.second,
        )
    }

    /**
     * Parses binary `<roblox!` RBXM bytes using [RobloxRbxmBinaryParser] (supporting compressed LZ4 chunks,
     * `AttachmentPoint` CFrames, `MeshPart`/`SpecialMesh` IDs & sizes), falling back to raw ASCII token scan
     * if a chunk uses an unsupported codec.
     */
    fun parseBinaryRbxmFallback(assetId: Long, bytes: ByteArray): ParsedAccessorySpec? {
        if (!isRobloxBinary(bytes)) return null
        RobloxRbxmBinaryParser.parseAccessorySpec(assetId, bytes)?.let { parsed ->
            if (parsed.attachmentName != null || parsed.meshId != null || parsed.textureId != null || parsed.partSize != null) {
                return parsed
            }
        }
        val text = String(bytes, Charsets.ISO_8859_1)
        val knownAttachments = listOf(
            "HatAttachment", "HairAttachment", "FaceFrontAttachment", "FaceCenterAttachment",
            "NeckAttachment", "BodyFrontAttachment", "BodyBackAttachment", "WaistCenterAttachment",
            "WaistBackAttachment", "WaistFrontAttachment", "LeftShoulderAttachment", "RightShoulderAttachment",
            "LeftCollarAttachment", "RightCollarAttachment",
        )
        val attachmentName = knownAttachments.firstOrNull { text.contains(it) }
        val refs = CONTENT_URL_ID_REGEX.findAll(text)
            .mapNotNull { it.groupValues[1].toLongOrNull() }
            .filter { it > 0L && it != assetId }
            .distinct()
            .take(4)
            .toList()
        if (attachmentName == null && refs.isEmpty()) return null
        return ParsedAccessorySpec(
            assetId = assetId,
            attachmentName = attachmentName,
            meshId = refs.getOrNull(0),
            textureId = refs.getOrNull(1),
        )
    }

    private fun extractContentProperty(xml: String, propName: String): String? {
        val pattern = Regex(
            """<Content\s+name="$propName"[^>]*>\s*(?:<url>([^<]+)</url>|([^<]+))""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val match = pattern.find(xml) ?: return null
        return match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
    }

    private fun extractStringProperty(xml: String, propName: String): String? {
        val pattern = Regex("""<string\s+name="$propName"[^>]*>([^<]+)</string>""", RegexOption.IGNORE_CASE)
        return pattern.find(xml)?.groupValues?.get(1)?.trim()
    }

    private fun extractVector3Property(xml: String, propName: String): Vec3Data? {
        val pattern = Regex(
            """<Vector3\s+name="$propName"[^>]*>.*?<X>([^<]+)</X>.*?<Y>([^<]+)</Y>.*?<Z>([^<]+)</Z>.*?</Vector3>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val m = pattern.find(xml) ?: return null
        val x = m.groupValues[1].trim().toFloatOrNull() ?: return null
        val y = m.groupValues[2].trim().toFloatOrNull() ?: return null
        val z = m.groupValues[3].trim().toFloatOrNull() ?: return null
        return Vec3Data(x, y, z)
    }

    private fun extractCoordinateFrame(xml: String, propName: String): Pair<Vec3Data, Mat3Data?>? {
        val pattern = Regex(
            """<CoordinateFrame\s+name="$propName"[^>]*>(.*?)</CoordinateFrame>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        val body = pattern.find(xml)?.groupValues?.get(1) ?: return null
        fun tag(name: String, def: Float = 0f): Float {
            val m = Regex("""<$name>([^<]+)</$name>""", RegexOption.IGNORE_CASE).find(body)
            return m?.groupValues?.get(1)?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() } ?: def
        }
        val pos = Vec3Data(tag("X"), tag("Y"), tag("Z"))
        val rot = Mat3Data(
            r00 = tag("R00", 1f), r01 = tag("R01", 0f), r02 = tag("R02", 0f),
            r10 = tag("R10", 0f), r11 = tag("R11", 1f), r12 = tag("R12", 0f),
            r20 = tag("R20", 0f), r21 = tag("R21", 0f), r22 = tag("R22", 1f),
        )
        return pos to rot
    }
}
