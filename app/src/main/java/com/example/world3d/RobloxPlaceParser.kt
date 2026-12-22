package com.example.world3d

import com.example.data.model.RobloxBrickColorPalette
import com.example.data.model.RobloxGame
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

data class WorldPart(
    val id: String,
    val name: String,
    val px: Float,
    val py: Float,
    val pz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val argb: Int,
    val alpha: Float = 1.0f,
    val isSpawn: Boolean = false,
    val isStudded: Boolean = true,
    val canCollide: Boolean = true,
    val isWedge: Boolean = false,
)

data class WorldSceneData(
    val title: String,
    val placeId: Long,
    val spawnX: Float,
    val spawnY: Float,
    val spawnZ: Float,
    val skyTopArgb: Int,
    val skyBottomArgb: Int,
    val parts: List<WorldPart>,
    val loadedFromPlaceXml: Boolean,
    val summaryLabel: String,
)

/**
 * Parses public/uncopylocked Roblox `.rbxlx` XML places into lightweight 3D [WorldPart] geometry
 * for RuBlox's own renderer, or builds a real-world-style environment with terrain, roads,
 * vegetation and buildings when the place XML is private.
 * themed to the selected experience metadata when place binary/XML is private.
 */
object RobloxPlaceParser {

    private const val MAX_PARSED_PARTS = 180

    fun parsePlaceBytes(
        title: String,
        placeId: Long,
        bytes: ByteArray,
    ): WorldSceneData? {
        if (com.example.avatar3d.RobloxRbxmBinaryParser.isBinaryRbxm(bytes)) {
            return parseRbxlBinary(title, placeId, bytes)
        }
        if (com.example.avatar3d.RobloxAssetXmlParser.isRobloxXml(bytes)) {
            return parseRbxlx(title, placeId, String(bytes, Charsets.UTF_8))
        }
        return null
    }

    fun parseRbxlBinary(
        title: String,
        placeId: Long,
        bytes: ByteArray,
    ): WorldSceneData? {
        val doc = com.example.avatar3d.RobloxRbxmBinaryParser.parse(bytes) ?: return null
        val supportedClasses = setOf("Part", "SpawnLocation", "WedgePart", "TrussPart", "Seat", "VehicleSeat")
        val rawParts = mutableListOf<WorldPart>()
        val scripts = mutableListOf<String>()

        for (inst in doc.allInstances) {
            if (rawParts.size >= MAX_PARSED_PARTS) break
            val cls = inst.className
            if (cls in supportedClasses) {
                val cf = inst.cframeProp("CFrame") ?: inst.cframeProp("CoordinateFrame")
                val sz = inst.vec3Prop("size") ?: inst.vec3Prop("Size") ?: com.example.data.model.Vec3Data(4f, 1.2f, 2f)
                val tx = cf?.tx ?: 0f
                val ty = cf?.ty ?: 0f
                val tz = cf?.tz ?: 0f

                val name = inst.stringProp("Name") ?: cls
                val colorProp = (inst.props["Color"] as? Int) ?: (inst.props["Color3uint8"] as? Int)
                val brickColor = inst.intProp("BrickColor")
                val argb = colorProp ?: (brickColor?.let { RobloxBrickColorPalette.lookupColor(it.toString()) } ?: 0xFF999999.toInt())
                val transparency = inst.floatProp("Transparency") ?: 0f
                val canCollide = inst.boolProp("CanCollide") ?: true
                val isSpawn = cls.equals("SpawnLocation", ignoreCase = true) || name.contains("Spawn", ignoreCase = true)

                rawParts.add(
                    WorldPart(
                        id = "rbxl_${rawParts.size}_${name.take(12)}",
                        name = name,
                        px = tx,
                        py = ty,
                        pz = tz,
                        sx = sz.x.coerceIn(0.2f, 300f),
                        sy = sz.y.coerceIn(0.2f, 300f),
                        sz = sz.z.coerceIn(0.2f, 300f),
                        argb = argb,
                        alpha = 1.0f - transparency.coerceIn(0f, 1f),
                        isSpawn = isSpawn,
                        isStudded = true,
                        canCollide = canCollide,
                        isWedge = cls.equals("WedgePart", ignoreCase = true),
                    )
                )
            } else if (cls in setOf("Script", "LocalScript")) {
                inst.stringProp("Source")?.takeIf { it.isNotBlank() }?.let { scripts.add(it) }
            }
        }

        if (rawParts.isEmpty()) return null

        // Execute place scripts using our pure-Kotlin Luau interpreter
        val interpreter = RuBloxLuauInterpreter(rawParts)
        for (scriptSource in scripts.take(12)) {
            interpreter.execute(scriptSource)
        }
        val interpretedParts = interpreter.getUpdatedParts()

        val spawnPart = interpretedParts.firstOrNull { it.isSpawn }
            ?: interpretedParts.firstOrNull { it.name.contains("Spawn", ignoreCase = true) }
        val originX = spawnPart?.px ?: 0f
        val originZ = spawnPart?.pz ?: 0f
        val originY = spawnPart?.let { it.py + it.sy * 0.5f } ?: 0f

        val needsRecenter = abs(originX) > 250f || abs(originZ) > 250f || abs(originY) > 250f
        val shiftedParts = if (needsRecenter) {
            interpretedParts.map {
                it.copy(px = it.px - originX, py = it.py - originY, pz = it.pz - originZ)
            }
        } else interpretedParts

        val spawnSurfaceY = if (needsRecenter) 0.5f else (spawnPart?.let { it.py + it.sy * 0.5f } ?: 2.0f)
        val spawnX = if (needsRecenter) 0f else (spawnPart?.px ?: 0f)
        val spawnZ = if (needsRecenter) 0f else (spawnPart?.pz ?: 0f)

        val hasLargeFloor = shiftedParts.any { it.sx >= 32f && it.sz >= 32f && it.py <= spawnSurfaceY }
        val finalParts = if (hasLargeFloor) {
            shiftedParts
        } else {
            shiftedParts + WorldPart(
                id = "rbxl_baseplate",
                name = "Baseplate",
                px = spawnX,
                py = -1.0f,
                pz = spawnZ,
                sx = 180f,
                sy = 2.0f,
                sz = 180f,
                argb = 0xFF636872.toInt(),
                isStudded = true,
            )
        }

        return WorldSceneData(
            title = title,
            placeId = placeId,
            spawnX = spawnX,
            spawnY = spawnSurfaceY + 0.25f,
            spawnZ = spawnZ,
            skyTopArgb = 0xFF4F8EDB.toInt(),
            skyBottomArgb = 0xFFAAD2FA.toInt(),
            parts = finalParts,
            loadedFromPlaceXml = true,
            summaryLabel = "Mapa .rbxl carregado (${finalParts.size} partes)",
        )
    }

    fun parseRbxlx(
        title: String,
        placeId: Long,
        xml: String,
    ): WorldSceneData? {
        if (!xml.contains("<Item", ignoreCase = true)) return null
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                isExpandEntityReferences = false
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val rawParts = mutableListOf<WorldPart>()
            val supportedClasses = setOf("Part", "SpawnLocation", "WedgePart", "TrussPart", "Seat", "VehicleSeat")

            fun walk(el: Element, depth: Int) {
                if (rawParts.size >= MAX_PARSED_PARTS || depth > 24) return
                if (el.tagName == "Item") {
                    val cls = el.getAttribute("class")
                    if (cls in supportedClasses) {
                        extractWorldPart(el, cls, rawParts.size)?.let { rawParts.add(it) }
                    }
                }
                val children = el.childNodes
                for (i in 0 until children.length) {
                    val n = children.item(i)
                    if (n.nodeType == Node.ELEMENT_NODE) {
                        walk(n as Element, depth + 1)
                    }
                }
            }
            walk(doc.documentElement, 0)

            if (rawParts.isEmpty()) return null

            val spawnPart = rawParts.firstOrNull { it.isSpawn }
                ?: rawParts.firstOrNull { it.name.contains("Spawn", ignoreCase = true) }
            val originX = spawnPart?.px ?: 0f
            val originZ = spawnPart?.pz ?: 0f
            val originY = spawnPart?.let { it.py + it.sy * 0.5f } ?: 0f

            // Re-center scene near spawn if the original place was far from (0,0,0)
            val needsRecenter = abs(originX) > 250f || abs(originZ) > 250f || abs(originY) > 250f
            val shiftedParts = if (needsRecenter) {
                rawParts.map {
                    it.copy(px = it.px - originX, py = it.py - originY, pz = it.pz - originZ)
                }
            } else rawParts

            val spawnSurfaceY = if (needsRecenter) 0.5f else (spawnPart?.let { it.py + it.sy * 0.5f } ?: 2.0f)
            val spawnX = if (needsRecenter) 0f else (spawnPart?.px ?: 0f)
            val spawnZ = if (needsRecenter) 0f else (spawnPart?.pz ?: 0f)

            val hasLargeFloor = shiftedParts.any { it.sx >= 32f && it.sz >= 32f && it.py <= spawnSurfaceY }
            val finalParts = if (hasLargeFloor) {
                shiftedParts
            } else {
                shiftedParts + WorldPart(
                    id = "fallback_baseplate",
                    name = "Baseplate",
                    px = spawnX,
                    py = -1.0f,
                    pz = spawnZ,
                    sx = 160f,
                    sy = 2.0f,
                    sz = 160f,
                    argb = 0xFF636872.toInt(),
                    isStudded = true,
                )
            }

            WorldSceneData(
                title = title,
                placeId = placeId,
                spawnX = spawnX,
                spawnY = spawnSurfaceY + 0.25f,
                spawnZ = spawnZ,
                skyTopArgb = 0xFF4F8EDB.toInt(),
                skyBottomArgb = 0xFFAAD2FA.toInt(),
                parts = finalParts,
                loadedFromPlaceXml = true,
                summaryLabel = "Mapa .rbxlx carregado (${finalParts.size} partes)",
            )
        } catch (_: Exception) {
            null
        }
    }

    fun generateThemedScene(game: RobloxGame): WorldSceneData {
        val hash = ((game.universeId xor game.rootPlaceId).toInt() and Int.MAX_VALUE)
        val genreLower = "${game.genre} ${game.name}".lowercase()

        val (skyTop, skyBot, groundArgb, accentA, accentB) = when {
            genreLower.contains("horror") || genreLower.contains("scary") || genreLower.contains("doors") ->
                Palette5(0xFF171C28.toInt(), 0xFF2D3648.toInt(), 0xFF333944.toInt(), 0xFF8E24AA.toInt(), 0xFFE53935.toInt())
            genreLower.contains("Simulator".lowercase()) || genreLower.contains("tycoon") || genreLower.contains("pet") ->
                Palette5(0xFF39A0ED.toInt(), 0xFFC5EBFF.toInt(), 0xFF4CA65A.toInt(), 0xFFFFA726.toInt(), 0xFF29B6F6.toInt())
            else -> {
                val hues = listOf(0xFF4CA65A.toInt(), 0xFF5F6874.toInt(), 0xFF557A95.toInt(), 0xFF6B8E4E.toInt())
                val ground = hues[hash % hues.size]
                Palette5(0xFF448EE4.toInt(), 0xFFB6DCFC.toInt(), ground, 0xFFFF6B1A.toInt(), 0xFF2E86DE.toInt())
            }
        }

        val parts = mutableListOf<WorldPart>()

        // Classic 180x2x180 Roblox Studio studded Baseplate (top at y = 0)
        parts.add(
            WorldPart(
                id = "baseplate",
                name = "Baseplate",
                px = 0f, py = -1.0f, pz = 0f,
                sx = 180f, sy = 2.0f, sz = 180f,
                argb = groundArgb,
                isStudded = true,
                canCollide = true,
            )
        )

        // Border trim walls (subtle studio arena frame)
        val wallColor = 0xFF3C424D.toInt()
        parts.add(WorldPart("wall_n", "WallNorth", 0f, 1.0f, -89f, 180f, 2.0f, 2f, wallColor))
        parts.add(WorldPart("wall_s", "WallSouth", 0f, 1.0f, 89f, 180f, 2.0f, 2f, wallColor))
        parts.add(WorldPart("wall_w", "WallWest", -89f, 1.0f, 0f, 2f, 2.0f, 180f, wallColor))
        parts.add(WorldPart("wall_e", "WallEast", 89f, 1.0f, 0f, 2f, 2.0f, 180f, wallColor))

        // Classic SpawnLocation pad at (0, 0.25, 0) -> top at y = 0.5
        parts.add(
            WorldPart(
                id = "spawn_pad",
                name = "SpawnLocation",
                px = 0f, py = 0.25f, pz = 0f,
                sx = 8.0f, sy = 0.5f, sz = 8.0f,
                argb = 0xFFDADEE6.toInt(),
                isSpawn = true,
                isStudded = true,
            )
        )
        parts.add(
            WorldPart(
                id = "spawn_emblem",
                name = "SpawnEmblem",
                px = 0f, py = 0.52f, pz = 0f,
                sx = 4.6f, sy = 0.08f, sz = 4.6f,
                argb = accentA,
                isStudded = false,
                canCollide = false,
            )
        )

        // Real-world style town environment: avenue, plaza, lake, buildings and park.
        parts.add(WorldPart("avenue", "MainAvenue", 0f, 0.03f, -18f, 14f, 0.12f, 96f, 0xFF5B616B.toInt(), isStudded = false))
        parts.add(WorldPart("road_cross", "TownCrossroad", 0f, 0.05f, -18f, 96f, 0.14f, 12f, 0xFF555B64.toInt(), isStudded = false))
        parts.add(WorldPart("sidewalk_w", "WestSidewalk", -9f, 0.12f, -18f, 4f, 0.24f, 96f, 0xFFC5C8CD.toInt(), isStudded = false))
        parts.add(WorldPart("sidewalk_e", "EastSidewalk", 9f, 0.12f, -18f, 4f, 0.24f, 96f, 0xFFC5C8CD.toInt(), isStudded = false))
        parts.add(WorldPart("plaza", "TownPlaza", 0f, 0.12f, -24f, 30f, 0.24f, 30f, 0xFFD8DBD8.toInt(), isStudded = false))
        parts.add(WorldPart("fountain_base", "Fountain", 0f, 0.55f, -24f, 9f, 1.0f, 9f, 0xFFBFC7CA.toInt(), isStudded = false))
        parts.add(WorldPart("fountain_water", "FountainWater", 0f, 1.08f, -24f, 7.2f, 0.12f, 7.2f, 0xFF55A9D5.toInt(), alpha = 0.82f, isStudded = false))
        parts.add(WorldPart("fountain_column", "FountainColumn", 0f, 2.2f, -24f, 2f, 3f, 2f, 0xFFE3E5E2.toInt(), isStudded = false))
        parts.add(WorldPart("lake", "TownLake", -48f, -0.02f, 28f, 38f, 0.18f, 24f, 0xFF4DA5C8.toInt(), alpha = 0.88f, isStudded = false))
        parts.add(WorldPart("pier", "WaterfrontPier", -48f, 0.42f, 12f, 8f, 0.8f, 30f, 0xFF8A6545.toInt(), isStudded = true))

        val buildingColors = intArrayOf(accentA, accentB, 0xFFE9ECEF.toInt(), 0xFFD7C4A1.toInt())
        val buildings = listOf(
            Triple(-30f, -18f, 14f), Triple(-30f, -42f, 11f),
            Triple(30f, -18f, 15f), Triple(30f, -44f, 12f),
        )
        buildings.forEachIndexed { idx, (bx, bz, width) ->
            val buildingHeight = 5f + (idx % 2) * 1.5f
            parts.add(WorldPart("building_$idx", "TownBuilding_$idx", bx, buildingHeight * 0.5f, bz, width, buildingHeight, width * 0.72f, buildingColors[idx % buildingColors.size], isStudded = false))
            parts.add(WorldPart("roof_$idx", "Roof_$idx", bx, buildingHeight + 0.35f, bz, width + 1.2f, 0.7f, width * 0.72f + 1.2f, 0xFF40464F.toInt(), isStudded = false))
        }

        // Classic blocky Roblox trees around perimeter (-X and +X)
        val treeCoords = listOf(-18f to -14f, -24f to 8f, -15f to 20f, 18f to -16f, 24f to 20f)
        treeCoords.forEachIndexed { idx, (tx, tz) ->
            parts.add(
                WorldPart(
                    id = "trunk_$idx",
                    name = "TreeTrunk_$idx",
                    px = tx, py = 3.0f, pz = tz,
                    sx = 1.6f, sy = 6.0f, sz = 1.6f,
                    argb = 0xFF6B4423.toInt(),
                    isStudded = false,
                )
            )
            parts.add(
                WorldPart(
                    id = "leaves_b_$idx",
                    name = "TreeCanopyA_$idx",
                    px = tx, py = 7.4f, pz = tz,
                    sx = 5.6f, sy = 3.2f, sz = 5.6f,
                    argb = 0xFF3F8E47.toInt(),
                    isStudded = true,
                )
            )
            parts.add(
                WorldPart(
                    id = "leaves_t_$idx",
                    name = "TreeCanopyB_$idx",
                    px = tx, py = 10.0f, pz = tz,
                    sx = 3.8f, sy = 2.4f, sz = 3.8f,
                    argb = 0xFF52A85B.toInt(),
                    isStudded = true,
                )
            )
        }

        return WorldSceneData(
            title = game.name,
            placeId = game.rootPlaceId,
            spawnX = 0f,
            spawnY = 0.65f,
            spawnZ = 0f,
            skyTopArgb = skyTop,
            skyBottomArgb = skyBot,
            parts = parts,
            loadedFromPlaceXml = false,
            summaryLabel = "Motor RuBlox Local • Ambiente urbano com terreno, água e vegetação (${parts.size} elementos)",
        )
    }

    private data class Palette5(
        val skyTop: Int,
        val skyBottom: Int,
        val ground: Int,
        val accentA: Int,
        val accentB: Int,
    )

    private fun extractWorldPart(el: Element, cls: String, idx: Int): WorldPart? {
        val props = firstChildElement(el, "Properties") ?: return null
        val name = findPropText(props, "Name")?.takeIf { it.isNotBlank() } ?: "$cls#$idx"
        val (px, py, pz) = parseCFramePos(props) ?: return null
        val (sx, sy, sz) = parseVector3(props, "size")
            ?: parseVector3(props, "Size")
            ?: Triple(4f, 1.2f, 4f)

        val transparency = findPropText(props, "Transparency")?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
        if (transparency >= 0.98f) return null
        val canCollide = findPropText(props, "CanCollide")?.equals("false", ignoreCase = true) != true

        val color3 = findPropText(props, "Color3uint8")?.toLongOrNull()
        val brickId = findPropText(props, "BrickColor")?.toIntOrNull()
        val argb = when {
            color3 != null -> (0xFF000000L or (color3 and 0xFFFFFFL)).toInt()
            brickId != null -> (0xFF000000L or RobloxBrickColorPalette.colorHexForId(brickId)).toInt()
            cls == "SpawnLocation" -> 0xFFE6E9F0.toInt()
            else -> 0xFFA3A2A5.toInt()
        }

        return WorldPart(
            id = "xml_${idx}_${name.take(12)}",
            name = name,
            px = px,
            py = py,
            pz = pz,
            sx = sx.coerceIn(0.25f, 300f),
            sy = sy.coerceIn(0.25f, 300f),
            sz = sz.coerceIn(0.25f, 300f),
            argb = argb,
            alpha = 1f - transparency,
            isSpawn = cls.equals("SpawnLocation", ignoreCase = true),
            isStudded = true,
            canCollide = canCollide,
            isWedge = cls.equals("WedgePart", ignoreCase = true),
        )
    }

    private fun firstChildElement(parent: Element, tagName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) return n
        }
        return null
    }

    private fun findPropText(props: Element, propName: String): String? {
        val children = props.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.getAttribute("name").equals(propName, ignoreCase = true)) {
                    return el.textContent?.trim()
                }
            }
        }
        return null
    }

    private fun parseCFramePos(props: Element): Triple<Float, Float, Float>? {
        val children = props.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == "CoordinateFrame" && el.getAttribute("name").equals("CFrame", ignoreCase = true)) {
                    val x = childScalar(el, "X") ?: 0f
                    val y = childScalar(el, "Y") ?: 0f
                    val z = childScalar(el, "Z") ?: 0f
                    return Triple(x, y, z)
                }
            }
        }
        return null
    }

    private fun parseVector3(props: Element, propName: String): Triple<Float, Float, Float>? {
        val children = props.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.tagName == "Vector3" && el.getAttribute("name").equals(propName, ignoreCase = true)) {
                    val x = childScalar(el, "X") ?: return null
                    val y = childScalar(el, "Y") ?: return null
                    val z = childScalar(el, "Z") ?: return null
                    return Triple(x, y, z)
                }
            }
        }
        return null
    }

    private fun childScalar(parent: Element, tag: String): Float? {
        val list = parent.getElementsByTagName(tag)
        if (list.length == 0) return null
        return list.item(0).textContent?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }
    }
}
