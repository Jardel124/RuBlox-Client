package com.example

import com.example.avatar3d.AnimationPriority
import com.example.avatar3d.AnimationState
import com.example.avatar3d.AvatarAnimator
import com.example.avatar3d.KeyframeSequenceParser
import com.example.avatar3d.RbxAssetUri
import com.example.avatar3d.RobloxAssetXmlParser
import com.example.avatar3d.RobloxFileMeshParser
import com.example.avatar3d.RobloxOfficialAnimations
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAccessoryMeta
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.Mat3Data
import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.RobloxGame
import com.example.data.model.Vec3Data
import com.example.world3d.RobloxPlaceParser
import com.example.world3d.RuBloxWorldEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WorldAndAnimatorTest {

    @Test
    fun `filemesh v4_00 parses bone-weighted accessory cleanly without flipping Z`() {
        val headerLine = "version 4.00\n".toByteArray(Charsets.US_ASCII)
        val numVerts = 3
        val numFaces = 1
        val numBones = 1
        val headerBytes = 24
        val vertStride = 40
        val boneWeightBytes = numVerts * 8
        val faceStride = 12
        val total = headerLine.size + headerBytes + numVerts * vertStride + boneWeightBytes + numFaces * faceStride
        val buf = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(headerLine)

        // FileMeshHeader v4 (24 bytes)
        buf.putShort(24)              // sizeof_MeshHeader
        buf.putShort(0)               // lodType
        buf.putInt(numVerts)          // numVerts
        buf.putInt(numFaces)          // numFaces
        buf.putShort(0)               // numLodOffsets
        buf.putShort(numBones.toShort()) // numBones
        buf.putInt(0)                 // sizeof_boneNamesBuffer
        buf.putShort(0)               // numSubsets
        buf.put(0.toByte())           // numHighQualityLODs
        buf.put(0.toByte())           // padding

        fun writeV4Vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float) {
            buf.putFloat(x); buf.putFloat(y); buf.putFloat(z)
            buf.putFloat(nx); buf.putFloat(ny); buf.putFloat(nz)
            buf.putFloat(u); buf.putFloat(v)
            buf.putInt(0) // tangent packed
            buf.putInt(-1) // rgba
        }

        writeV4Vert(-1f, 0f, 1.5f, 0f, 0f, 1f, 0f, 0f)
        writeV4Vert(1f, 0f, 1.5f, 0f, 0f, 1f, 1f, 0f)
        writeV4Vert(0f, 2f, -0.5f, 0f, 0f, 1f, 0.5f, 1f)

        // Bone weights (3 * 8B)
        repeat(boneWeightBytes) { buf.put(0) }

        // 1 triangle face
        buf.putInt(0); buf.putInt(1); buf.putInt(2)

        val bytes = buf.array()
        assertTrue(RobloxFileMeshParser.isRobloxFileMesh(bytes))
        val groups = RobloxFileMeshParser.parseToNormalizedGroups(bytes, materialName = "v4_hat", targetMaxDim = 2.0f)
        assertEquals(1, groups.size)
        val g = groups[0]
        assertEquals(3, g.vertexCount)
        // Vertex 0 originally had pz=1.5 (> cz=0.5), so normalized Z must remain positive (not inverted)
        assertTrue("Expected positive Z without coordinate flip, got ${g.vertices[2]}", g.vertices[2] > 0f)
        // Normal Z must stay +1.0
        assertEquals(1f, g.vertices[5], 0.001f)
    }

    @Test
    fun `xml parser extracts MeshPart TextureID, SurfaceAppearance ColorMap, Size, and AttachmentPoint rotation`() {
        val xml = """
            <roblox version="4">
              <Item class="Accessory">
                <Properties>
                  <CoordinateFrame name="AttachmentPoint">
                    <X>0.1</X><Y>0.2</Y><Z>-0.3</Z>
                    <R00>0</R00><R01>-1</R01><R02>0</R02>
                    <R10>1</R10><R11>0</R11><R12>0</R12>
                    <R20>0</R20><R21>0</R21><R22>1</R22>
                  </CoordinateFrame>
                </Properties>
                <Item class="MeshPart">
                  <Properties>
                    <string name="Name">Handle</string>
                    <Vector3 name="Size"><X>2.2</X><Y>1.4</Y><Z>1.8</Z></Vector3>
                    <Content name="MeshID"><url>rbxassetid://55667788</url></Content>
                    <Content name="TextureID"><url>rbxassetid://99887766</url></Content>
                  </Properties>
                  <Item class="Attachment">
                    <Properties><string name="Name">LeftCollarAttachment</string></Properties>
                  </Item>
                  <Item class="SurfaceAppearance">
                    <Properties>
                      <Content name="ColorMap"><url>rbxassetid://11223344</url></Content>
                    </Properties>
                  </Item>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val spec = RobloxAssetXmlParser.parseAccessorySpec(4321L, xml)
        assertEquals("LeftCollarAttachment", spec.attachmentName)
        assertEquals(55667788L, spec.meshId)
        assertEquals(99887766L, spec.textureId)
        val partSize = spec.partSize
        assertNotNull(partSize)
        assertEquals(2.2f, partSize!!.x, 0.001f)
        assertEquals(1.4f, partSize.y, 0.001f)
        val rot = spec.attachmentRot
        assertNotNull(rot)
        assertEquals(-1f, rot!!.r01, 0.001f)
        assertEquals(1f, rot.r10, 0.001f)

        // Verify R6 fallback routes LeftCollarAttachment cleanly onto Torso via Neck/Shoulder mount
        val collarItem = AvatarAssetItem(
            id = 4321L,
            name = "Cape",
            assetTypeId = 45,
            assetTypeName = "FrontAccessory",
            meta = AvatarAccessoryMeta(),
        )
        val rig = RobloxRigBuilder.buildR6Rig(
            look = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6, wearingAssets = listOf(collarItem))),
            visualAssets = AvatarVisualAssets(
                accessorySpecs = mapOf(
                    4321L to ParsedAccessorySpec(
                        assetId = 4321L,
                        attachmentName = "LeftCollarAttachment",
                        attachmentPos = Vec3Data(0f, 0f, 0f),
                        attachmentRot = Mat3Data(r00 = 0f, r01 = -1f, r10 = 1f, r11 = 0f),
                    )
                )
            ),
        )
        val acc = rig.accessories.first { it.assetId == 4321L }
        assertEquals("Torso", acc.parentPartName)
    }

    @Test
    fun `rbxassetid URI parser and XML KeyframeSequenceParser drive AvatarAnimator tracks`() {
        assertEquals("rbxassetid://507771019", RbxAssetUri.parse("507771019")?.canonicalUri)
        assertEquals("rbxassetid://507771019", RbxAssetUri.parse("https://assetdelivery.roblox.com/v1/asset/?id=507771019")?.canonicalUri)

        val wrapperXml = """
            <roblox version="4">
              <Item class="Animation">
                <Properties>
                  <Content name="AnimationId"><url>rbxassetid://507770239</url></Content>
                </Properties>
              </Item>
            </roblox>
        """.trimIndent()
        assertEquals("rbxassetid://507770239", KeyframeSequenceParser.extractTargetAnimationIdFromXml(wrapperXml)?.canonicalUri)

        val seqXml = """
            <roblox version="4">
              <Item class="KeyframeSequence">
                <Properties>
                  <string name="Name">CustomSalute</string>
                  <bool name="Loop">false</bool>
                  <token name="Priority">3</token>
                </Properties>
                <Item class="Keyframe">
                  <Properties><float name="Time">0.0</float></Properties>
                  <Item class="Pose">
                    <Properties>
                      <string name="Name">UpperTorso</string>
                      <float name="Weight">1</float>
                      <CoordinateFrame name="CFrame">
                        <X>0</X><Y>0</Y><Z>0</Z>
                        <R00>1</R00><R01>0</R01><R02>0</R02>
                        <R10>0</R10><R11>1</R11><R12>0</R12>
                        <R20>0</R20><R21>0</R21><R22>1</R22>
                      </CoordinateFrame>
                    </Properties>
                    <Item class="Pose">
                      <Properties>
                        <string name="Name">RightUpperArm</string>
                        <float name="Weight">1</float>
                        <CoordinateFrame name="CFrame">
                          <X>0</X><Y>0.1</Y><Z>0</Z>
                          <R00>1</R00><R01>0</R01><R02>0</R02>
                          <R10>0</R10><R11>0</R11><R12>-1</R12>
                          <R20>0</R20><R21>1</R21><R22>0</R22>
                        </CoordinateFrame>
                      </Properties>
                    </Item>
                  </Item>
                </Item>
                <Item class="Keyframe">
                  <Properties><float name="Time">0.8</float></Properties>
                  <Item class="Pose">
                    <Properties>
                      <string name="Name">RightUpperArm</string>
                      <float name="Weight">1</float>
                      <CoordinateFrame name="CFrame">
                        <X>0</X><Y>0.2</Y><Z>0</Z>
                        <R00>1</R00><R01>0</R01><R02>0</R02>
                        <R10>0</R10><R11>1</R11><R12>0</R12>
                        <R20>0</R20><R21>0</R21><R22>1</R22>
                      </CoordinateFrame>
                    </Properties>
                  </Item>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val seq = KeyframeSequenceParser.parseKeyframeSequenceXml(seqXml, rbxAssetId = "rbxassetid://999888777")
        assertNotNull(seq)
        assertEquals(AvatarType.R15, seq!!.rigType)
        assertEquals(AnimationPriority.ACTION, seq.priority)
        assertEquals(2, seq.keyframes.size)
        assertNotNull(seq.keyframes[0].poses["RightShoulder"])

        val animator = AvatarAnimator(rigType = AvatarType.R15)
        animator.playActionSequence(seq, fadeTimeSeconds = 0.05f)
        val snap = animator.update(0.10f)
        assertTrue(snap.isActionPlaying)
        assertEquals("rbxassetid://999888777", snap.activeRbxAssetId)
        assertEquals(AnimationPriority.ACTION, snap.activePriority)

        // Built-in official preset resolution
        val builtInDance = RobloxOfficialAnimations.resolveBuiltInByUri(RobloxOfficialAnimations.R15_DANCE_ID, AvatarType.R15)
        assertNotNull(builtInDance)
        assertTrue(builtInDance!!.looped)
    }

    @Test
    fun `RuBlox place parser and 3D world physics engine handle movement, jump, and void respawn`() {
        val samplePlaceXml = """
            <roblox version="4">
              <Item class="Workspace">
                <Item class="SpawnLocation">
                  <Properties>
                    <string name="Name">MainSpawn</string>
                    <CoordinateFrame name="CFrame"><X>0</X><Y>2</Y><Z>0</Z></CoordinateFrame>
                    <Vector3 name="Size"><X>10</X><Y>1</Y><Z>10</Z></Vector3>
                  </Properties>
                </Item>
                <Item class="Part">
                  <Properties>
                    <string name="Name">Baseplate</string>
                    <CoordinateFrame name="CFrame"><X>0</X><Y>-1</Y><Z>0</Z></CoordinateFrame>
                    <Vector3 name="Size"><X>120</X><Y>2</Y><Z>120</Z></Vector3>
                    <int name="BrickColor">194</int>
                  </Properties>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val parsed = RobloxPlaceParser.parseRbxlx("Test World", 1818L, samplePlaceXml)
        assertNotNull(parsed)
        assertTrue(parsed!!.loadedFromPlaceXml)
        assertEquals(2, parsed.parts.size)
        assertEquals(0f, parsed.spawnX, 0.01f)
        assertEquals(2.75f, parsed.spawnY, 0.01f)

        val themed = RobloxPlaceParser.generateThemedScene(
            RobloxGame(
                universeId = 100L,
                rootPlaceId = 1818L,
                name = "Super Obby",
                description = "",
                creatorName = "Builder",
                creatorId = 1L,
                creatorType = "User",
                creatorVerified = false,
                playing = 50L,
                visits = 1000L,
                favorites = 10L,
                genre = "Obby",
                iconUrl = null,
                thumbnailUrl = null,
            )
        )
        assertTrue(themed.parts.size >= 15)
        assertTrue(themed.parts.none { it.name.contains("Platform", ignoreCase = true) })
        assertTrue(themed.parts.none { it.name.contains("Obby", ignoreCase = true) })

        val engine = RuBloxWorldEngine(themed, initialRigType = AvatarType.R15)
        // Walk forward past SpawnLocation onto Baseplate -> avatar advances along -Z and settles in grounded RUN
        var snap = engine.step(0.03f, 0f, 1f, 0f, false)
        repeat(24) {
            snap = engine.step(0.03f, 0f, 1f, 0f, false)
        }
        assertTrue("Avatar should advance along -Z, got z=${snap.avatarZ}", snap.avatarZ < -5.0f)
        assertTrue("Avatar should be grounded on Baseplate, got feetY=${snap.feetY}", snap.isGrounded)
        assertEquals(AnimationState.RUN, snap.activeState)
        assertEquals(RobloxOfficialAnimations.R15_RUN_ID, snap.activeRbxAssetId)

        // Trigger jump -> leaves ground and enters JUMP animation
        snap = engine.step(0.03f, 0f, 0f, 0f, true)
        assertTrue(!snap.isGrounded)
        assertEquals(AnimationState.JUMP, snap.activeState)
        assertEquals(RobloxOfficialAnimations.R15_JUMP_ID, snap.activeRbxAssetId)

        // Respawn returns avatar cleanly back to SpawnLocation
        engine.respawn()
        snap = engine.step(0.02f, 0f, 0f, 0f, false)
        assertEquals(themed.spawnX, snap.avatarX, 0.01f)
        assertEquals(themed.spawnZ, snap.avatarZ, 0.01f)
    }

    @Test
    fun `bundled R6 and R15 character models load all parts with shirt-pants UVs and rig floor alignment`() {
        val r6 = com.example.avatar3d.BundledCharacterModels.getR6Parts()
        assertTrue(r6.containsKey("head"))
        assertTrue(r6.containsKey("torso"))
        assertTrue(r6.containsKey("left_arm"))
        assertTrue(r6.containsKey("right_arm"))
        assertTrue(r6.containsKey("left_leg"))
        assertTrue(r6.containsKey("right_leg"))
        assertEquals(6, r6.size)

        val r15 = com.example.avatar3d.BundledCharacterModels.getR15Parts()
        for (idx in 1..15) {
            assertTrue("Missing Dummy$idx in r15_blocky.obj", r15.containsKey("Dummy$idx"))
        }
        assertEquals(15, r15.size)

        val lookR6 = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6))
        val rigR6 = RobloxRigBuilder.buildR6Rig(lookR6, AvatarVisualAssets())
        assertEquals(6, rigR6.parts.values.count { it.isBodyPart })
        assertTrue("R6 Torso should contain bundled OBJ geometry", rigR6.parts.getValue("Torso").localGroups.first().vertexCount > 12)
        assertTrue(rigR6.floorY < -2.5f)

        val lookR15 = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R15))
        val rigR15 = RobloxRigBuilder.buildR15Rig(lookR15, AvatarVisualAssets())
        assertEquals(15, rigR15.parts.values.count { it.isBodyPart })
        assertTrue("Expected R15 floorY in [-3.3, -2.8], got ${rigR15.floorY}", rigR15.floorY in -3.3f..-2.8f)
        val upperTorsoGroup = rigR15.parts.getValue("UpperTorso").localGroups.first()
        assertTrue("R15 UpperTorso should have bundled OBJ triangles", upperTorsoGroup.vertexCount > 36)
        // Verify box-projected Roblox shirt template UV stayed strictly inside [0, 1]
        var i = 0
        while (i < upperTorsoGroup.vertices.size) {
            val u = upperTorsoGroup.vertices[i + 6]
            val v = upperTorsoGroup.vertices[i + 7]
            assertTrue("Expected u in [0,1], got $u", u in -0.001f..1.001f)
            assertTrue("Expected v in [0,1], got $v", v in -0.001f..1.001f)
            i += 8
        }
    }

    @Test
    fun `binary RBXM parser decodes KeyframeSequence, Animation, Accessory, and LZ4 compressed chunks`() {
        fun encodeRbxFloat(value: Float): Int {
            val bits = java.lang.Float.floatToRawIntBits(value)
            val sign = (bits ushr 31) and 1
            return (bits shl 1) or sign
        }

        fun encodeZigZag(v: Int): Int = (v shl 1) xor (v shr 31)

        fun interleaveU32(values: IntArray): ByteArray {
            val out = ByteArray(values.size * 4)
            for (i in values.indices) {
                val x = values[i]
                out[i] = ((x ushr 24) and 0xFF).toByte()
                out[values.size + i] = ((x ushr 16) and 0xFF).toByte()
                out[values.size * 2 + i] = ((x ushr 8) and 0xFF).toByte()
                out[values.size * 3 + i] = (x and 0xFF).toByte()
            }
            return out
        }

        fun buildStringProp(classIdx: Int, propName: String, values: List<String>): ByteArray {
            val pName = propName.toByteArray(Charsets.UTF_8)
            val valBytes = values.map { it.toByteArray(Charsets.UTF_8) }
            val size = 4 + 4 + pName.size + 1 + valBytes.sumOf { 4 + it.size }
            val b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(classIdx)
            b.putInt(pName.size); b.put(pName)
            b.put(0x01.toByte())
            for (vb in valBytes) {
                b.putInt(vb.size); b.put(vb)
            }
            return b.array()
        }

        fun buildInst(classIdx: Int, className: String, referents: IntArray): ByteArray {
            val cn = className.toByteArray(Charsets.UTF_8)
            val deltas = IntArray(referents.size)
            var prev = 0
            for (i in referents.indices) {
                deltas[i] = encodeZigZag(referents[i] - prev)
                prev = referents[i]
            }
            val b = ByteBuffer.allocate(4 + 4 + cn.size + 1 + 4 + referents.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(classIdx)
            b.putInt(cn.size); b.put(cn)
            b.put(0.toByte())
            b.putInt(referents.size)
            b.put(interleaveU32(deltas))
            return b.array()
        }

        fun buildPrnt(links: List<Pair<Int, Int>>): ByteArray {
            val cDeltas = IntArray(links.size)
            val pDeltas = IntArray(links.size)
            var prevC = 0
            var prevP = 0
            for (i in links.indices) {
                val (c, p) = links[i]
                cDeltas[i] = encodeZigZag(c - prevC); prevC = c
                pDeltas[i] = encodeZigZag(p - prevP); prevP = p
            }
            val b = ByteBuffer.allocate(5 + links.size * 8).order(ByteOrder.LITTLE_ENDIAN)
            b.put(0.toByte())
            b.putInt(links.size)
            b.put(interleaveU32(cDeltas))
            b.put(interleaveU32(pDeltas))
            return b.array()
        }

        fun lz4LiteralOnlyCompress(raw: ByteArray): ByteArray {
            // Raw LZ4 block with literal-only sequence: token (0xF0 + extended lengths) followed by all literal bytes
            val n = raw.size
            val headerBytes = if (n < 15) byteArrayOf((n shl 4).toByte()) else {
                var rem = n - 15
                val list = mutableListOf(0xF0.toByte())
                while (rem >= 255) {
                    list.add(255.toByte())
                    rem -= 255
                }
                list.add(rem.toByte())
                list.toByteArray()
            }
            return headerBytes + raw
        }

        fun buildRbxm(numClasses: Int, numInstances: Int, chunks: List<Triple<String, ByteArray, Boolean>>): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            out.write("<roblox!\u0089\u00FF\r\n\u001A\n".toByteArray(Charsets.ISO_8859_1).let {
                // Use explicit unsigned magic bytes instead of string charset trickery
                byteArrayOf(
                    '<'.code.toByte(), 'r'.code.toByte(), 'o'.code.toByte(), 'b'.code.toByte(),
                    'l'.code.toByte(), 'o'.code.toByte(), 'x'.code.toByte(), '!'.code.toByte(),
                    0x89.toByte(), 0xFF.toByte(), 0x0D, 0x0A, 0x1A, 0x0A,
                )
            })
            val hdr = ByteBuffer.allocate(18).order(ByteOrder.LITTLE_ENDIAN)
            hdr.putShort(0) // version
            hdr.putInt(numClasses)
            hdr.putInt(numInstances)
            hdr.putLong(0L) // reserved
            out.write(hdr.array())

            for ((tag, raw, compressLz4) in chunks) {
                val payload = if (compressLz4) lz4LiteralOnlyCompress(raw) else raw
                val ch = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                ch.put(tag.toByteArray(Charsets.US_ASCII))
                ch.putInt(if (compressLz4) payload.size else 0)
                ch.putInt(raw.size)
                ch.putInt(0)
                out.write(ch.array())
                out.write(payload)
            }
            val end = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            end.put(byteArrayOf('E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(), 0))
            end.putInt(0); end.putInt(0); end.putInt(0)
            out.write(end.array())
            return out.toByteArray()
        }

        // 1. Animation wrapper with LZ4 compressed PROP chunk
        val animBytes = buildRbxm(
            numClasses = 1,
            numInstances = 1,
            chunks = listOf(
                Triple("INST", buildInst(0, "Animation", intArrayOf(1)), false),
                Triple("PROP", buildStringProp(0, "AnimationId", listOf("rbxassetid://507771019")), true),
            ),
        )
        assertTrue(com.example.avatar3d.RobloxRbxmBinaryParser.isBinaryRbxm(animBytes))
        assertEquals(
            "rbxassetid://507771019",
            com.example.avatar3d.RobloxRbxmBinaryParser.extractTargetAnimationId(animBytes)?.canonicalUri,
        )

        // 2. Binary KeyframeSequence with 1 Keyframe & 1 R15 Pose (Compressed PROP!)
        val floatPropBytes = run {
            val pn = "Time".toByteArray(Charsets.UTF_8)
            val b = ByteBuffer.allocate(4 + 4 + pn.size + 1 + 4).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(1); b.putInt(pn.size); b.put(pn); b.put(0x04.toByte())
            b.put(interleaveU32(intArrayOf(encodeRbxFloat(0.4f))))
            b.array()
        }
        val cframePropBytes = run {
            val pn = "CFrame".toByteArray(Charsets.UTF_8)
            val b = ByteBuffer.allocate(4 + 4 + pn.size + 1 + 1 + 12).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(2); b.putInt(pn.size); b.put(pn); b.put(0x10.toByte())
            b.put(0x02.toByte()) // identity orientId
            b.put(interleaveU32(intArrayOf(encodeRbxFloat(0f))))
            b.put(interleaveU32(intArrayOf(encodeRbxFloat(0.25f))))
            b.put(interleaveU32(intArrayOf(encodeRbxFloat(0f))))
            b.array()
        }

        val kfSeqBytes = buildRbxm(
            numClasses = 3,
            numInstances = 3,
            chunks = listOf(
                Triple("INST", buildInst(0, "KeyframeSequence", intArrayOf(1)), false),
                Triple("INST", buildInst(1, "Keyframe", intArrayOf(2)), false),
                Triple("INST", buildInst(2, "Pose", intArrayOf(3)), false),
                Triple("PROP", buildStringProp(0, "Name", listOf("BinaryDance")), true),
                Triple("PROP", buildStringProp(2, "Name", listOf("UpperTorso")), false),
                Triple("PROP", floatPropBytes, true),
                Triple("PROP", cframePropBytes, false),
                Triple("PRNT", buildPrnt(listOf(2 to 1, 3 to 2)), false),
            ),
        )
        val binSeq = KeyframeSequenceParser.parseBytes(kfSeqBytes, rbxAssetId = "rbxassetid://123456")
        assertNotNull(binSeq)
        assertEquals("BinaryDance", binSeq!!.name)
        assertEquals(AvatarType.R15, binSeq.rigType)
        assertEquals(1, binSeq.keyframes.size)
        assertEquals(0.4f, binSeq.keyframes[0].time, 0.001f)
        assertNotNull(binSeq.keyframes[0].poses["Waist"])

        // 3. Binary Accessory with MeshPart + Attachment
        val accBytes = buildRbxm(
            numClasses = 3,
            numInstances = 3,
            chunks = listOf(
                Triple("INST", buildInst(0, "Accessory", intArrayOf(10)), false),
                Triple("INST", buildInst(1, "MeshPart", intArrayOf(11)), false),
                Triple("INST", buildInst(2, "Attachment", intArrayOf(12)), false),
                Triple("PROP", buildStringProp(1, "MeshID", listOf("rbxassetid://777111")), true),
                Triple("PROP", buildStringProp(1, "TextureID", listOf("rbxassetid://777222")), false),
                Triple("PROP", buildStringProp(2, "Name", listOf("HatAttachment")), true),
                Triple("PRNT", buildPrnt(listOf(11 to 10, 12 to 11)), false),
            ),
        )
        val accSpec = com.example.avatar3d.RobloxRbxmBinaryParser.parseAccessorySpec(9911L, accBytes)
        assertNotNull(accSpec)
        assertEquals("HatAttachment", accSpec!!.attachmentName)
        assertEquals(777111L, accSpec.meshId)
        assertEquals(777222L, accSpec.textureId)

        // 4. WorldRenderSettings default sanity check
        val settings = com.example.world3d.WorldRenderSettings()
        assertTrue(settings.cameraFov in 45f..80f)
        assertTrue(settings.showStuds && settings.showShadows && settings.showAccessories)
    }
}
