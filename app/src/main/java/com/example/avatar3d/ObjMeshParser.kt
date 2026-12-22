package com.example.avatar3d

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class MaterialDef(
    val name: String,
    val diffuseR: Float = 0.85f,
    val diffuseG: Float = 0.85f,
    val diffuseB: Float = 0.85f,
    val textureHash: String? = null,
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
    val recommendedDistance: Float = 7.2f,
    val isRealObjMesh: Boolean = true,
)

/**
 * Parses real Roblox Wavefront OBJ + MTL files fetched from rbxcdn.com.
 * Handles missing mtllib headers, negative/1-based indices, quad/n-gon fan triangulation,
 * fallback face normals, and automatic origin-centering/scaling.
 */
object ObjMeshParser {

    fun parseMtl(mtlContent: String): Map<String, MaterialDef> {
        val result = mutableMapOf<String, MaterialDef>()
        var currentName: String? = null
        var r = 0.85f
        var g = 0.85f
        var b = 0.85f
        var texHash: String? = null

        fun flush() {
            val name = currentName ?: return
            result[name] = MaterialDef(name, r, g, b, texHash)
        }

        mtlContent.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "newmtl" -> {
                    flush()
                    currentName = parts.getOrNull(1) ?: "default"
                    r = 0.85f; g = 0.85f; b = 0.85f; texHash = null
                }
                "Kd" -> {
                    if (parts.size >= 4) {
                        r = parts[1].toFloatOrNull() ?: r
                        g = parts[2].toFloatOrNull() ?: g
                        b = parts[3].toFloatOrNull() ?: b
                    }
                }
                "map_Kd", "map_d" -> {
                    if (parts.size >= 2) {
                        // Extract hash filename cleanly without directory prefix
                        val rawTex = parts.last().substringAfterLast("/").substringAfterLast("\\")
                        if (rawTex.isNotBlank() && parts[0] == "map_Kd") {
                            texHash = rawTex.substringBefore(".")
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
    ): ParsedAvatarModel? {
        val materials = parseMtl(mtlContent)
        val positions = ArrayList<FloatArray>(4096)
        val uvs = ArrayList<FloatArray>(4096)
        val normals = ArrayList<FloatArray>(4096)

        val buckets = LinkedHashMap<String, ArrayList<Float>>()
        var currentMaterial = "default"

        fun resolveIndex(token: String, size: Int): Int {
            val idx = token.toIntOrNull() ?: return -1
            return if (idx < 0) size + idx else idx - 1
        }

        objContent.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    positions.add(
                        floatArrayOf(
                            parts[1].toFloatOrNull() ?: 0f,
                            parts[2].toFloatOrNull() ?: 0f,
                            parts[3].toFloatOrNull() ?: 0f,
                        )
                    )
                }
                "vt" -> if (parts.size >= 3) {
                    // Flip V for OpenGL ES texture coordinates
                    uvs.add(
                        floatArrayOf(
                            parts[1].toFloatOrNull() ?: 0f,
                            1f - (parts[2].toFloatOrNull() ?: 0f),
                        )
                    )
                }
                "vn" -> if (parts.size >= 4) {
                    normals.add(
                        floatArrayOf(
                            parts[1].toFloatOrNull() ?: 0f,
                            parts[2].toFloatOrNull() ?: 1f,
                            parts[3].toFloatOrNull() ?: 0f,
                        )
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

        // Center around origin and normalize height to ~4.6 units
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
        val scale = 4.6f / height

        val groups = buckets.mapNotNull { (matName, list) ->
            if (list.isEmpty()) return@mapNotNull null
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
            val matDef = materials[matName] ?: MaterialDef(matName)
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
            textureFiles = textureFiles,
            recommendedDistance = 8.4f,
            isRealObjMesh = true,
        )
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
