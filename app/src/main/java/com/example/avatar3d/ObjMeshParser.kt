package com.example.avatar3d

import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class MaterialDef(
    val name: String,
    val diffuseR: Float = 0.85f,
    val diffuseG: Float = 0.85f,
    val diffuseB: Float = 0.85f,
    val alpha: Float = 1.0f,
    val textureHash: String? = null,
    val alphaMaskHash: String? = null,
    val isProceduralFace: Boolean = false,
)

data class MeshGroup(
    val materialName: String,
    val material: MaterialDef,
    val vertices: FloatArray, // interleaved: x, y, z, nx, ny, nz, u, v (stride = 8 floats)
    val vertexCount: Int,
)

data class ParsedAvatarModel(
    val groups: List<MeshGroup>,
    val textureFiles: Map<String, String> = emptyMap(),
    val recommendedDistance: Float = 7.8f,
    val initialYawDegrees: Float = 18f,
    val floorY: Float = -2.35f,
    val isRealObjMesh: Boolean = true,
    val articulatedRig: ArticulatedAvatarRig? = null,
)

/**
 * Parses real Roblox Wavefront OBJ + MTL files fetched from rbxcdn.com.
 * Fixes from v0.0.1.2:
 * - Preserves MTL opacity (`d` / `Tr`) and `map_d` alpha masks.
 * - Matches texture hashes case-insensitively with or without extension.
 * - Computes initial front-facing yaw from the manifest camera position relative to AABB center.
 * - Sanitizes NaN/Inf positions and zero-length normals.
 * - Places model feet cleanly at `floorY` for studio contact shadow grounding.
 */
object ObjMeshParser {

    fun parseMtl(mtlContent: String): Map<String, MaterialDef> {
        val result = mutableMapOf<String, MaterialDef>()
        var currentName: String? = null
        var r = 1.0f
        var g = 1.0f
        var b = 1.0f
        var alpha = 1.0f
        var hasKd = false
        var texHash: String? = null
        var alphaMaskHash: String? = null

        fun flush() {
            val name = currentName ?: return
            val finalR = if (hasKd || texHash == null) r else 1.0f
            val finalG = if (hasKd || texHash == null) g else 1.0f
            val finalB = if (hasKd || texHash == null) b else 1.0f
            result[name] = MaterialDef(
                name = name,
                diffuseR = finalR.coerceIn(0f, 1f),
                diffuseG = finalG.coerceIn(0f, 1f),
                diffuseB = finalB.coerceIn(0f, 1f),
                alpha = alpha.coerceIn(0f, 1f),
                textureHash = texHash,
                alphaMaskHash = alphaMaskHash,
            )
        }

        mtlContent.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "newmtl" -> {
                    flush()
                    currentName = parts.getOrNull(1) ?: "default"
                    r = 0.85f; g = 0.85f; b = 0.85f; alpha = 1.0f
                    hasKd = false; texHash = null; alphaMaskHash = null
                }
                "Kd" -> {
                    if (parts.size >= 4) {
                        r = parts[1].toFloatOrNull() ?: r
                        g = parts[2].toFloatOrNull() ?: g
                        b = parts[3].toFloatOrNull() ?: b
                        hasKd = true
                    }
                }
                "d" -> {
                    if (parts.size >= 2) {
                        alpha = (parts[1].toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
                    }
                }
                "Tr" -> {
                    if (parts.size >= 2) {
                        alpha = (1f - (parts[1].toFloatOrNull() ?: 0f)).coerceIn(0f, 1f)
                    }
                }
                "map_Kd" -> {
                    if (parts.size >= 2) {
                        val rawTex = parts.last().substringAfterLast("/").substringAfterLast("\\").trim()
                        if (rawTex.isNotBlank()) {
                            texHash = rawTex.substringBefore(".")
                        }
                    }
                }
                "map_d" -> {
                    if (parts.size >= 2) {
                        val rawTex = parts.last().substringAfterLast("/").substringAfterLast("\\").trim()
                        if (rawTex.isNotBlank()) {
                            alphaMaskHash = rawTex.substringBefore(".")
                        }
                    }
                }
            }
        }
        flush()
        return result
    }

    fun parseObj(
        objContent: String,
        mtlContent: String,
        textureFiles: Map<String, String>,
        cameraPosX: Float? = null,
        cameraPosZ: Float? = null,
        aabbCenterX: Float? = null,
        aabbCenterZ: Float? = null,
    ): ParsedAvatarModel? {
        val materials = parseMtl(mtlContent)
        val normalizedTexFiles = HashMap<String, String>(textureFiles.size * 2)
        textureFiles.forEach { (k, v) ->
            normalizedTexFiles[k] = v
            normalizedTexFiles[k.lowercase()] = v
            normalizedTexFiles[k.substringBefore(".").lowercase()] = v
        }

        val positions = ArrayList<FloatArray>(4096)
        val uvs = ArrayList<FloatArray>(4096)
        val normals = ArrayList<FloatArray>(4096)

        val buckets = LinkedHashMap<String, ArrayList<Float>>()
        var currentMaterial = "default"

        fun resolveIndex(token: String, size: Int): Int {
            val idx = token.toIntOrNull() ?: return -1
            return if (idx < 0) size + idx else idx - 1
        }

        fun safeFloat(raw: String?, fallback: Float = 0f): Float {
            val v = raw?.toFloatOrNull() ?: return fallback
            return if (v.isFinite()) v else fallback
        }

        objContent.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    positions.add(
                        floatArrayOf(
                            safeFloat(parts[1]),
                            safeFloat(parts[2]),
                            safeFloat(parts[3]),
                        )
                    )
                }
                "vt" -> if (parts.size >= 3) {
                    // Flip V for OpenGL ES texture coordinates
                    uvs.add(
                        floatArrayOf(
                            safeFloat(parts[1]),
                            1f - safeFloat(parts[2]),
                        )
                    )
                }
                "vn" -> if (parts.size >= 4) {
                    val nx = safeFloat(parts[1])
                    val ny = safeFloat(parts[2], 1f)
                    val nz = safeFloat(parts[3])
                    val len = sqrt(nx * nx + ny * ny + nz * nz)
                    normals.add(
                        if (len > 1e-5f) floatArrayOf(nx / len, ny / len, nz / len)
                        else floatArrayOf(0f, 1f, 0f)
                    )
                }
                "usemtl" -> {
                    currentMaterial = parts.getOrNull(1) ?: "default"
                }
                "f" -> if (parts.size >= 4) {
                    val buf = buckets.getOrPut(currentMaterial) { ArrayList(2048) }
                    val verts = parts.drop(1).map { token ->
                        val segs = token.split("/")
                        val pIdx = resolveIndex(segs.getOrNull(0).orEmpty(), positions.size)
                        val tIdx = resolveIndex(segs.getOrNull(1).orEmpty(), uvs.size)
                        val nIdx = resolveIndex(segs.getOrNull(2).orEmpty(), normals.size)
                        Triple(pIdx, tIdx, nIdx)
                    }
                    // Fan triangulation for quads / n-gons
                    for (i in 1 until verts.size - 1) {
                        val v0 = verts[0]
                        val v1 = verts[i]
                        val v2 = verts[i + 1]
                        val p0 = positions.getOrNull(v0.first) ?: continue
                        val p1 = positions.getOrNull(v1.first) ?: continue
                        val p2 = positions.getOrNull(v2.first) ?: continue

                        val fallbackN = computeNormal(p0, p1, p2)
                        val tri = arrayOf(v0, v1, v2)
                        val pts = arrayOf(p0, p1, p2)
                        for (k in 0..2) {
                            val pt = pts[k]
                            val n = normals.getOrNull(tri[k].third) ?: fallbackN
                            val uv = uvs.getOrNull(tri[k].second)
                            buf.add(pt[0]); buf.add(pt[1]); buf.add(pt[2])
                            buf.add(n[0]); buf.add(n[1]); buf.add(n[2])
                            buf.add(uv?.get(0) ?: 0f); buf.add(uv?.get(1) ?: 0f)
                        }
                    }
                }
            }
        }

        if (buckets.isEmpty() || positions.isEmpty()) return null

        // Compute bounds and normalize cleanly so height ~4.8 units and feet rest at floorY = -2.4
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        for (p in positions) {
            minX = min(minX, p[0]); minY = min(minY, p[1]); minZ = min(minZ, p[2])
            maxX = max(maxX, p[0]); maxY = max(maxY, p[1]); maxZ = max(maxZ, p[2])
        }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val height = (maxY - minY).coerceAtLeast(0.01f)
        val width = max(maxX - minX, maxZ - minZ).coerceAtLeast(0.01f)
        val scale = 4.8f / height
        val floorY = (minY - cy) * scale

        // Orient avatar to face the camera using Roblox manifest camera position when available
        val initialYaw = if (cameraPosX != null && cameraPosZ != null) {
            val dx = cameraPosX - (aabbCenterX ?: cx)
            val dz = cameraPosZ - (aabbCenterZ ?: cz)
            if (dx * dx + dz * dz > 1e-4f) {
                val angleDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
                // Rotate model so manifest front direction faces +Z (our OpenGL camera)
                -angleDeg + 14f
            } else {
                180f
            }
        } else {
            // Roblox default avatar-3d OBJ faces -Z
            168f
        }

        val recommendedDist = (max(8.2f, width * scale * 2.15f)).coerceIn(7.6f, 13.5f)
        val textureFallbackList = textureFiles.values.toList()

        val groups = buckets.entries.mapIndexedNotNull { idx, (matName, list) ->
            if (list.isEmpty()) return@mapIndexedNotNull null
            val arr = FloatArray(list.size)
            var i = 0
            while (i < list.size) {
                arr[i] = (list[i] - cx) * scale
                arr[i + 1] = (list[i + 1] - cy) * scale
                arr[i + 2] = (list[i + 2] - cz) * scale
                arr[i + 3] = list[i + 3]
                arr[i + 4] = list[i + 4]
                arr[i + 5] = list[i + 5]
                arr[i + 6] = list[i + 6]
                arr[i + 7] = list[i + 7]
                i += 8
            }
            val rawMat = materials[matName] ?: MaterialDef(matName)
            val resolvedHash = rawMat.textureHash?.let { h ->
                when {
                    normalizedTexFiles.containsKey(h) -> h
                    normalizedTexFiles.containsKey(h.lowercase()) -> h.lowercase()
                    normalizedTexFiles.containsKey(h.substringBefore(".").lowercase()) -> h.substringBefore(".").lowercase()
                    else -> null
                }
            } ?: if (rawMat.textureHash != null && textureFallbackList.size == 1) {
                textureFiles.keys.firstOrNull()
            } else if (idx < textureFiles.size && materials.isEmpty()) {
                textureFiles.keys.elementAtOrNull(idx)
            } else {
                null
            }

            // When using a texture, keep Kd neutral white if it wasn't explicitly colored dark
            val matDef = if (resolvedHash != null && rawMat.diffuseR == 0.85f && rawMat.diffuseG == 0.85f && rawMat.diffuseB == 0.85f) {
                rawMat.copy(textureHash = resolvedHash, diffuseR = 1f, diffuseG = 1f, diffuseB = 1f)
            } else {
                rawMat.copy(textureHash = resolvedHash)
            }

            MeshGroup(
                materialName = matName,
                material = matDef,
                vertices = arr,
                vertexCount = arr.size / 8,
            )
        }

        if (groups.isEmpty()) return null
        return ParsedAvatarModel(
            groups = groups,
            textureFiles = normalizedTexFiles,
            recommendedDistance = recommendedDist,
            initialYawDegrees = initialYaw,
            floorY = floorY,
            isRealObjMesh = true,
        )
    }

    /**
     * Parses a single real Roblox accessory/hair/hat/head OBJ fetched from `assets-thumbnail-3d`
     * normalized relative to its target max dimension so it anchors accurately to a `RigAttachment`.
     */
    fun parseAccessoryObj(
        objContent: String,
        mtlContent: String,
        textureFiles: Map<String, String>,
        targetMaxDim: Float,
        alignBottomY: Boolean = false,
        verticalPivotFraction: Float? = null,
    ): List<MeshGroup> {
        val parsed = parseObj(
            objContent = objContent,
            mtlContent = mtlContent,
            textureFiles = textureFiles,
        ) ?: return emptyList()

        // Measure current normalized bounds
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        for (g in parsed.groups) {
            var i = 0
            while (i < g.vertices.size) {
                val x = g.vertices[i]
                val y = g.vertices[i + 1]
                val z = g.vertices[i + 2]
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                i += 8
            }
        }
        if (!minX.isFinite()) return emptyList()
        val maxSpan = max(max(maxX - minX, maxY - minY), maxZ - minZ).coerceAtLeast(0.001f)
        val scale = targetMaxDim / maxSpan
        val pivotFrac = verticalPivotFraction ?: if (alignBottomY) 0f else 0.5f
        val cx = (minX + maxX) * 0.5f
        val cy = minY + (maxY - minY) * pivotFrac.coerceIn(0f, 1f)
        val cz = (minZ + maxZ) * 0.5f

        return parsed.groups.map { g ->
            val verts = FloatArray(g.vertices.size)
            var i = 0
            while (i < g.vertices.size) {
                verts[i] = (g.vertices[i] - cx) * scale
                verts[i + 1] = (g.vertices[i + 1] - cy) * scale
                verts[i + 2] = (g.vertices[i + 2] - cz) * scale
                verts[i + 3] = g.vertices[i + 3]
                verts[i + 4] = g.vertices[i + 4]
                verts[i + 5] = g.vertices[i + 5]
                verts[i + 6] = g.vertices[i + 6]
                verts[i + 7] = g.vertices[i + 7]
                i += 8
            }
            // Roblox asset-3d OBJs default facing -Z; flip 180° around Y so they face +Z in our rig local space
            var j = 0
            while (j < verts.size) {
                verts[j] = -verts[j]
                verts[j + 2] = -verts[j + 2]
                verts[j + 3] = -verts[j + 3]
                verts[j + 5] = -verts[j + 5]
                j += 8
            }
            g.copy(vertices = verts)
        }
    }

    private fun computeNormal(a: FloatArray, b: FloatArray, c: FloatArray): FloatArray {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        return if (len > 1e-6f) floatArrayOf(nx / len, ny / len, nz / len) else floatArrayOf(0f, 1f, 0f)
    }
}
