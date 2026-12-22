package com.example.avatar3d

import android.content.Context
import java.io.File
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Loader & UV-mapper for the bundled Roblox blocky character OBJ meshes:
 * - `assets/models/r6_blocky.obj` (6 classic parts: head, torso, left_arm, right_arm, left_leg, right_leg)
 * - `assets/models/r15_blocky.obj` (15 articulated parts: Dummy1..Dummy15)
 *
 * Each raw OBJ group is centered on its own bounding box and rotated 180 degrees around Y
 * (`x' = -(x - cx)`, `y' = y - cy`, `z' = -(z - cz)`) so the front faces `+Z` (matching OpenGL + animator rig)
 * while preserving 100% outward CCW triangle winding.
 */
object BundledCharacterModels {

    private const val R6_ASSET_PATH = "models/r6_blocky.obj"
    private const val R15_ASSET_PATH = "models/r15_blocky.obj"

    /** Raw bounding size + centered vertex buffer (stride 8: x, y, z, nx, ny, nz, u, v). */
    data class CanonicalPartMesh(
        val groupName: String,
        val rawSizeX: Float,
        val rawSizeY: Float,
        val rawSizeZ: Float,
        val rawCenterX: Float,
        val rawCenterY: Float,
        val rawCenterZ: Float,
        val vertices: FloatArray, // canonical bind-scale (1,1,1) centered at origin, facing +Z
    )

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var r6Cache: Map<String, CanonicalPartMesh>? = null

    @Volatile
    private var r15Cache: Map<String, CanonicalPartMesh>? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getR6Parts(): Map<String, CanonicalPartMesh> {
        r6Cache?.let { return it }
        synchronized(this) {
            r6Cache?.let { return it }
            val loaded = loadAssetObjGroups(R6_ASSET_PATH)
            r6Cache = loaded
            return loaded
        }
    }

    fun getR15Parts(): Map<String, CanonicalPartMesh> {
        r15Cache?.let { return it }
        synchronized(this) {
            r15Cache?.let { return it }
            val loaded = loadAssetObjGroups(R15_ASSET_PATH)
            r15Cache = loaded
            return loaded
        }
    }

    /**
     * Instantiates a scaled [MeshGroup] from a canonical bundled OBJ part, recalculating:
     * 1. Positions scaled by `(scaleX, scaleY, scaleZ)`
     * 2. Inverse-scaled & renormalized normals so non-uniform scales light smoothly
     * 3. Exact 585x559 Shirt/Pants template box-projected UVs when [uvLayout] is supplied
     */
    internal fun buildPartMeshGroup(
        part: CanonicalPartMesh,
        groupName: String,
        material: MaterialDef,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        scaleZ: Float = 1f,
        uvLayout: RobloxRigBuilder.BoxUvLayout? = null,
    ): MeshGroup {
        val src = part.vertices
        val dst = FloatArray(src.size)
        val hx = (part.rawSizeX * 0.5f * scaleX).coerceAtLeast(1e-4f)
        val hy = (part.rawSizeY * 0.5f * scaleY).coerceAtLeast(1e-4f)
        val hz = (part.rawSizeZ * 0.5f * scaleZ).coerceAtLeast(1e-4f)
        val invSx = 1f / scaleX.coerceAtLeast(1e-4f)
        val invSy = 1f / scaleY.coerceAtLeast(1e-4f)
        val invSz = 1f / scaleZ.coerceAtLeast(1e-4f)

        var i = 0
        while (i < src.size) {
            val px = src[i] * scaleX
            val py = src[i + 1] * scaleY
            val pz = src[i + 2] * scaleZ

            var nx = src[i + 3] * invSx
            var ny = src[i + 4] * invSy
            var nz = src[i + 5] * invSz
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            if (nLen > 1e-5f) {
                nx /= nLen
                ny /= nLen
                nz /= nLen
            } else {
                nx = 0f; ny = 1f; nz = 0f
            }

            dst[i] = px
            dst[i + 1] = py
            dst[i + 2] = pz
            dst[i + 3] = nx
            dst[i + 4] = ny
            dst[i + 5] = nz

            if (uvLayout != null) {
                val fx = ((px / hx) * 0.5f + 0.5f).coerceIn(0f, 1f)
                val fy = ((py / hy) * 0.5f + 0.5f).coerceIn(0f, 1f)
                val fz = ((pz / hz) * 0.5f + 0.5f).coerceIn(0f, 1f)
                val ax = abs(nx)
                val ay = abs(ny)
                val az = abs(nz)
                val u: Float
                val v: Float
                when {
                    az >= ax && az >= ay && nz >= 0f -> {
                        val r = uvLayout.front
                        u = r.u0 + (r.u1 - r.u0) * fx
                        v = r.v0 + (r.v1 - r.v0) * (1f - fy)
                    }
                    az >= ax && az >= ay && nz < 0f -> {
                        val r = uvLayout.back
                        u = r.u0 + (r.u1 - r.u0) * (1f - fx)
                        v = r.v0 + (r.v1 - r.v0) * (1f - fy)
                    }
                    ax >= ay && nx >= 0f -> {
                        val r = uvLayout.posX
                        u = r.u0 + (r.u1 - r.u0) * (1f - fz)
                        v = r.v0 + (r.v1 - r.v0) * (1f - fy)
                    }
                    ax >= ay && nx < 0f -> {
                        val r = uvLayout.negX
                        u = r.u0 + (r.u1 - r.u0) * fz
                        v = r.v0 + (r.v1 - r.v0) * (1f - fy)
                    }
                    ny >= 0f -> {
                        val r = uvLayout.top
                        u = r.u0 + (r.u1 - r.u0) * fx
                        v = r.v0 + (r.v1 - r.v0) * (1f - fz)
                    }
                    else -> {
                        val r = uvLayout.bottom
                        u = r.u0 + (r.u1 - r.u0) * fx
                        v = r.v0 + (r.v1 - r.v0) * fz
                    }
                }
                dst[i + 6] = u
                dst[i + 7] = v
            } else {
                dst[i + 6] = src[i + 6]
                dst[i + 7] = src[i + 7]
            }
            i += 8
        }

        return MeshGroup(
            materialName = groupName,
            material = material,
            vertices = dst,
            vertexCount = dst.size / 8,
        )
    }

    private fun openAssetStream(relativePath: String): InputStream? {
        appContext?.let { ctx ->
            runCatching { return ctx.assets.open(relativePath) }
        }
        val candidates = listOf(
            File("app/src/main/assets/$relativePath"),
            File("src/main/assets/$relativePath"),
            File("assets/$relativePath"),
        )
        for (f in candidates) {
            if (f.isFile) return f.inputStream()
        }
        return null
    }

    private fun loadAssetObjGroups(relativePath: String): Map<String, CanonicalPartMesh> {
        val stream = openAssetStream(relativePath) ?: return emptyMap()
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parseObjGroups(text)
    }

    internal fun parseObjGroups(objText: String): Map<String, CanonicalPartMesh> {
        val positions = ArrayList<FloatArray>(4096)
        val normals = ArrayList<FloatArray>(4096)
        val texCoords = ArrayList<FloatArray>(4096)

        val groupFaces = LinkedHashMap<String, MutableList<IntArray>>()
        var currentGroup = "default"

        objText.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("\\s+"))
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: 0f
                    val y = parts[2].toFloatOrNull() ?: 0f
                    val z = parts[3].toFloatOrNull() ?: 0f
                    positions.add(floatArrayOf(x, y, z))
                }
                "vn" -> if (parts.size >= 4) {
                    val nx = parts[1].toFloatOrNull() ?: 0f
                    val ny = parts[2].toFloatOrNull() ?: 1f
                    val nz = parts[3].toFloatOrNull() ?: 0f
                    normals.add(floatArrayOf(nx, ny, nz))
                }
                "vt" -> if (parts.size >= 3) {
                    val u = parts[1].toFloatOrNull() ?: 0f
                    val v = 1f - (parts[2].toFloatOrNull() ?: 0f)
                    texCoords.add(floatArrayOf(u, v))
                }
                "g", "o" -> {
                    val name = parts.drop(1).joinToString(" ").trim()
                    if (name.isNotEmpty()) currentGroup = name
                }
                "f" -> if (parts.size >= 4) {
                    val poly = ArrayList<Triple<Int, Int, Int>>(parts.size - 1)
                    for (t in 1 until parts.size) {
                        val sp = parts[t].split('/')
                        val vi = sp[0].toIntOrNull()?.let { if (it < 0) positions.size + it else it - 1 } ?: -1
                        if (vi !in positions.indices) continue
                        val ti = sp.getOrNull(1)?.toIntOrNull()?.let { if (it < 0) texCoords.size + it else it - 1 } ?: -1
                        val ni = sp.getOrNull(2)?.toIntOrNull()?.let { if (it < 0) normals.size + it else it - 1 } ?: -1
                        poly.add(Triple(vi, ti, ni))
                    }
                    if (poly.size >= 3) {
                        val tris = groupFaces.getOrPut(currentGroup) { ArrayList() }
                        val a = poly[0]
                        for (k in 1 until poly.size - 1) {
                            val b = poly[k]
                            val c = poly[k + 1]
                            tris.add(
                                intArrayOf(
                                    a.first, a.second, a.third,
                                    b.first, b.second, b.third,
                                    c.first, c.second, c.third,
                                )
                            )
                        }
                    }
                }
            }
        }

        val out = LinkedHashMap<String, CanonicalPartMesh>(groupFaces.size)
        for ((groupName, tris) in groupFaces) {
            if (tris.isEmpty()) continue
            var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

            for (tri in tris) {
                for (corner in 0..2) {
                    val p = positions[tri[corner * 3]]
                    minX = min(minX, p[0]); maxX = max(maxX, p[0])
                    minY = min(minY, p[1]); maxY = max(maxY, p[1])
                    minZ = min(minZ, p[2]); maxZ = max(maxZ, p[2])
                }
            }
            val cx = (minX + maxX) * 0.5f
            val cy = (minY + maxY) * 0.5f
            val cz = (minZ + maxZ) * 0.5f

            val floats = FloatArray(tris.size * 3 * 8)
            var outIdx = 0
            for (tri in tris) {
                val p0 = positions[tri[0]]
                val p1 = positions[tri[3]]
                val p2 = positions[tri[6]]
                // Face normal fallback (already rotated 180 deg around Y: x' = -x, y' = y, z' = -z)
                val e1x = -(p1[0] - p0[0]); val e1y = p1[1] - p0[1]; val e1z = -(p1[2] - p0[2])
                val e2x = -(p2[0] - p0[0]); val e2y = p2[1] - p0[1]; val e2z = -(p2[2] - p0[2])
                var fnx = e1y * e2z - e1z * e2y
                var fny = e1z * e2x - e1x * e2z
                var fnz = e1x * e2y - e1y * e2x
                val fLen = sqrt(fnx * fnx + fny * fny + fnz * fnz)
                if (fLen > 1e-6f) {
                    fnx /= fLen; fny /= fLen; fnz /= fLen
                } else {
                    fnx = 0f; fny = 1f; fnz = 0f
                }

                for (corner in 0..2) {
                    val vi = tri[corner * 3]
                    val ti = tri[corner * 3 + 1]
                    val ni = tri[corner * 3 + 2]
                    val pos = positions[vi]
                    // Center around group origin & rotate 180 deg around Y so Studio -Z faces OpenGL +Z
                    floats[outIdx++] = -(pos[0] - cx)
                    floats[outIdx++] = pos[1] - cy
                    floats[outIdx++] = -(pos[2] - cz)

                    if (ni in normals.indices) {
                        val n = normals[ni]
                        var rnx = -n[0]
                        var rny = n[1]
                        var rnz = -n[2]
                        val nl = sqrt(rnx * rnx + rny * rny + rnz * rnz)
                        if (nl > 1e-5f) {
                            rnx /= nl; rny /= nl; rnz /= nl
                        } else {
                            rnx = fnx; rny = fny; rnz = fnz
                        }
                        floats[outIdx++] = rnx
                        floats[outIdx++] = rny
                        floats[outIdx++] = rnz
                    } else {
                        floats[outIdx++] = fnx
                        floats[outIdx++] = fny
                        floats[outIdx++] = fnz
                    }

                    if (ti in texCoords.indices) {
                        val uv = texCoords[ti]
                        floats[outIdx++] = uv[0]
                        floats[outIdx++] = uv[1]
                    } else {
                        floats[outIdx++] = 0f
                        floats[outIdx++] = 0f
                    }
                }
            }

            out[groupName] = CanonicalPartMesh(
                groupName = groupName,
                rawSizeX = (maxX - minX).coerceAtLeast(0.05f),
                rawSizeY = (maxY - minY).coerceAtLeast(0.05f),
                rawSizeZ = (maxZ - minZ).coerceAtLeast(0.05f),
                rawCenterX = cx,
                rawCenterY = cy,
                rawCenterZ = cz,
                vertices = floats,
            )
        }
        return out
    }
}
