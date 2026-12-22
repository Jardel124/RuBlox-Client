package com.example.avatar3d

import com.example.data.model.AvatarType
import com.example.data.model.Mat3Data
import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.Vec3Data
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin parser for Roblox Binary Format (`<roblox!` / `.rbxm` / `.rbxl`),
 * including pure-Kotlin raw LZ4 block decompression for compressed chunks (`INST`, `PROP`, `PRNT`, `SSTR`).
 *
 * Allows RuBlox to decode real Roblox `KeyframeSequence`, `Animation`, `Accessory`, `MeshPart`,
 * `SpecialMesh`, `Shirt`, `Pants`, and `Decal` payloads returned in binary RBXM form by
 * `assetdelivery.roblox.com`.
 */
object RobloxRbxmBinaryParser {

    private val MAGIC = byteArrayOf(
        '<'.code.toByte(), 'r'.code.toByte(), 'o'.code.toByte(), 'b'.code.toByte(),
        'l'.code.toByte(), 'o'.code.toByte(), 'x'.code.toByte(), '!'.code.toByte(),
        0x89.toByte(), 0xFF.toByte(), 0x0D, 0x0A, 0x1A, 0x0A,
    )

    data class RbxmCFrame(
        val tx: Float = 0f,
        val ty: Float = 0f,
        val tz: Float = 0f,
        val r00: Float = 1f, val r01: Float = 0f, val r02: Float = 0f,
        val r10: Float = 0f, val r11: Float = 1f, val r12: Float = 0f,
        val r20: Float = 0f, val r21: Float = 0f, val r22: Float = 1f,
    ) {
        fun toQuat(): Quat = Quat.fromRotationMatrix(r00, r01, r02, r10, r11, r12, r20, r21, r22)
        fun toMat3(): Mat3Data = Mat3Data(r00, r01, r02, r10, r11, r12, r20, r21, r22)
    }

    class RbxmInstance(
        val referent: Int,
        val className: String,
    ) {
        var parent: RbxmInstance? = null
        val children = mutableListOf<RbxmInstance>()
        val props = linkedMapOf<String, Any>()

        fun stringProp(name: String): String? =
            (props[name] as? String)?.trim()?.takeIf { it.isNotBlank() }

        fun floatProp(name: String): Float? = when (val v = props[name]) {
            is Float -> v
            is Double -> v.toFloat()
            is Int -> v.toFloat()
            else -> null
        }

        fun intProp(name: String): Int? = props[name] as? Int
        fun boolProp(name: String): Boolean? = props[name] as? Boolean
        fun vec3Prop(name: String): Vec3Data? = props[name] as? Vec3Data
        fun cframeProp(name: String): RbxmCFrame? = props[name] as? RbxmCFrame
    }

    class RbxmDocument(
        val roots: List<RbxmInstance>,
        val allInstances: List<RbxmInstance>,
    ) {
        fun findFirstByClass(className: String): RbxmInstance? =
            allInstances.firstOrNull { it.className.equals(className, ignoreCase = true) }

        fun findAllByClass(className: String): List<RbxmInstance> =
            allInstances.filter { it.className.equals(className, ignoreCase = true) }
    }

    fun isBinaryRbxm(bytes: ByteArray): Boolean {
        if (bytes.size < 32) return false
        for (i in 0 until 8) {
            if (bytes[i] != MAGIC[i]) return false
        }
        return true
    }

    fun parse(bytes: ByteArray): RbxmDocument? {
        if (!isBinaryRbxm(bytes)) return null
        return runCatching {
            val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            header.position(14)
            val version = header.short.toInt() and 0xFFFF
            if (version > 2) return null
            val numClasses = header.int
            val numInstances = header.int
            if (numClasses < 0 || numClasses > 10_000 || numInstances < 0 || numInstances > 200_000) return null
            header.position(32)

            val classReferents = HashMap<Int, IntArray>(numClasses.coerceAtLeast(4))
            val instancesByRef = LinkedHashMap<Int, RbxmInstance>(numInstances.coerceAtLeast(8))
            val sharedStrings = mutableListOf<String>()
            val parentLinks = mutableListOf<Pair<Int, Int>>()

            while (header.remaining() >= 16) {
                val tagBytes = ByteArray(4)
                header.get(tagBytes)
                val tag = String(tagBytes, Charsets.US_ASCII)
                val compressedLen = header.int
                val uncompressedLen = header.int
                header.int // reserved

                if (tag == "END\u0000") break
                if (uncompressedLen < 0 || uncompressedLen > 32 * 1024 * 1024) break

                val payload: ByteArray = if (compressedLen == 0) {
                    if (header.remaining() < uncompressedLen) break
                    ByteArray(uncompressedLen).also { header.get(it) }
                } else {
                    if (compressedLen < 0 || header.remaining() < compressedLen) break
                    val comp = ByteArray(compressedLen).also { header.get(it) }
                    if (isZstdFrame(comp)) {
                        // ZSTD chunk cannot be unpacked purely without external native lib; skip this chunk safely
                        continue
                    }
                    decompressLz4Block(comp, uncompressedLen) ?: continue
                }

                when (tag) {
                    "SSTR" -> parseSstrChunk(payload, sharedStrings)
                    "INST" -> parseInstChunk(payload, classReferents, instancesByRef)
                    "PROP" -> parsePropChunk(payload, classReferents, instancesByRef, sharedStrings)
                    "PRNT" -> parsePrntChunk(payload, parentLinks)
                }
            }

            if (instancesByRef.isEmpty()) return null

            for ((childRef, parentRef) in parentLinks) {
                val child = instancesByRef[childRef] ?: continue
                val parent = instancesByRef[parentRef]
                if (parent != null && parent !== child) {
                    child.parent = parent
                    parent.children.add(child)
                }
            }

            val roots = instancesByRef.values.filter { it.parent == null }
            RbxmDocument(roots = roots, allInstances = instancesByRef.values.toList())
        }.getOrNull()
    }

    fun parseKeyframeSequence(
        bytes: ByteArray,
        rbxAssetId: String? = null,
        rigTypeHint: AvatarType? = null,
    ): RbxKeyframeSequence? {
        val doc = parse(bytes) ?: return null
        val seqInst = doc.findFirstByClass("KeyframeSequence") ?: return null
        val seqName = seqInst.stringProp("Name") ?: "KeyframeSequence"
        val looped = seqInst.boolProp("Loop") ?: true
        val priorityToken = seqInst.intProp("Priority") ?: 2
        val priority = when (priorityToken) {
            0 -> AnimationPriority.CORE
            1 -> AnimationPriority.IDLE
            2 -> AnimationPriority.MOVEMENT
            else -> AnimationPriority.ACTION
        }

        val kfInstances = seqInst.children.filter { it.className.equals("Keyframe", ignoreCase = true) }
        if (kfInstances.isEmpty()) return null

        val detectedRig = rigTypeHint ?: run {
            val poseNames = doc.findAllByClass("Pose").mapNotNull { it.stringProp("Name") }
            if (poseNames.any { it.contains("UpperTorso", true) || it.contains("LeftUpperArm", true) }) {
                AvatarType.R15
            } else {
                AvatarType.R6
            }
        }

        val keyframes = kfInstances.mapNotNull { kf ->
            val time = kf.floatProp("Time") ?: return@mapNotNull null
            val poses = linkedMapOf<String, RbxJointPose>()
            var rootOffsetY = 0f

            fun walk(node: RbxmInstance) {
                for (child in node.children) {
                    if (child.className.equals("Pose", ignoreCase = true)) {
                        val poseName = child.stringProp("Name").orEmpty()
                        val weight = (child.floatProp("Weight") ?: 1f).coerceIn(0f, 1f)
                        val cf = child.cframeProp("CFrame") ?: RbxmCFrame()
                        val styleToken = child.intProp("EasingStyle") ?: 0
                        val dirToken = child.intProp("EasingDirection") ?: 0
                        if (poseName.equals("HumanoidRootPart", true) || poseName.equals("LowerTorso", true) || poseName.equals("Torso", true)) {
                            rootOffsetY = cf.ty
                        }
                        val jointName = KeyframeSequenceParser.mapPosePartNameToJoint(poseName, detectedRig)
                        if (jointName != null && weight > 0.001f) {
                            poses[jointName] = RbxJointPose(
                                jointName = jointName,
                                quat = cf.toQuat(),
                                tx = cf.tx,
                                ty = cf.ty,
                                tz = cf.tz,
                                weight = weight,
                                easingStyle = RobloxEasingStyle.fromToken(styleToken),
                                easingDirection = RobloxEasingDirection.fromToken(dirToken),
                            ).robloxFrontToRigFront()
                        }
                        walk(child)
                    }
                }
            }
            walk(kf)
            RbxKeyframe(time = time.coerceAtLeast(0f), poses = poses, rootOffsetY = rootOffsetY)
        }.sortedBy { it.time }

        if (keyframes.isEmpty()) return null
        val duration = keyframes.last().time.coerceAtLeast(0.1f)
        return RbxKeyframeSequence(
            name = seqName,
            rbxAssetId = rbxAssetId,
            rigType = detectedRig,
            priority = priority,
            looped = looped,
            duration = duration,
            keyframes = keyframes,
        )
    }

    fun extractTargetAnimationId(bytes: ByteArray): RbxAssetUri? {
        val doc = parse(bytes)
        if (doc != null) {
            for (anim in doc.findAllByClass("Animation")) {
                val raw = anim.stringProp("AnimationId")
                val parsed = RbxAssetUri.parse(raw)
                if (parsed != null) return parsed
            }
        }
        // Fallback ASCII scan inside binary uncompressed sections
        val text = String(bytes, Charsets.ISO_8859_1)
        return RbxAssetUri.parse(
            Regex("""(?:rbxassetid://|roblox\.com/asset/\?id=)(\d{4,16})""", RegexOption.IGNORE_CASE)
                .find(text)?.value
        )
    }

    fun extractClothingOrFaceImageId(bytes: ByteArray): Long? {
        val doc = parse(bytes) ?: return null
        val propsToCheck = listOf("ShirtTemplate", "PantsTemplate", "Graphic", "Texture", "TextureID", "TextureId", "ColorMap")
        for (inst in doc.allInstances) {
            for (p in propsToCheck) {
                val id = RobloxAssetXmlParser.extractAssetIdFromReference(inst.stringProp(p))
                if (id != null && id > 0L) return id
            }
        }
        return null
    }

    fun parseAccessorySpec(assetId: Long, bytes: ByteArray): ParsedAccessorySpec? {
        val doc = parse(bytes) ?: return null
        val accessory = doc.findFirstByClass("Accessory") ?: doc.findFirstByClass("Hat")
        val handle = doc.findFirstByClass("MeshPart")
            ?: doc.findFirstByClass("Part")
            ?: doc.allInstances.firstOrNull { it.stringProp("Name").equals("Handle", true) }
        val specialMesh = doc.findFirstByClass("SpecialMesh")
        val surfaceApp = doc.findFirstByClass("SurfaceAppearance")
        val attachment = doc.findFirstByClass("Attachment")

        val attachmentName = attachment?.stringProp("Name")
        val cf = accessory?.cframeProp("AttachmentPoint")
            ?: attachment?.cframeProp("CFrame")
            ?: RbxmCFrame()
        val meshScale = specialMesh?.vec3Prop("Scale") ?: Vec3Data(1f, 1f, 1f)
        val partSize = handle?.vec3Prop("Size")

        val meshId = listOf(
            handle?.stringProp("MeshId"),
            handle?.stringProp("MeshID"),
            specialMesh?.stringProp("MeshId"),
            specialMesh?.stringProp("MeshID"),
        ).firstNotNullOfOrNull { RobloxAssetXmlParser.extractAssetIdFromReference(it) }

        val textureId = listOf(
            handle?.stringProp("TextureID"),
            handle?.stringProp("TextureId"),
            specialMesh?.stringProp("TextureId"),
            specialMesh?.stringProp("TextureID"),
            surfaceApp?.stringProp("ColorMap"),
        ).firstNotNullOfOrNull { RobloxAssetXmlParser.extractAssetIdFromReference(it) }

        return ParsedAccessorySpec(
            assetId = assetId,
            attachmentName = attachmentName,
            attachmentPos = Vec3Data(cf.tx, cf.ty, cf.tz),
            meshScale = meshScale,
            meshId = meshId,
            textureId = textureId,
            partSize = partSize,
            attachmentRot = cf.toMat3(),
        )
    }

    // --- Binary Chunk Decoders ---

    private fun parseSstrChunk(payload: ByteArray, out: MutableList<String>) {
        if (payload.size < 8) return
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        buf.int // version
        val count = buf.int.coerceIn(0, 10_000)
        for (i in 0 until count) {
            if (buf.remaining() < 20) break
            buf.position(buf.position() + 16) // 16-byte hash
            val len = buf.int
            if (len < 0 || len > buf.remaining()) break
            val b = ByteArray(len)
            buf.get(b)
            out.add(String(b, Charsets.UTF_8))
        }
    }

    private fun parseInstChunk(
        payload: ByteArray,
        classReferents: MutableMap<Int, IntArray>,
        instancesByRef: MutableMap<Int, RbxmInstance>,
    ) {
        if (payload.size < 10) return
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val classIdx = buf.int
        val className = readRbxString(buf) ?: return
        buf.get() // isService
        val count = buf.int
        if (count < 0 || count > 200_000 || buf.remaining() < count * 4) return

        val refs = readInterleavedReferents(buf, count)
        classReferents[classIdx] = refs
        for (r in refs) {
            instancesByRef[r] = RbxmInstance(r, className)
        }
    }

    private fun parsePrntChunk(payload: ByteArray, outLinks: MutableList<Pair<Int, Int>>) {
        if (payload.size < 5) return
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        buf.get() // version
        val count = buf.int
        if (count <= 0 || buf.remaining() < count * 8) return
        val children = readInterleavedReferents(buf, count)
        val parents = readInterleavedReferents(buf, count)
        for (i in 0 until count) {
            outLinks.add(children[i] to parents[i])
        }
    }

    private fun parsePropChunk(
        payload: ByteArray,
        classReferents: Map<Int, IntArray>,
        instancesByRef: Map<Int, RbxmInstance>,
        sharedStrings: List<String>,
    ) {
        if (payload.size < 9) return
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val classIdx = buf.int
        val propName = readRbxString(buf) ?: return
        if (!buf.hasRemaining()) return
        val typeId = buf.get().toInt() and 0xFF
        val refs = classReferents[classIdx] ?: return
        val n = refs.size
        if (n == 0) return

        when (typeId) {
            0x01 -> { // String / Binary / Content
                for (i in 0 until n) {
                    val str = readRbxString(buf) ?: return
                    instancesByRef[refs[i]]?.props?.put(propName, str)
                }
            }
            0x02 -> { // Bool
                if (buf.remaining() < n) return
                for (i in 0 until n) {
                    instancesByRef[refs[i]]?.props?.put(propName, buf.get().toInt() != 0)
                }
            }
            0x03 -> { // Int32
                val vals = readInterleavedInt32(buf, n) ?: return
                for (i in 0 until n) instancesByRef[refs[i]]?.props?.put(propName, vals[i])
            }
            0x04 -> { // Float32
                val vals = readInterleavedFloat32(buf, n) ?: return
                for (i in 0 until n) instancesByRef[refs[i]]?.props?.put(propName, vals[i])
            }
            0x05 -> { // Double
                if (buf.remaining() < n * 8) return
                for (i in 0 until n) {
                    instancesByRef[refs[i]]?.props?.put(propName, buf.double)
                }
            }
            0x0B, 0x12 -> { // BrickColor / Enum (planar uint32)
                val vals = readInterleavedUInt32(buf, n) ?: return
                for (i in 0 until n) instancesByRef[refs[i]]?.props?.put(propName, vals[i])
            }
            0x0E -> { // Vector3 (3 planar RBX float arrays: X[n], Y[n], Z[n])
                val xs = readInterleavedFloat32(buf, n) ?: return
                val ys = readInterleavedFloat32(buf, n) ?: return
                val zs = readInterleavedFloat32(buf, n) ?: return
                for (i in 0 until n) {
                    instancesByRef[refs[i]]?.props?.put(propName, Vec3Data(xs[i], ys[i], zs[i]))
                }
            }
            0x10 -> { // CFrame: per-instance orientId (+ optional 9 LE floats) followed by X[n], Y[n], Z[n]
                val mats = Array(n) { FloatArray(9) }
                for (i in 0 until n) {
                    if (!buf.hasRemaining()) return
                    val orientId = buf.get().toInt() and 0xFF
                    if (orientId == 0) {
                        if (buf.remaining() < 36) return
                        for (k in 0 until 9) mats[i][k] = buf.float
                    } else {
                        mats[i] = orientMatrixFromId(orientId)
                    }
                }
                val xs = readInterleavedFloat32(buf, n) ?: return
                val ys = readInterleavedFloat32(buf, n) ?: return
                val zs = readInterleavedFloat32(buf, n) ?: return
                for (i in 0 until n) {
                    val m = mats[i]
                    instancesByRef[refs[i]]?.props?.put(
                        propName,
                        RbxmCFrame(
                            tx = xs[i], ty = ys[i], tz = zs[i],
                            r00 = m[0], r01 = m[1], r02 = m[2],
                            r10 = m[3], r11 = m[4], r12 = m[5],
                            r20 = m[6], r21 = m[7], r22 = m[8],
                        ),
                    )
                }
            }
            0x09 -> { // Color3 (3 planar float arrays: R[n], G[n], B[n])
                val rs = readInterleavedFloat32(buf, n) ?: return
                val gs = readInterleavedFloat32(buf, n) ?: return
                val bs = readInterleavedFloat32(buf, n) ?: return
                for (i in 0 until n) {
                    val ir = (rs[i].coerceIn(0f, 1f) * 255).toInt()
                    val ig = (gs[i].coerceIn(0f, 1f) * 255).toInt()
                    val ib = (bs[i].coerceIn(0f, 1f) * 255).toInt()
                    val argb = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                    instancesByRef[refs[i]]?.props?.put(propName, argb)
                }
            }
            0x1A -> { // Color3uint8 (3 planar byte arrays: R[n], G[n], B[n])
                if (buf.remaining() < n * 3) return
                val rs = ByteArray(n).also { buf.get(it) }
                val gs = ByteArray(n).also { buf.get(it) }
                val bs = ByteArray(n).also { buf.get(it) }
                for (i in 0 until n) {
                    val ir = rs[i].toInt() and 0xFF
                    val ig = gs[i].toInt() and 0xFF
                    val ib = bs[i].toInt() and 0xFF
                    val argb = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
                    instancesByRef[refs[i]]?.props?.put(propName, argb)
                }
            }
            0x1C -> { // SharedString index
                val idxs = readInterleavedUInt32(buf, n) ?: return
                for (i in 0 until n) {
                    val s = sharedStrings.getOrNull(idxs[i]) ?: continue
                    instancesByRef[refs[i]]?.props?.put(propName, s)
                }
            }
            0x1E -> { // OptionalCFrame or modern Content depending on format -> ignore gracefully if unknown
                // Handled safely without touching other chunks
            }
        }
    }

    private fun readRbxString(buf: ByteBuffer): String? {
        if (buf.remaining() < 4) return null
        val len = buf.int
        if (len < 0 || len > buf.remaining()) return null
        val b = ByteArray(len)
        buf.get(b)
        return String(b, Charsets.UTF_8)
    }

    private fun readInterleavedUInt32(buf: ByteBuffer, n: Int): IntArray? {
        if (buf.remaining() < n * 4) return null
        val start = buf.position()
        val arr = buf.array()
        val out = IntArray(n)
        for (i in 0 until n) {
            val b0 = arr[start + i].toInt() and 0xFF
            val b1 = arr[start + n + i].toInt() and 0xFF
            val b2 = arr[start + 2 * n + i].toInt() and 0xFF
            val b3 = arr[start + 3 * n + i].toInt() and 0xFF
            out[i] = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        }
        buf.position(start + n * 4)
        return out
    }

    private fun readInterleavedInt32(buf: ByteBuffer, n: Int): IntArray? {
        val raw = readInterleavedUInt32(buf, n) ?: return null
        for (i in 0 until n) {
            val v = raw[i]
            raw[i] = (v ushr 1) xor -(v and 1)
        }
        return raw
    }

    private fun readInterleavedReferents(buf: ByteBuffer, n: Int): IntArray {
        val diffs = readInterleavedInt32(buf, n) ?: return IntArray(n)
        var acc = 0
        for (i in 0 until n) {
            acc += diffs[i]
            diffs[i] = acc
        }
        return diffs
    }

    private fun readInterleavedFloat32(buf: ByteBuffer, n: Int): FloatArray? {
        val raw = readInterleavedUInt32(buf, n) ?: return null
        val out = FloatArray(n)
        for (i in 0 until n) {
            val r = raw[i]
            val ieee = (r ushr 1) or (r shl 31)
            val f = Float.fromBits(ieee)
            out[i] = if (f.isFinite()) f else 0f
        }
        return out
    }

    private fun orientMatrixFromId(orientId: Int): FloatArray {
        val idx = (orientId - 1).coerceIn(0, 35)
        val r0 = normalAxis(idx / 6)
        val r1 = normalAxis(idx % 6)
        val c2x = r0[1] * r1[2] - r0[2] * r1[1]
        val c2y = r0[2] * r1[0] - r0[0] * r1[2]
        val c2z = r0[0] * r1[1] - r0[1] * r1[0]
        // Columns are r0, r1, r2 -> stored row-major (r00,r01,r02, r10,r11,r12, r20,r21,r22)
        return floatArrayOf(
            r0[0], r1[0], c2x,
            r0[1], r1[1], c2y,
            r0[2], r1[2], c2z,
        )
    }

    private fun normalAxis(code: Int): FloatArray = when (code) {
        0 -> floatArrayOf(1f, 0f, 0f)
        1 -> floatArrayOf(0f, 1f, 0f)
        2 -> floatArrayOf(0f, 0f, 1f)
        3 -> floatArrayOf(-1f, 0f, 0f)
        4 -> floatArrayOf(0f, -1f, 0f)
        else -> floatArrayOf(0f, 0f, -1f)
    }

    private fun isZstdFrame(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x28.toByte() &&
            bytes[1] == 0xB5.toByte() &&
            bytes[2] == 0x2F.toByte() &&
            bytes[3] == 0xFD.toByte()

    /**
     * Pure-Kotlin raw LZ4 block decompressor used by RBXM compressed chunks (`INST`, `PROP`, `PRNT`, `SSTR`).
     */
    fun decompressLz4Block(src: ByteArray, uncompressedLen: Int): ByteArray? {
        if (uncompressedLen < 0 || uncompressedLen > 32 * 1024 * 1024) return null
        if (uncompressedLen == 0) return ByteArray(0)
        val dst = ByteArray(uncompressedLen)
        var s = 0
        var d = 0

        while (s < src.size) {
            val token = src[s++].toInt() and 0xFF
            var litLen = (token ushr 4) and 0x0F
            if (litLen == 15) {
                var add: Int
                do {
                    if (s >= src.size) return null
                    add = src[s++].toInt() and 0xFF
                    litLen += add
                } while (add == 255)
            }
            if (s + litLen > src.size || d + litLen > uncompressedLen) return null
            System.arraycopy(src, s, dst, d, litLen)
            s += litLen
            d += litLen
            if (s >= src.size || d >= uncompressedLen) break

            if (s + 2 > src.size) return null
            val offset = (src[s].toInt() and 0xFF) or ((src[s + 1].toInt() and 0xFF) shl 8)
            s += 2
            if (offset <= 0 || offset > d) return null

            var matchLen = (token and 0x0F) + 4
            if ((token and 0x0F) == 15) {
                var add: Int
                do {
                    if (s >= src.size) return null
                    add = src[s++].toInt() and 0xFF
                    matchLen += add
                } while (add == 255)
            }
            if (d + matchLen > uncompressedLen) return null

            var matchPos = d - offset
            for (k in 0 until matchLen) {
                dst[d++] = dst[matchPos++]
            }
        }
        return if (d == uncompressedLen) dst else null
    }
}
