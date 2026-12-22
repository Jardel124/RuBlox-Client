package com.example.world3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.avatar3d.ArticulatedAvatarRig
import com.example.avatar3d.AttachedAccessoryNode
import com.example.avatar3d.Mat4
import com.example.avatar3d.MeshGroup
import com.example.avatar3d.ParsedAvatarModel
import com.example.avatar3d.RbxKeyframeSequence
import com.example.avatar3d.RigSolver
import com.example.avatar3d.RobloxRigBuilder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private class WorldGpuGroup(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val alpha: Float,
    val textureId: Int,
    val isShadow: Boolean,
    val isDoubleSided: Boolean,
)

private class WorldGpuPartNode(
    val partName: String,
    val groups: List<WorldGpuGroup>,
)

private class WorldGpuAccessoryNode(
    val accessory: AttachedAccessoryNode,
    val groups: List<WorldGpuGroup>,
)

private class WorldGpuBlock(
    val part: WorldPart,
    val modelMatrix: FloatArray,
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val alpha: Float,
    val textureId: Int,
)

/**
 * Hardware-accelerated OpenGL ES 2.0 3D Game World Renderer built specifically for RuBlox.
 * Renders:
 * - Sky horizon & atmospheric studio lighting
 * - Classic Roblox plastic studded [WorldPart]s & `.rbxlx` geometry
 * - Real-time articulated R6/R15 avatar with accessories, composite clothing/face, and dynamic contact shadow
 */
class RuBloxWorldRenderer(
    initialScene: WorldSceneData,
    initialAvatar: ParsedAvatarModel,
) : GLSurfaceView.Renderer {

    @Volatile var inputMoveX: Float = 0f
    @Volatile var inputMoveY: Float = 0f
    @Volatile var cameraYawDeg: Float = 180f
    @Volatile var cameraPitchDeg: Float = 18f
    @Volatile var cameraDistance: Float = 15.5f
    @Volatile var onHudUpdate: ((stateLabel: String, activeAnimId: String?, grounded: Boolean) -> Unit)? = null

    private val jumpRequested = AtomicBoolean(false)
    private val respawnRequested = AtomicBoolean(false)
    private val pendingScene = AtomicReference<WorldSceneData?>(initialScene)
    private val pendingModel = AtomicReference<ParsedAvatarModel?>(initialAvatar)
    private val pendingEmote = AtomicReference<Pair<Int, RbxKeyframeSequence?>?>(null)

    private val engine = RuBloxWorldEngine(
        initialScene = initialScene,
        initialRigType = initialAvatar.articulatedRig?.rigType ?: com.example.data.model.AvatarType.R15,
        initialRigFloorY = initialAvatar.articulatedRig?.floorY ?: -3.02f,
    )

    private var activeScene: WorldSceneData = initialScene
    private var activeModel: ParsedAvatarModel? = null
    private var activeRig: ArticulatedAvatarRig? = null
    private var gpuRigParts = mutableListOf<WorldGpuPartNode>()
    private var gpuAccessories = mutableListOf<WorldGpuAccessoryNode>()
    private var gpuShadowDisc: WorldGpuGroup? = null
    private val gpuWorldBlocks = mutableListOf<WorldGpuBlock>()

    private val avatarTextureIds = mutableListOf<Int>()
    private var studTextureId = 0

    private var program = 0
    private var aPos = 0
    private var aNormal = 0
    private var aUv = 0
    private var uMvp = 0
    private var uModel = 0
    private var uBaseColor = 0
    private var uAlpha = 0
    private var uUseTexture = 0
    private var uTexture = 0
    private var uUnlit = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val worldAvatarMatrix = FloatArray(16)
    private val finalModelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val shadowMatrix = FloatArray(16)

    private var lastFrameMs = 0L
    private var lastHudReportMs = 0L

    fun requestJump() {
        jumpRequested.set(true)
    }

    fun requestRespawn() {
        respawnRequested.set(true)
    }

    fun submitScene(scene: WorldSceneData) {
        pendingScene.set(scene)
    }

    fun submitAvatarModel(model: ParsedAvatarModel) {
        pendingModel.set(model)
    }

    fun triggerEmote(seq: RbxKeyframeSequence?, token: Int) {
        pendingEmote.set(token to seq)
    }

    fun releaseResources() {
        if (avatarTextureIds.isNotEmpty()) {
            val ids = avatarTextureIds.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            avatarTextureIds.clear()
        }
        if (studTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(studTextureId), 0)
            studTextureId = 0
        }
        gpuRigParts.clear()
        gpuAccessories.clear()
        gpuWorldBlocks.clear()
        gpuShadowDisc = null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vShader)
            GLES20.glAttachShader(prog, fShader)
            GLES20.glLinkProgram(prog)
        }
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)

        aPos = GLES20.glGetAttribLocation(program, "aPosition")
        aNormal = GLES20.glGetAttribLocation(program, "aNormal")
        aUv = GLES20.glGetAttribLocation(program, "aTexCoord")
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uModel = GLES20.glGetUniformLocation(program, "uModel")
        uBaseColor = GLES20.glGetUniformLocation(program, "uBaseColor")
        uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
        uUseTexture = GLES20.glGetUniformLocation(program, "uUseTexture")
        uTexture = GLES20.glGetUniformLocation(program, "uTexture")
        uUnlit = GLES20.glGetUniformLocation(program, "uUnlit")

        studTextureId = uploadStudTexture()
        lastFrameMs = System.currentTimeMillis()
        pendingScene.compareAndSet(null, activeScene)
        activeModel?.let { pendingModel.compareAndSet(null, it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 0.4f, 340f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        lastFrameMs = now

        pendingScene.getAndSet(null)?.let { newScene ->
            activeScene = newScene
            engine.setScene(newScene)
            rebuildWorldBlocks(newScene)
        }
        pendingModel.getAndSet(null)?.let { newModel ->
            uploadAvatarToGpu(newModel)
            newModel.articulatedRig?.let { engine.setRig(it.rigType, it.floorY) }
        }
        pendingEmote.getAndSet(null)?.let { (_, seq) ->
            if (seq != null) engine.playEmote(seq) else engine.stopEmote()
        }
        if (respawnRequested.getAndSet(false)) {
            engine.respawn()
        }
        val jump = jumpRequested.getAndSet(false)

        val step = engine.step(
            dtSeconds = dt,
            inputMoveX = inputMoveX,
            inputMoveY = inputMoveY,
            cameraYawDeg = cameraYawDeg,
            jumpPressed = jump,
        )

        if (now - lastHudReportMs >= 160L) {
            lastHudReportMs = now
            onHudUpdate?.invoke(step.activeState.displayName, step.activeRbxAssetId, step.isGrounded)
        }

        val sky = activeScene.skyBottomArgb
        val sr = ((sky shr 16) and 0xFF) / 255f
        val sg = ((sky shr 8) and 0xFF) / 255f
        val sb = (sky and 0xFF) / 255f
        GLES20.glClearColor(sr, sg, sb, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Smooth 3rd-person orbit camera anchored at avatar upper torso
        val camYawRad = (cameraYawDeg * PI / 180.0).toFloat()
        val camPitchRad = (cameraPitchDeg.coerceIn(-25f, 70f) * PI / 180.0).toFloat()
        val dist = cameraDistance.coerceIn(5.5f, 36f)
        val lookTargetY = step.avatarY + 1.0f
        val horiz = cos(camPitchRad) * dist
        val camX = step.avatarX + sin(camYawRad) * horiz
        val camY = (lookTargetY + sin(camPitchRad) * dist).coerceAtLeast(step.shadowFloorY + 0.9f)
        val camZ = step.avatarZ + cos(camYawRad) * horiz

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, step.avatarX, lookTargetY, step.avatarZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES20.glUseProgram(program)

        // 1. Draw Opaque World Parts
        for (block in gpuWorldBlocks) {
            if (block.alpha < 0.98f) continue
            drawWorldBlock(block)
        }

        // 2. Draw Articulated Avatar + Accessories
        val rig = activeRig
        if (rig != null && gpuRigParts.isNotEmpty()) {
            Matrix.setIdentityM(worldAvatarMatrix, 0)
            Matrix.translateM(worldAvatarMatrix, 0, step.avatarX, step.avatarY, step.avatarZ)
            Matrix.rotateM(worldAvatarMatrix, 0, step.avatarYawDeg, 0f, 1f, 0f)

            val animSnap = step.animatorSnapshot
            val partWorld = RigSolver.solveWorldMatrices(rig, animSnap.jointTransforms, animSnap.rootTransform)

            for (node in gpuRigParts) {
                val localWorld = partWorld[node.partName] ?: continue
                Mat4.multiply(worldAvatarMatrix, localWorld, finalModelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
                for (g in node.groups) {
                    if (g.alpha < 0.98f) continue
                    drawAvatarGroup(g)
                }
            }
            for (accNode in gpuAccessories) {
                val accWorld = RigSolver.solveAccessoryWorldMatrix(accNode.accessory, partWorld)
                Mat4.multiply(worldAvatarMatrix, accWorld, finalModelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
                for (g in accNode.groups) {
                    if (g.alpha < 0.98f) continue
                    drawAvatarGroup(g)
                }
            }

            // Transparent pass: shadow disc + translucent parts/blocks
            GLES20.glDepthMask(false)
            gpuShadowDisc?.let { sh ->
                Matrix.setIdentityM(shadowMatrix, 0)
                Matrix.translateM(shadowMatrix, 0, step.avatarX, step.shadowFloorY + 0.03f, step.avatarZ)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, shadowMatrix, 0)
                GLES20.glUniformMatrix4fv(uModel, 1, false, shadowMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
                drawAvatarGroup(sh)
            }
            for (node in gpuRigParts) {
                val localWorld = partWorld[node.partName] ?: continue
                Mat4.multiply(worldAvatarMatrix, localWorld, finalModelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
                for (g in node.groups) {
                    if (g.alpha >= 0.98f) continue
                    drawAvatarGroup(g)
                }
            }
            for (accNode in gpuAccessories) {
                val accWorld = RigSolver.solveAccessoryWorldMatrix(accNode.accessory, partWorld)
                Mat4.multiply(worldAvatarMatrix, accWorld, finalModelMatrix)
                Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
                GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
                for (g in accNode.groups) {
                    if (g.alpha >= 0.98f) continue
                    drawAvatarGroup(g)
                }
            }
            for (block in gpuWorldBlocks) {
                if (block.alpha >= 0.98f) continue
                drawWorldBlock(block)
            }
            GLES20.glDepthMask(true)
        }
    }

    private fun drawWorldBlock(block: WorldGpuBlock) {
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, block.modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, block.modelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)

        val stride = 8 * 4
        block.vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, block.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aPos)

        block.vertexBuffer.position(3)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, block.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aNormal)

        block.vertexBuffer.position(6)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, stride, block.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aUv)

        GLES20.glUniform3f(uBaseColor, block.r, block.g, block.b)
        GLES20.glUniform1f(uAlpha, block.alpha)
        GLES20.glUniform1i(uUnlit, 0)

        if (block.textureId > 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, block.textureId)
            GLES20.glUniform1i(uTexture, 0)
            GLES20.glUniform1i(uUseTexture, 1)
        } else {
            GLES20.glUniform1i(uUseTexture, 0)
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, block.vertexCount)
    }

    private fun drawAvatarGroup(group: WorldGpuGroup) {
        if (group.isDoubleSided || group.isShadow) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)
        }
        val stride = 8 * 4
        group.vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, stride, group.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aPos)

        group.vertexBuffer.position(3)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, stride, group.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aNormal)

        group.vertexBuffer.position(6)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, stride, group.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aUv)

        GLES20.glUniform3f(uBaseColor, group.r, group.g, group.b)
        GLES20.glUniform1f(uAlpha, group.alpha)
        GLES20.glUniform1i(uUnlit, if (group.isShadow) 1 else 0)

        if (group.textureId > 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, group.textureId)
            GLES20.glUniform1i(uTexture, 0)
            GLES20.glUniform1i(uUseTexture, 1)
        } else {
            GLES20.glUniform1i(uUseTexture, 0)
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, group.vertexCount)
    }

    private fun rebuildWorldBlocks(scene: WorldSceneData) {
        gpuWorldBlocks.clear()
        for (p in scene.parts) {
            val verts = buildStuddedBoxVertices(p.sx, p.sy, p.sz, studScale = 2.0f)
            val buf = ByteBuffer.allocateDirect(verts.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(verts)
                    position(0)
                }
            val modelMat = FloatArray(16)
            Matrix.setIdentityM(modelMat, 0)
            Matrix.translateM(modelMat, 0, p.px, p.py, p.pz)

            gpuWorldBlocks.add(
                WorldGpuBlock(
                    part = p,
                    modelMatrix = modelMat,
                    vertexBuffer = buf,
                    vertexCount = verts.size / 8,
                    r = ((p.argb shr 16) and 0xFF) / 255f,
                    g = ((p.argb shr 8) and 0xFF) / 255f,
                    b = (p.argb and 0xFF) / 255f,
                    alpha = p.alpha,
                    textureId = if (p.isStudded) studTextureId else 0,
                )
            )
        }
    }

    private fun uploadAvatarToGpu(model: ParsedAvatarModel) {
        if (avatarTextureIds.isNotEmpty()) {
            val ids = avatarTextureIds.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            avatarTextureIds.clear()
        }
        gpuRigParts.clear()
        gpuAccessories.clear()
        gpuShadowDisc = null
        activeModel = model
        activeRig = model.articulatedRig

        val rig = model.articulatedRig ?: return
        val texIdCache = mutableMapOf<String, Int>()
        preuploadRigCompositeTextures(rig, texIdCache)

        rig.parts.values.forEach { part ->
            if (part.localGroups.isNotEmpty()) {
                val uploaded = part.localGroups.map { g ->
                    toGpuGroup(g, model.textureFiles, texIdCache, doubleSided = false)
                }
                gpuRigParts.add(WorldGpuPartNode(part.name, uploaded))
            }
        }
        rig.accessories.forEach { acc ->
            val uploaded = acc.groups.map { g ->
                toGpuGroup(g, model.textureFiles, texIdCache, doubleSided = acc.isRealAssetMesh)
            }
            gpuAccessories.add(WorldGpuAccessoryNode(acc, uploaded))
        }

        // Ground shadow quad centered at y = 0 in shadow space
        val r = 1.65f
        val shadowVerts = floatArrayOf(
            -r, 0f, -r, 0f, 1f, 0f, 0f, 0f,
            -r, 0f, r, 0f, 1f, 0f, 0f, 1f,
            r, 0f, r, 0f, 1f, 0f, 1f, 1f,
            -r, 0f, -r, 0f, 1f, 0f, 0f, 0f,
            r, 0f, r, 0f, 1f, 0f, 1f, 1f,
            r, 0f, -r, 0f, 1f, 0f, 1f, 0f,
        )
        val shadowBuf = ByteBuffer.allocateDirect(shadowVerts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(shadowVerts); position(0) }
        gpuShadowDisc = WorldGpuGroup(shadowBuf, 6, 0f, 0f, 0f, 0.34f, 0, isShadow = true, isDoubleSided = true)
    }

    private fun preuploadRigCompositeTextures(
        rig: ArticulatedAvatarRig,
        texIdCache: MutableMap<String, Int>,
    ) {
        val shirtPath = rig.shirtTexturePath
        val pantsPath = rig.pantsTexturePath
        if (shirtPath.isNullOrBlank() && pantsPath.isNullOrBlank()) return

        val shirtBmp = shirtPath?.let { decodeSampledBitmap(it, 1024) }
        val pantsBmp = pantsPath?.let { decodeSampledBitmap(it, 1024) }
        try {
            val colors = rig.skinColorsRgb
            val dstRect = Rect(0, 0, 585, 559)

            fun uploadComposite(key: String, skinArgb: Int, includePants: Boolean, includeShirt: Boolean) {
                val bmp = Bitmap.createBitmap(585, 559, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(skinArgb or 0xFF000000.toInt())
                if (includePants && pantsBmp != null) {
                    canvas.drawBitmap(pantsBmp, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                if (includeShirt && shirtBmp != null) {
                    canvas.drawBitmap(shirtBmp, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
                }
                texIdCache[key] = uploadBitmapToGl(bmp, wrapRepeat = false, trackAsAvatar = true)
            }

            uploadComposite(RobloxRigBuilder.COMPOSITE_TORSO_KEY, colors.torso, includePants = true, includeShirt = true)
            if (shirtBmp != null) {
                uploadComposite(RobloxRigBuilder.COMPOSITE_LEFT_ARM_KEY, colors.leftArm, includePants = false, includeShirt = true)
                uploadComposite(RobloxRigBuilder.COMPOSITE_RIGHT_ARM_KEY, colors.rightArm, includePants = false, includeShirt = true)
            }
            if (pantsBmp != null) {
                uploadComposite(RobloxRigBuilder.COMPOSITE_LEFT_LEG_KEY, colors.leftLeg, includePants = true, includeShirt = false)
                uploadComposite(RobloxRigBuilder.COMPOSITE_RIGHT_LEG_KEY, colors.rightLeg, includePants = true, includeShirt = false)
            }
        } finally {
            shirtBmp?.recycle()
            pantsBmp?.recycle()
        }
    }

    private fun toGpuGroup(
        group: MeshGroup,
        textureFiles: Map<String, String>,
        texIdCache: MutableMap<String, Int>,
        doubleSided: Boolean,
    ): WorldGpuGroup {
        val byteBuf = ByteBuffer.allocateDirect(group.vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(group.vertices); position(0) }

        val texHash = group.material.textureHash
        val texId = when {
            group.material.isProceduralFace || texHash == RobloxRigBuilder.PROCEDURAL_FACE_KEY -> {
                texIdCache.getOrPut(RobloxRigBuilder.PROCEDURAL_FACE_KEY) {
                    uploadBitmapToGl(createClassicFaceBitmap(), wrapRepeat = false, trackAsAvatar = true)
                }
            }
            texHash == RobloxRigBuilder.REAL_FACE_TEXTURE_KEY -> {
                texIdCache.getOrPut(texHash) {
                    val filePath = textureFiles[texHash]
                    if (filePath != null) {
                        val bmp = decodeSampledBitmap(filePath, 512)
                        if (bmp != null) uploadBitmapToGl(bmp, wrapRepeat = false, trackAsAvatar = true) else 0
                    } else 0
                }
            }
            !texHash.isNullOrBlank() -> {
                texIdCache.getOrPut(texHash) {
                    val filePath = textureFiles[texHash] ?: textureFiles[texHash.lowercase()]
                    if (filePath != null) {
                        val bmp = decodeSampledBitmap(filePath, 1024)
                        if (bmp != null) uploadBitmapToGl(bmp, wrapRepeat = false, trackAsAvatar = true) else 0
                    } else 0
                }
            }
            else -> 0
        }

        return WorldGpuGroup(
            vertexBuffer = byteBuf,
            vertexCount = group.vertexCount,
            r = group.material.diffuseR,
            g = group.material.diffuseG,
            b = group.material.diffuseB,
            alpha = group.material.alpha,
            textureId = texId,
            isShadow = group.materialName == "floor_shadow",
            isDoubleSided = doubleSided || group.materialName == "classic_face" || group.materialName == "tshirt_print",
        )
    }

    private fun uploadStudTexture(): Int {
        val sz = 64
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(245, 246, 248))
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(208, 212, 220)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(232, 236, 242)
            style = Paint.Style.FILL
        }
        val border = Paint().apply {
            color = Color.rgb(225, 228, 234)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRect(0f, 0f, sz.toFloat(), sz.toFloat(), border)
        canvas.drawCircle(sz / 2f, sz / 2f, 18f, fill)
        canvas.drawCircle(sz / 2f, sz / 2f, 18f, ring)
        return uploadBitmapToGl(bmp, wrapRepeat = true, trackAsAvatar = false)
    }

    private fun createClassicFaceBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 22, 26) }
        val h = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(230, 255, 255, 255) }
        canvas.drawOval(RectF(72f, 78f, 102f, 122f), p)
        canvas.drawOval(RectF(154f, 78f, 184f, 122f), p)
        canvas.drawCircle(91f, 92f, 6f, h)
        canvas.drawCircle(173f, 92f, 6f, h)
        val smile = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 22, 26)
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(RectF(82f, 114f, 174f, 186f), 20f, 140f, false, smile)
        return bmp
    }

    private fun decodeSampledBitmap(path: String, maxAllowedDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        var sample = 1
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxDim / sample > maxAllowedDim) sample *= 2
        return BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        )
    }

    private fun uploadBitmapToGl(bitmap: Bitmap, wrapRepeat: Boolean, trackAsAvatar: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        if (id != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            val wrap = if (wrapRepeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            if (trackAsAvatar) avatarTextureIds.add(id)
        }
        bitmap.recycle()
        return id
    }

    private fun buildStuddedBoxVertices(sx: Float, sy: Float, sz: Float, studScale: Float): FloatArray {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val ux = (sx / studScale).coerceAtLeast(1f)
        val uz = (sz / studScale).coerceAtLeast(1f)
        val uy = (sy / studScale).coerceAtLeast(0.5f)
        val list = ArrayList<Float>(36 * 8)

        fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
            list.add(x); list.add(y); list.add(z)
            list.add(nx); list.add(ny); list.add(nz)
            list.add(u); list.add(w)
        }
        fun quad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float,
        ) {
            v(x0, y0, z0, nx, ny, nz, u0, v0)
            v(x1, y1, z1, nx, ny, nz, u1, v1)
            v(x2, y2, z2, nx, ny, nz, u2, v2)
            v(x0, y0, z0, nx, ny, nz, u0, v0)
            v(x2, y2, z2, nx, ny, nz, u2, v2)
            v(x3, y3, z3, nx, ny, nz, u3, v3)
        }

        // Top (+Y) CCW from above
        quad(-hx, hy, hz, 0f, uz, hx, hy, hz, ux, uz, hx, hy, -hz, ux, 0f, -hx, hy, -hz, 0f, 0f, 0f, 1f, 0f)
        // Bottom (-Y)
        quad(-hx, -hy, -hz, 0f, 0f, hx, -hy, -hz, ux, 0f, hx, -hy, hz, ux, uz, -hx, -hy, hz, 0f, uz, 0f, -1f, 0f)
        // Front (+Z)
        quad(-hx, -hy, hz, 0f, uy, hx, -hy, hz, ux, uy, hx, hy, hz, ux, 0f, -hx, hy, hz, 0f, 0f, 0f, 0f, 1f)
        // Back (-Z)
        quad(hx, -hy, -hz, 0f, uy, -hx, -hy, -hz, ux, uy, -hx, hy, -hz, ux, 0f, hx, hy, -hz, 0f, 0f, 0f, 0f, -1f)
        // Right (+X)
        quad(hx, -hy, hz, 0f, uy, hx, -hy, -hz, uz, uy, hx, hy, -hz, uz, 0f, hx, hy, hz, 0f, 0f, 1f, 0f, 0f)
        // Left (-X)
        quad(-hx, -hy, -hz, 0f, uy, -hx, -hy, hz, uz, uy, -hx, hy, hz, uz, 0f, -hx, hy, -hz, 0f, 0f, -1f, 0f, 0f)
        return list.toFloatArray()
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvp;
            uniform mat4 uModel;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            varying vec3 vNormal;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
                vec3 transformed = mat3(uModel) * aNormal;
                float len = length(transformed);
                vNormal = (len > 0.0001) ? (transformed / len) : vec3(0.0, 1.0, 0.0);
                vTexCoord = aTexCoord;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uBaseColor;
            uniform float uAlpha;
            uniform int uUseTexture;
            uniform int uUnlit;
            uniform sampler2D uTexture;
            varying vec3 vNormal;
            varying vec2 vTexCoord;
            void main() {
                if (uUnlit == 1) {
                    float d = length(vTexCoord - vec2(0.5, 0.5)) * 2.0;
                    float falloff = clamp(1.0 - d * d, 0.0, 1.0);
                    gl_FragColor = vec4(uBaseColor, uAlpha * falloff);
                    return;
                }
                vec4 sampled = (uUseTexture == 1) ? texture2D(uTexture, vTexCoord) : vec4(1.0, 1.0, 1.0, 1.0);
                float outAlpha = sampled.a * uAlpha;
                if (outAlpha < 0.08) discard;
                vec3 albedo = (uUseTexture == 1) ? (sampled.rgb * uBaseColor) : uBaseColor;
                float nLen = length(vNormal);
                vec3 n = (nLen > 0.0001) ? (vNormal / nLen) : vec3(0.0, 1.0, 0.0);
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.42));
                vec3 fillDir = normalize(vec3(-0.55, 0.30, -0.50));
                float diffSun = max(dot(n, sunDir), 0.0);
                float diffFill = max(dot(n, fillDir), 0.0) * 0.28;
                float hemi = 0.42 + 0.16 * n.y;
                float shade = clamp(hemi + diffSun * 0.55 + diffFill, 0.28, 1.12);
                gl_FragColor = vec4(albedo * shade, outAlpha);
            }
        """
    }
}
