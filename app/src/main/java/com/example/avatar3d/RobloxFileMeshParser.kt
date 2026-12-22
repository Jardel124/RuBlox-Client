package com.example.avatar3d

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure-Kotlin parser for Roblox binary `FileMesh` (`version 2.00` and `version 3.00`) geometry buffers
 * returned by `assetdelivery.roblox.com`. Supports vertex positions, normals, UVs, and triangle faces.
 */
object RobloxFileMeshParser {

    fun isRobloxFileMesh(bytes: ByteArray): Boolean {
        if (bytes.size < 20) return false
        val header = String(bytes, 0, minOf(bytes.size, 14), Charsets.US_ASCII)
        return header.startsWith("version 2.") || header.startsWith("version 3.") || header.startsWith("version 4.")
    }

    fun parseToNormalizedGroups(
        bytes: ByteArray,
        materialName: String,
        textureHash: String? = null,
        targetMaxDim: Float = 1.6f,
        alignBottomY: Boolean = false,
    ): List<MeshGroup> {
        if (bytes.size < 28) return emptyList()
        val newlineIdx = bytes.indexOf('\n'.code.toByte())
        if (newlineIdx <= 0 || newlineIdx >= 24) return emptyList()
        val version = String(bytes, 0, newlineIdx, Charsets.US_ASCII).trim()
        val offset = newlineIdx + 1

        val buf = ByteBuffer.wrap(bytes, offset, bytes.size - offset).order(ByteOrder.LITTLE_ENDIAN)
        return when {
            version.startsWith("version 2.") || version.startsWith("version 3.") -> {
                parseV2OrV3(buf, version.startsWith("version 3."), materialName, textureHash, targetMaxDim, alignBottomY)
            }
            version.startsWith("version 4.") -> {
                parseV4(buf, materialName, textureHash, targetMaxDim, alignBottomY)
            }
            else -> emptyList()
        }
    }

    private fun parseV2OrV3(
        buf: ByteBuffer,
        isV3: Boolean,
        materialName: String,
        textureHash: String?,
        targetMaxDim: Float,
        alignBottomY: Boolean,
    ): List<MeshGroup> {
        val headerSize = if (isV3) 16 else 12
        if (buf.remaining() < headerSize) return emptyList()

        val cbSize = buf.short.toInt() and 0xFFFF
        val cbVertices = buf.get().toInt() and 0xFF
        val cbFaces = buf.get().toInt() and 0xFF
        val sizeofLod = if (isV3) (buf.short.toInt() and 0xFFFF) else 0
        val numLods = if (isV3) (buf.short.toInt() and 0xFFFF) else 0
        val numVerts = buf.int
        val numFaces = buf.int

        if (cbSize < 12 || numVerts <= 0 || numFaces <= 0 || numVerts > 150_000 || numFaces > 300_000) {
            return emptyList()
        }
        val extraHeaderBytes = (cbSize - headerSize).coerceAtLeast(0)
        if (buf.remaining() < extraHeaderBytes) return emptyList()
        buf.position(buf.position() + extraHeaderBytes)

        val vertStride = cbVertices.coerceAtLeast(36)
        val faceStride = cbFaces.coerceAtLeast(12)
        val requiredBytes = numVerts.toLong() * vertStride + numFaces.toLong() * faceStride
        if (buf.remaining() < requiredBytes) return emptyList()

        val positions = ArrayList<FloatArray>(numVerts)
        val normals = ArrayList<FloatArray>(numVerts)
        val uvs = ArrayList<FloatArray>(numVerts)

        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        for (i in 0 until numVerts) {
            val startPos = buf.position()
            val px = buf.float.let { if (it.isFinite()) it else 0f }
            val py = buf.float.let { if (it.isFinite()) it else 0f }
            val pz = buf.float.let { if (it.isFinite()) it else 0f }
            val nx = buf.float.let { if (it.isFinite()) it else 0f }
            val ny = buf.float.let { if (it.isFinite()) it else 1f }
            val nz = buf.float.let { if (it.isFinite()) it else 0f }
            val tu = buf.float.let { if (it.isFinite()) it else 0f }
            val tv = buf.float.let { if (it.isFinite()) it else 0f }
            buf.position(startPos + vertStride)

            if (px < minX) minX = px; if (px > maxX) maxX = px
            if (py < minY) minY = py; if (py > maxY) maxY = py
            if (pz < minZ) minZ = pz; if (pz > maxZ) maxZ = pz

            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            val norm = if (nLen > 1e-5f) floatArrayOf(nx / nLen, ny / nLen, nz / nLen) else floatArrayOf(0f, 1f, 0f)
            positions.add(floatArrayOf(px, py, pz))
            normals.add(norm)
            uvs.add(floatArrayOf(tu, 1f - tv))
        }

        // For V3 meshes with LOD offsets, only emit the highest-detail LOD0 face range when specified
        var lodFaceLimit = numFaces
        val facesStartPos = buf.position()
        val lodsStartPos = facesStartPos + numFaces * faceStride
        if (isV3 && numLods >= 2 && sizeofLod == 4 && buf.limit() >= lodsStartPos + 8) {
            val saved = buf.position()
            buf.position(lodsStartPos)
            val lod0Start = buf.int
            val lod0End = buf.int
            if (lod0Start == 0 && lod0End in 1..numFaces) {
                lodFaceLimit = lod0End
            }
            buf.position(saved)
        }

        return buildMeshGroupsFromIndexedData(
            buf = buf,
            numVerts = numVerts,
            lodFaceLimit = lodFaceLimit,
            faceStride = faceStride,
            positions = positions,
            normals = normals,
            uvs = uvs,
            minX = minX, maxX = maxX,
            minY = minY, maxY = maxY,
            minZ = minZ, maxZ = maxZ,
            materialName = materialName,
            textureHash = textureHash,
            targetMaxDim = targetMaxDim,
            alignBottomY = alignBottomY,
        )
    }

    /**
     * Parses Roblox binary `FileMesh` `version 4.00` / `version 4.01` used by modern hats, hair, and MeshParts.
     * Layout:
     * - uint16 sizeof_MeshHeader (>= 24)
     * - uint16 lodType
     * - uint32 numVerts
     * - uint32 numFaces
     * - uint16 numLodOffsets
     * - uint16 numBones
     * - uint32 sizeof_boneNamesBuffer
     * - uint16 numSubsets
     * - uint8 numHighQualityLODs
     * - uint8 unusedPadding
     * Followed by vertices (40B each), optional bone weights (numVerts * 8B if numBones > 0), faces (numFaces * 12B), lodOffsets.
     */
    private fun parseV4(
        buf: ByteBuffer,
        materialName: String,
        textureHash: String?,
        targetMaxDim: Float,
        alignBottomY: Boolean,
    ): List<MeshGroup> {
        if (buf.remaining() < 24) return emptyList()
        val sizeofHeader = buf.short.toInt() and 0xFFFF
        /* lodType */ buf.short
        val numVerts = buf.int
        val numFaces = buf.int
        val numLodOffsets = buf.short.toInt() and 0xFFFF
        val numBones = buf.short.toInt() and 0xFFFF
        /* sizeofBoneNames */ buf.int
        /* numSubsets */ buf.short
        /* numHighQualityLODs */ buf.get()
        /* padding */ buf.get()

        if (sizeofHeader < 24 || numVerts <= 0 || numFaces <= 0 || numVerts > 150_000 || numFaces > 300_000) {
            return emptyList()
        }
        val extraHeaderBytes = (sizeofHeader - 24).coerceAtLeast(0)
        if (buf.remaining() < extraHeaderBytes) return emptyList()
        buf.position(buf.position() + extraHeaderBytes)

        val vertStride = 40 // pos(12) + norm(12) + uv(8) + tangent(4) + rgba(4)
        val boneWeightBytes = if (numBones > 0) numVerts.toLong() * 8L else 0L
        val faceStride = 12
        val requiredBytes = numVerts.toLong() * vertStride + boneWeightBytes + numFaces.toLong() * faceStride
        if (buf.remaining() < requiredBytes) return emptyList()

        val positions = ArrayList<FloatArray>(numVerts)
        val normals = ArrayList<FloatArray>(numVerts)
        val uvs = ArrayList<FloatArray>(numVerts)

        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY; var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY

        for (i in 0 until numVerts) {
            val startPos = buf.position()
            val px = buf.float.let { if (it.isFinite()) it else 0f }
            val py = buf.float.let { if (it.isFinite()) it else 0f }
            val pz = buf.float.let { if (it.isFinite()) it else 0f }
            val nx = buf.float.let { if (it.isFinite()) it else 0f }
            val ny = buf.float.let { if (it.isFinite()) it else 1f }
            val nz = buf.float.let { if (it.isFinite()) it else 0f }
            val tu = buf.float.let { if (it.isFinite()) it else 0f }
            val tv = buf.float.let { if (it.isFinite()) it else 0f }
            buf.position(startPos + vertStride)

            if (px < minX) minX = px; if (px > maxX) maxX = px
            if (py < minY) minY = py; if (py > maxY) maxY = py
            if (pz < minZ) minZ = pz; if (pz > maxZ) maxZ = pz

            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            val norm = if (nLen > 1e-5f) floatArrayOf(nx / nLen, ny / nLen, nz / nLen) else floatArrayOf(0f, 1f, 0f)
            positions.add(floatArrayOf(px, py, pz))
            normals.add(norm)
            uvs.add(floatArrayOf(tu, 1f - tv))
        }

        if (boneWeightBytes > 0L) {
            buf.position(buf.position() + boneWeightBytes.toInt())
        }

        var lodFaceLimit = numFaces
        val facesStartPos = buf.position()
        val lodsStartPos = facesStartPos + numFaces * faceStride
        if (numLodOffsets >= 2 && buf.limit() >= lodsStartPos + 8) {
            val saved = buf.position()
            buf.position(lodsStartPos)
            val lod0Start = buf.int
            val lod0End = buf.int
            if (lod0Start == 0 && lod0End in 1..numFaces) {
                lodFaceLimit = lod0End
            }
            buf.position(saved)
        }

        return buildMeshGroupsFromIndexedData(
            buf = buf,
            numVerts = numVerts,
            lodFaceLimit = lodFaceLimit,
            faceStride = faceStride,
            positions = positions,
            normals = normals,
            uvs = uvs,
            minX = minX, maxX = maxX,
            minY = minY, maxY = maxY,
            minZ = minZ, maxZ = maxZ,
            materialName = materialName,
            textureHash = textureHash,
            targetMaxDim = targetMaxDim,
            alignBottomY = alignBottomY,
        )
    }

    private fun buildMeshGroupsFromIndexedData(
        buf: ByteBuffer,
        numVerts: Int,
        lodFaceLimit: Int,
        faceStride: Int,
        positions: List<FloatArray>,
        normals: List<FloatArray>,
        uvs: List<FloatArray>,
        minX: Float, maxX: Float,
        minY: Float, maxY: Float,
        minZ: Float, maxZ: Float,
        materialName: String,
        textureHash: String?,
        targetMaxDim: Float,
        alignBottomY: Boolean,
    ): List<MeshGroup> {
        val cx = (minX + maxX) * 0.5f
        val cy = if (alignBottomY) minY else (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val span = max(max(maxX - minX, maxY - minY), maxZ - minZ).coerceAtLeast(0.001f)
        val scale = targetMaxDim / span

        val out = ArrayList<Float>(lodFaceLimit * 24)
        for (f in 0 until lodFaceLimit) {
            val startFace = buf.position()
            val a = buf.int
            val b = buf.int
            val c = buf.int
            buf.position(startFace + faceStride)
            if (a !in 0 until numVerts || b !in 0 until numVerts || c !in 0 until numVerts) continue

            for (idx in intArrayOf(a, b, c)) {
                val p = positions[idx]
                val n = normals[idx]
                val uv = uvs[idx]
                out.add((p[0] - cx) * scale)
                out.add((p[1] - cy) * scale)
                out.add((p[2] - cz) * scale)
                out.add(n[0])
                out.add(n[1])
                out.add(n[2])
                out.add(uv[0])
                out.add(uv[1])
            }
        }

        if (out.isEmpty()) return emptyList()
        val arr = out.toFloatArray()
        val mat = MaterialDef(
            name = materialName,
            diffuseR = 1f,
            diffuseG = 1f,
            diffuseB = 1f,
            alpha = 1f,
            textureHash = textureHash,
        )
        return listOf(MeshGroup(materialName, mat, arr, arr.size / 8))
    }

    fun toObjString(bytes: ByteArray): String? {
        val groups = parseToNormalizedGroups(bytes, materialName = "rbx_mesh", targetMaxDim = 2.0f)
        val group = groups.firstOrNull() ?: return null
        val sb = StringBuilder(group.vertexCount * 40)
        sb.appendLine("mtllib mesh.mtl")
        sb.appendLine("usemtl rbx_mesh")
        val v = group.vertices
        var i = 0
        while (i < v.size) {
            sb.append("v ").append(v[i]).append(' ').append(v[i + 1]).append(' ').append(v[i + 2]).append('\n')
            sb.append("vn ").append(v[i + 3]).append(' ').append(v[i + 4]).append(' ').append(v[i + 5]).append('\n')
            sb.append("vt ").append(v[i + 6]).append(' ').append(1f - v[i + 7]).append('\n')
            i += 8
        }
        var tri = 1
        while (tri + 2 <= group.vertexCount) {
            sb.append("f ")
                .append(tri).append('/').append(tri).append('/').append(tri).append(' ')
                .append(tri + 1).append('/').append(tri + 1).append('/').append(tri + 1).append(' ')
                .append(tri + 2).append('/').append(tri + 2).append('/').append(tri + 2).append('\n')
            tri += 3
        }
        return sb.toString()
    }
}
