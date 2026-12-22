package com.example

import com.example.avatar3d.AnimationPriority
import com.example.avatar3d.AnimationState
import com.example.avatar3d.ArticulatedAvatarRig
import com.example.avatar3d.AvatarAnimator
import com.example.avatar3d.Mat4
import com.example.avatar3d.ObjMeshParser
import com.example.avatar3d.RigSolver
import com.example.avatar3d.RobloxAnimationLibrary
import com.example.avatar3d.RobloxRigBuilder
import com.example.data.model.AvatarAccessoryMeta
import com.example.data.model.AvatarAssetItem
import com.example.data.model.AvatarBodyColors
import com.example.data.model.AvatarConfig
import com.example.data.model.AvatarLook
import com.example.data.model.AvatarScales
import com.example.data.model.AvatarType
import com.example.data.model.AvatarVisualAssets
import com.example.data.model.LoadedAsset3DMesh
import com.example.data.model.Vec3Data
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AvatarRigAndAnimationTest {

    @Test
    fun r6RigHasExactSixBodyPartsAndSixMotor6DJoints() {
        val look = AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6))
        val rig = RobloxRigBuilder.buildR6Rig(look)

        assertEquals(AvatarType.R6, rig.rigType)
        assertEquals(6, rig.bodyPartNames.size)
        assertEquals(ArticulatedAvatarRig.R6_PART_NAMES, rig.bodyPartNames)
        assertEquals(ArticulatedAvatarRig.R6_JOINT_NAMES, rig.jointsByName.keys)

        // Exact Roblox stud dimensions for R6
        val torso = rig.parts.getValue("Torso")
        assertEquals(2.0f, torso.sizeX, 0.001f)
        assertEquals(2.0f, torso.sizeY, 0.001f)
        assertEquals(1.0f, torso.sizeZ, 0.001f)

        val lArm = rig.parts.getValue("Left Arm")
        assertEquals(1.0f, lArm.sizeX, 0.001f)
        assertEquals(2.0f, lArm.sizeY, 0.001f)
        assertEquals(1.0f, lArm.sizeZ, 0.001f)

        val world = RigSolver.solveWorldMatrices(rig, emptyMap())
        assertTrue(world.keys.containsAll(ArticulatedAvatarRig.R6_PART_NAMES))
    }

    @Test
    fun r15RigHasExactFifteenBodyPartsAndFifteenMotor6DJointsAndHonorsScales() {
        val normalLook = AvatarLook.fromConfig(
            AvatarConfig(avatarType = AvatarType.R15, scales = AvatarScales())
        )
        val tallWideLook = AvatarLook.fromConfig(
            AvatarConfig(
                avatarType = AvatarType.R15,
                scales = AvatarScales(height = 1.15f, width = 1.15f, head = 1.25f, depth = 1.2f, proportion = 0.5f, bodyType = 0.4f),
            )
        )
        val normalRig = RobloxRigBuilder.buildR15Rig(normalLook)
        val tallRig = RobloxRigBuilder.buildR15Rig(tallWideLook)

        assertEquals(AvatarType.R15, normalRig.rigType)
        assertEquals(15, normalRig.bodyPartNames.size)
        assertEquals(ArticulatedAvatarRig.R15_PART_NAMES, normalRig.bodyPartNames)
        assertEquals(ArticulatedAvatarRig.R15_JOINT_NAMES, normalRig.jointsByName.keys)

        assertTrue(tallRig.parts.getValue("UpperTorso").sizeY > normalRig.parts.getValue("UpperTorso").sizeY)
        assertTrue(tallRig.parts.getValue("UpperTorso").sizeX > normalRig.parts.getValue("UpperTorso").sizeX)
        assertTrue(tallRig.parts.getValue("Head").sizeY > normalRig.parts.getValue("Head").sizeY)

        val world = RigSolver.solveWorldMatrices(tallRig, emptyMap())
        assertTrue(world.keys.containsAll(ArticulatedAvatarRig.R15_PART_NAMES))
    }

    @Test
    fun accessoryFollowsParentPartWhenMotor6DRotates() {
        val hat = AvatarAssetItem(
            id = 101L,
            name = "Top Hat",
            assetTypeId = 8,
            assetTypeName = "Hat",
            meta = AvatarAccessoryMeta(position = Vec3Data(0f, 0.1f, 0f)),
        )
        val wings = AvatarAssetItem(
            id = 202L,
            name = "Back Wings",
            assetTypeId = 46,
            assetTypeName = "BackAccessory",
        )
        val look = AvatarLook.fromConfig(
            AvatarConfig(
                avatarType = AvatarType.R15,
                wearingAssets = listOf(hat, wings),
            )
        )
        val rig = RobloxRigBuilder.buildR15Rig(look)
        val hatNode = rig.accessories.first { it.assetId == 101L }
        val wingsNode = rig.accessories.first { it.assetId == 202L }

        assertEquals("Head", hatNode.parentPartName)
        assertEquals("UpperTorso", wingsNode.parentPartName)

        val neutralWorld = RigSolver.solveWorldMatrices(rig, emptyMap())
        val tiltedWorld = RigSolver.solveWorldMatrices(
            rig,
            mapOf("Neck" to Mat4.fromTranslationEuler(rx = 0.6f, ry = 0.4f)),
        )

        val hatNeutralPos = RigSolver.solveAccessoryWorldMatrix(hatNode, neutralWorld)
        val hatTiltedPos = RigSolver.solveAccessoryWorldMatrix(hatNode, tiltedWorld)
        val wingsNeutralPos = RigSolver.solveAccessoryWorldMatrix(wingsNode, neutralWorld)
        val wingsTiltedPos = RigSolver.solveAccessoryWorldMatrix(wingsNode, tiltedWorld)

        // Hat must move significantly when Neck rotates
        assertTrue(abs(hatTiltedPos[14] - hatNeutralPos[14]) > 0.15f)
        // Wings (attached to UpperTorso) must stay completely unaffected by Neck rotation
        assertEquals(wingsNeutralPos[12], wingsTiltedPos[12], 0.001f)
        assertEquals(wingsNeutralPos[13], wingsTiltedPos[13], 0.001f)
        assertEquals(wingsNeutralPos[14], wingsTiltedPos[14], 0.001f)
    }

    @Test
    fun realAsset3DObjAttachesDirectlyToHeadRigAttachment() {
        val sampleHatObj = """
            v -0.5 0.0 -0.5
            v  0.5 0.0 -0.5
            v  0.5 0.5  0.5
            v -0.5 0.5  0.5
            f 1 2 3
            f 1 3 4
        """.trimIndent()
        val parsed = ObjMeshParser.parseAccessoryObj(sampleHatObj, "", emptyMap(), targetMaxDim = 1.6f, alignBottomY = true)
        assertTrue(parsed.isNotEmpty())

        val hat = AvatarAssetItem(id = 777L, name = "Real Mesh Hat", assetTypeId = 8, assetTypeName = "Hat")
        val visuals = AvatarVisualAssets(
            asset3DMeshes = mapOf(777L to LoadedAsset3DMesh(777L, sampleHatObj, "", emptyMap())),
            unavailableAssetIds = emptySet(),
        )
        val rig = RobloxRigBuilder.buildR6Rig(
            AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R6, wearingAssets = listOf(hat))),
            visualAssets = visuals,
        )
        assertTrue(rig.realMeshAssetIds.contains(777L))
        assertTrue(rig.accessories.first { it.assetId == 777L }.isRealAssetMesh)
    }

    @Test
    fun allFiveAnimationStatesExistSeparatelyForR6AndR15() {
        for (state in AnimationState.entries) {
            val r6 = RobloxAnimationLibrary.clipFor(AvatarType.R6, state)
            val r15 = RobloxAnimationLibrary.clipFor(AvatarType.R15, state)
            assertEquals(AvatarType.R6, r6.rigType)
            assertEquals(AvatarType.R15, r15.rigType)
            assertTrue("R6 $state must have keyframes", r6.keyframes.size >= 2)
            assertTrue("R15 $state must have keyframes", r15.keyframes.size >= 2)

            // Every referenced joint in clip must exist in that rig's real joint set
            val r6Joints = r6.keyframes.flatMap { it.poses.keys }.toSet()
            val r15Joints = r15.keyframes.flatMap { it.poses.keys }.toSet()
            assertTrue("R6 invalid joints in $state: $r6Joints", ArticulatedAvatarRig.R6_JOINT_NAMES.containsAll(r6Joints))
            assertTrue("R15 invalid joints in $state: $r15Joints", ArticulatedAvatarRig.R15_JOINT_NAMES.containsAll(r15Joints))
        }
    }

    @Test
    fun animatorCrossfadesStopsAndRespectsPriority() {
        val animator = AvatarAnimator(rigType = AvatarType.R15, initialState = AnimationState.IDLE)
        val idleSnap = animator.update(0.2f)
        assertEquals(AnimationState.IDLE, idleSnap.activeState)
        assertEquals(AnimationPriority.IDLE, idleSnap.activePriority)
        assertTrue(idleSnap.isPlaying)

        // Start WALK -> transitions with blendFactor < 1 initially
        animator.play(AnimationState.WALK, blendTimeSeconds = 0.25f)
        val blendSnap = animator.update(0.05f)
        assertEquals(AnimationState.WALK, blendSnap.activeState)
        assertTrue(blendSnap.blendFactor in 0.01f..0.99f)

        // Complete transition (AvatarAnimator clamps each frame dt to 0.10s max for stability)
        var fullWalkSnap = blendSnap
        repeat(3) {
            fullWalkSnap = animator.update(0.10f)
        }
        assertEquals(1.0f, fullWalkSnap.blendFactor, 0.001f)
        assertNotNull(fullWalkSnap.jointTransforms["LeftElbow"])

        // Priority check: non-forced lower-priority IDLE should not override ACTION (JUMP)
        animator.play(AnimationState.JUMP, force = true)
        val rejected = animator.play(AnimationState.IDLE, force = false)
        assertFalse(rejected)
        assertEquals(AnimationState.JUMP, animator.activeState)

        // Stop resets cleanly to neutral bind pose
        animator.stop()
        val stopped = animator.update(0.1f)
        assertFalse(stopped.isPlaying)
        assertTrue(stopped.jointTransforms.isEmpty())

        // Changing rig type switches clip cleanly
        animator.setRigType(AvatarType.R6)
        animator.play(AnimationState.RUN, force = true)
        val r6Run = animator.update(0.15f)
        assertNotNull(r6Run.jointTransforms["Left Shoulder"])
        assertNotEquals(idleSnap.rootTransform[13], r6Run.rootTransform[13])
    }

    @Test
    fun unavailableAssetsAreTrackedHonestlyInRig() {
        val rig = RobloxRigBuilder.buildR15Rig(
            AvatarLook.fromConfig(AvatarConfig(avatarType = AvatarType.R15, bodyColors = AvatarBodyColors())),
            visualAssets = AvatarVisualAssets(unavailableAssetIds = setOf(999L, 888L)),
        )
        assertEquals(setOf(999L, 888L), rig.unavailableAssetIds)
    }
}
