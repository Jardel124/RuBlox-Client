package com.example

import com.example.avatar3d.RobloxAssetXmlParser
import com.example.avatar3d.RobloxFileMeshParser
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.ParsedAccessorySpec
import com.example.data.model.ServerEndpointTarget
import com.example.data.model.Vec3Data
import com.example.data.network.RobloxServerConnector
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

class RobloxPrototypeUpgradeTest {

    @Test
    fun `xml parser extracts classic shirt, pants, tshirt and decal face IDs`() {
        val shirtXml = """
            <roblox version="4">
              <Item class="Shirt">
                <Properties>
                  <Content name="ShirtTemplate"><url>http://www.roblox.com/asset/?id=12345678</url></Content>
                </Properties>
              </Item>
            </roblox>
        """.trimIndent()
        assertEquals(12345678L, RobloxAssetXmlParser.extractClothingOrFaceImageId(shirtXml))

        val pantsXml = """
            <roblox version="4">
              <Item class="Pants">
                <Properties>
                  <Content name="PantsTemplate"><url>rbxassetid://98765432</url></Content>
                </Properties>
              </Item>
            </roblox>
        """.trimIndent()
        assertEquals(98765432L, RobloxAssetXmlParser.extractClothingOrFaceImageId(pantsXml))

        val faceXml = """
            <roblox version="4">
              <Item class="Decal">
                <Properties>
                  <Content name="Texture"><url>http://www.roblox.com/asset/?id=7074764</url></Content>
                </Properties>
              </Item>
            </roblox>
        """.trimIndent()
        assertEquals(7074764L, RobloxAssetXmlParser.extractClothingOrFaceImageId(faceXml))
    }

    @Test
    fun `xml parser extracts accessory attachment name, offset, scale, meshId and textureId`() {
        val accessoryXml = """
            <roblox version="4">
              <Item class="Accessory">
                <Properties>
                  <CoordinateFrame name="AttachmentPoint">
                    <X>0.15</X><Y>-0.25</Y><Z>0.05</Z>
                  </CoordinateFrame>
                </Properties>
                <Item class="Part">
                  <Item class="SpecialMesh">
                    <Properties>
                      <Content name="MeshId"><url>rbxassetid://44556677</url></Content>
                      <Content name="TextureId"><url>rbxassetid://77665544</url></Content>
                      <Vector3 name="Scale"><X>1.1</X><Y>1.0</Y><Z>0.9</Z></Vector3>
                    </Properties>
                  </Item>
                  <Item class="Attachment">
                    <Properties><string name="Name">RightShoulderAttachment</string></Properties>
                  </Item>
                </Item>
              </Item>
            </roblox>
        """.trimIndent()

        val spec = RobloxAssetXmlParser.parseAccessorySpec(999L, accessoryXml)
        assertEquals("RightShoulderAttachment", spec.attachmentName)
        assertEquals(0.15f, spec.attachmentPos.x, 0.001f)
        assertEquals(-0.25f, spec.attachmentPos.y, 0.001f)
        assertEquals(0.05f, spec.attachmentPos.z, 0.001f)
        assertEquals(1.1f, spec.meshScale.x, 0.001f)
        assertEquals(44556677L, spec.meshId)
        assertEquals(77665544L, spec.textureId)
    }

    @Test
    fun `binary Roblox FileMesh v2 parses into normalized groups and OBJ string`() {
        val headerLine = "version 2.00\n".toByteArray(Charsets.US_ASCII)
        val payloadSize = 12 + (3 * 36) + (1 * 12)
        val buf = ByteBuffer.allocate(headerLine.size + payloadSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(headerLine)
        // FileMeshHeader v2: cbSize=12, cbVertices=36, cbFaces=12, numVerts=3, numFaces=1
        buf.putShort(12)
        buf.put(36.toByte())
        buf.put(12.toByte())
        buf.putInt(3)
        buf.putInt(1)

        fun writeVertex(x: Float, y: Float, z: Float, u: Float, v: Float) {
            buf.putFloat(x); buf.putFloat(y); buf.putFloat(z)
            buf.putFloat(0f); buf.putFloat(0f); buf.putFloat(1f)
            buf.putFloat(u); buf.putFloat(v); buf.putFloat(0f) // tx, ty, tz+tu/tv packed cleanly in 36B
        }
        writeVertex(0f, 0f, 0f, 0f, 0f)
        writeVertex(2f, 0f, 0f, 1f, 0f)
        writeVertex(0f, 2f, 0f, 0f, 1f)
        // 1 face
        buf.putInt(0); buf.putInt(1); buf.putInt(2)

        val bytes = buf.array()
        assertTrue(RobloxFileMeshParser.isRobloxFileMesh(bytes))
        val groups = RobloxFileMeshParser.parseToNormalizedGroups(bytes, materialName = "hat", targetMaxDim = 1.5f)
        assertEquals(1, groups.size)
        assertEquals(3, groups[0].vertexCount)
        groups[0].vertices.forEach { assertTrue(it.isFinite()) }

        val obj = RobloxFileMeshParser.toObjString(bytes)
        assertNotNull(obj)
        assertTrue(obj!!.contains("f 1/1/1 2/2/2 3/3/3"))
    }

    @Test
    fun `R6 and R15 rigs apply 585x559 UV coordinates and XML accessory attachment names`() {
        val accessory = AvatarAssetItem(
            id = 5555L,
            name = "Shoulder Pauldron",
            assetTypeId = 44, // Shoulder Accessory
            assetTypeName = "ShoulderAccessory",
            isEquipped = true,
        )
        val visuals = AvatarVisualAssets(
            shirtTexturePath = "/tmp/fake_shirt.png",
            pantsTexturePath = "/tmp/fake_pants.png",
            accessorySpecs = mapOf(
                5555L to ParsedAccessorySpec(
                    assetId = 5555L,
                    attachmentName = "RightShoulderAttachment",
                    attachmentPos = Vec3Data(0.2f, -0.1f, 0.05f),
                )
            ),
        )

        val r6Rig = RobloxRigBuilder.buildR6Rig(
            AvatarConfig(avatarType = AvatarType.R6, wearingAssets = listOf(accessory)).toAvatarLook(),
            visuals,
        )
        val torsoGroup = r6Rig.parts["Torso"]!!.localGroups.first()
        assertEquals(RobloxRigBuilder.COMPOSITE_TORSO_KEY, torsoGroup.material.textureHash)
        // Check UVs are genuinely non-zero within [0, 1]
        var hasNonZeroUv = false
        var idx = 6
        while (idx + 1 < torsoGroup.vertices.size) {
            val u = torsoGroup.vertices[idx]
            val v = torsoGroup.vertices[idx + 1]
            assertTrue("UV out of range: ($u, $v)", u in 0f..1f && v in 0f..1f)
            if (u > 0.05f || v > 0.05f) hasNonZeroUv = true
            idx += 8
        }
        assertTrue(hasNonZeroUv)

        val r15Rig = RobloxRigBuilder.buildR15Rig(
            AvatarConfig(avatarType = AvatarType.R15, wearingAssets = listOf(accessory)).toAvatarLook(),
            visuals,
        )
        assertEquals(RobloxRigBuilder.COMPOSITE_LEFT_ARM_KEY, r15Rig.parts["LeftUpperArm"]!!.localGroups.first().material.textureHash)
        assertEquals(RobloxRigBuilder.COMPOSITE_RIGHT_LEG_KEY, r15Rig.parts["RightLowerLeg"]!!.localGroups.first().material.textureHash)
        val attached = r15Rig.accessories.first { it.assetId == 5555L }
        assertEquals("RightUpperArm", attached.parentPartName)
        assertEquals("RightShoulderAttachment", attached.attachmentName)
    }

    @Test
    fun `RakNet UDP ping packet matches specification and succeeds against loopback socket`() = runBlocking {
        val ping = RobloxServerConnector.buildUnconnectedPingPacket(123456L, 987654L)
        assertEquals(33, ping.size)
        assertEquals(0x01.toByte(), ping[0])
        assertArrayEquals(RobloxServerConnector.RAKNET_OFFLINE_MAGIC, ping.copyOfRange(9, 25))

        val serverSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread {
            try {
                serverSocket.soTimeout = 2000
                val buf = ByteArray(2048)
                val pkt = DatagramPacket(buf, buf.size)
                serverSocket.receive(pkt)
                // Reply with ID_UNCONNECTED_PONG (0x1C)
                val pong = ByteArray(40)
                pong[0] = 0x1C.toByte()
                serverSocket.send(DatagramPacket(pong, pong.size, pkt.address, pkt.port))
            } catch (_: Exception) {
            } finally {
                serverSocket.close()
            }
        }

        val probeResult = RobloxServerConnector.probeServerUdp(
            ServerEndpointTarget(address = "127.0.0.1", port = port, isUdmuxProxy = false),
            timeoutMs = 1200,
        )
        serverThread.join(1500)

        assertTrue(probeResult.pongReceived)
        assertNotNull(probeResult.rttMs)
        assertTrue(probeResult.summary.contains("127.0.0.1:$port"))
    }
}
