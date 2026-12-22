package com.example.avatar3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

private class GpuMeshGroup(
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

private class GpuPartNode(
    val partName: String,
    val groups: List<GpuMeshGroup>,
)

private class GpuAccessoryNode(
    val accessory: AttachedAccessoryNode,
    val groups: List<GpuMeshGroup>,
)

/**
 * Hardware-accelerated OpenGL ES 2.0 renderer supporting:
 * - Articulated R6 (6 parts) & R15 (15 parts) rigs driven every frame by [AvatarAnimator] + [RigSolver]
 *   with exact hierarchical `Motor6D` (`C0 * Transform * inverse(C1)`) matrices.
 * - Real per-asset 3D OBJ/MTL/texture accessories anchored directly to their parent `RigPart`.
 * - Full whole-avatar real OBJ/MTL/texture models fetched from `thumbnails.roblox.com/v1/users/avatar-3d`.
 * - Real Roblox Face & T-Shirt textures with clean procedural fallback when absent.
 * - Two-pass opaque/transparent rendering, alpha cutout discard, 3-point studio lighting, and
 *   downsampled texture decoding (<= 1024px) for modest Android devices.
 */
class Avatar3DRenderer(
    private var bgR: Float = 0.08f,
    private var bgG: Float = 0.09f,
    private var bgB: Float = 0.11f,
) : GLSurfaceView.Renderer {

    @Volatile var yawDegrees: Float = 16f
    @Volatile var pitchDegrees: Float = 6f
    @Volatile var zoomFactor: Float = 1.0f
    @Volatile var autoRotate: Boolean = true

    private val animator = AvatarAnimator()
    private val pendingModel = AtomicReference<ParsedAvatarModel?>(null)
    private val pendingAnimState = AtomicReference<Pair<AnimationState, Boolean>?>(null)
    private val pendingActionSequence = AtomicReference<Pair<Int, RbxKeyframeSequence?>?>(null)
    @Volatile var onAnimationStateInfo: ((String?) -> Unit)? = null
    private var lastReportedAnimId: String? = null

    private var activeModel: ParsedAvatarModel? = null
    private var activeRig: ArticulatedAvatarRig? = null
    private val gpuStaticGroups = mutableListOf<GpuMeshGroup>()
    private val gpuRigParts = mutableListOf<GpuPartNode>()
    private val gpuAccessories = mutableListOf<GpuAccessoryNode>()
    private var gpuFloorShadow: GpuMeshGroup? = null
    private val allocatedTextureIds = mutableListOf<Int>()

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
    private val cameraModelMatrix = FloatArray(16)
    private val finalModelMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val shadowMatrix = FloatArray(16)

    private var lastFrameMs = 0L
    private var userInteracted = false

    fun setBackgroundColor(r: Float, g: Float, b: Float) {
        bgR = r; bgG = g; bgB = b
    }

    fun submitModel(model: ParsedAvatarModel) {
        pendingModel.set(model)
    }

    fun setAnimation(state: AnimationState, playing: Boolean) {
        pendingAnimState.set(state to playing)
    }

    fun playActionSequence(sequence: RbxKeyframeSequence?, token: Int) {
        pendingActionSequence.set(token to sequence)
    }

    fun stopActionSequence() {
        pendingActionSequence.set(-1 to null)
    }

    fun setCustomStateSequence(state: AnimationState, sequence: RbxKeyframeSequence?) {
        animator.setCustomStateSequence(state, sequence)
    }

    fun markUserInteracted() {
        userInteracted = true
        autoRotate = false
    }

    fun resetCamera() {
        yawDegrees = activeModel?.initialYawDegrees ?: 16f
        pitchDegrees = 6f
        zoomFactor = 1.0f
        userInteracted = false
        autoRotate = true
    }

    fun releaseResources() {
        if (allocatedTextureIds.isNotEmpty()) {
            val ids = allocatedTextureIds.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            allocatedTextureIds.clear()
        }
        gpuStaticGroups.clear()
        gpuRigParts.clear()
        gpuAccessories.clear()
        gpuFloorShadow = null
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

        lastFrameMs = System.currentTimeMillis()
        activeModel?.let { pendingModel.compareAndSet(null, it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 36f, ratio, 0.5f, 45f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(0L, 64L)) / 1000f
        lastFrameMs = now

        pendingAnimState.getAndSet(null)?.let { (state, playing) ->
            if (playing) {
                animator.play(state, blendTimeSeconds = 0.22f, force = true)
            } else {
                animator.play(state, blendTimeSeconds = 0.05f, force = true)
                animator.stop()
            }
        }

        pendingActionSequence.getAndSet(null)?.let { (_, seq) ->
            if (seq != null) {
                animator.playActionSequence(seq, fadeTimeSeconds = 0.16f)
            } else {
                animator.stopAction(fadeTimeSeconds = 0.18f)
            }
        }

        pendingModel.getAndSet(null)?.let { newModel ->
            val wasDifferentType = activeModel?.isRealObjMesh != newModel.isRealObjMesh
            uploadModelToGpu(newModel)
            newModel.articulatedRig?.let { animator.setRigType(it.rigType) }
            if (!userInteracted || wasDifferentType) {
                yawDegrees = newModel.initialYawDegrees
            }
        }

        if (autoRotate) {
            yawDegrees = (yawDegrees + dt * 12f) % 360f
        }

        GLES20.glClearColor(bgR, bgG, bgB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val model = activeModel ?: return
        val dist = model.recommendedDistance / zoomFactor.coerceIn(0.45f, 2.3f)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0.45f, dist, 0f, -0.05f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        Matrix.setIdentityM(cameraModelMatrix, 0)
        Matrix.rotateM(cameraModelMatrix, 0, pitchDegrees.coerceIn(-40f, 50f), 1f, 0f, 0f)
        Matrix.rotateM(cameraModelMatrix, 0, yawDegrees, 0f, 1f, 0f)

        GLES20.glUseProgram(program)

        val rig = activeRig
        if (rig != null && gpuRigParts.isNotEmpty()) {
            drawArticulatedRig(rig, dt)
        } else if (gpuStaticGroups.isNotEmpty()) {
            drawStaticModel(model)
        }
    }

    private fun drawArticulatedRig(rig: ArticulatedAvatarRig, dt: Float) {
        val snapshot = animator.update(dt)
        if (snapshot.activeRbxAssetId != lastReportedAnimId) {
            lastReportedAnimId = snapshot.activeRbxAssetId
            onAnimationStateInfo?.invoke(snapshot.activeRbxAssetId)
        }
        val partWorld = RigSolver.solveWorldMatrices(rig, snapshot.jointTransforms, snapshot.rootTransform)

        // Pass 1: opaque rig parts and accessories
        for (node in gpuRigParts) {
            val localWorld = partWorld[node.partName] ?: continue
            Mat4.multiply(cameraModelMatrix, localWorld, finalModelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            for (g in node.groups) {
                if (g.alpha < 0.98f) continue
                drawGroup(g)
            }
        }
        for (accNode in gpuAccessories) {
            val accWorld = RigSolver.solveAccessoryWorldMatrix(accNode.accessory, partWorld)
            Mat4.multiply(cameraModelMatrix, accWorld, finalModelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            for (g in accNode.groups) {
                if (g.alpha < 0.98f) continue
                drawGroup(g)
            }
        }

        // Pass 2: transparent parts/accessories + grounded studio contact shadow
        GLES20.glDepthMask(false)
        for (node in gpuRigParts) {
            val localWorld = partWorld[node.partName] ?: continue
            Mat4.multiply(cameraModelMatrix, localWorld, finalModelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            for (g in node.groups) {
                if (g.alpha >= 0.98f) continue
                drawGroup(g)
            }
        }
        for (accNode in gpuAccessories) {
            val accWorld = RigSolver.solveAccessoryWorldMatrix(accNode.accessory, partWorld)
            Mat4.multiply(cameraModelMatrix, accWorld, finalModelMatrix)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            for (g in accNode.groups) {
                if (g.alpha >= 0.98f) continue
                drawGroup(g)
            }
        }
        gpuFloorShadow?.let { shadow ->
            System.arraycopy(cameraModelMatrix, 0, shadowMatrix, 0, 16)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, shadowMatrix, 0)
            GLES20.glUniformMatrix4fv(uModel, 1, false, shadowMatrix, 0)
            GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
            drawGroup(shadow)
        }
        GLES20.glDepthMask(true)
    }

    private fun drawStaticModel(model: ParsedAvatarModel) {
        val snapshot = animator.update(0.016f)
        Mat4.multiply(cameraModelMatrix, snapshot.rootTransform, finalModelMatrix)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, finalModelMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, finalModelMatrix, 0)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)

        for (group in gpuStaticGroups) {
            if (group.isShadow || group.alpha < 0.98f) continue
            drawGroup(group)
        }
        GLES20.glDepthMask(false)
        for (group in gpuStaticGroups) {
            if (!group.isShadow && group.alpha >= 0.98f) continue
            drawGroup(group)
        }
        GLES20.glDepthMask(true)
    }

    private fun drawGroup(group: GpuMeshGroup) {
        if (group.isDoubleSided || group.isShadow) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)
        }

        val strideBytes = 8 * 4
        group.vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, strideBytes, group.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aPos)

        group.vertexBuffer.position(3)
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, strideBytes, group.vertexBuffer)
        GLES20.glEnableVertexAttribArray(aNormal)

        group.vertexBuffer.position(6)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, strideBytes, group.vertexBuffer)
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

    private fun uploadModelToGpu(model: ParsedAvatarModel) {
        releaseResources()
        activeModel = model
        activeRig = model.articulatedRig
        val texIdCache = mutableMapOf<String, Int>()

        val rig = model.articulatedRig
        if (rig != null) {
            preuploadRigCompositeTextures(rig, texIdCache)
            rig.parts.values.forEach { part ->
                if (part.localGroups.isNotEmpty()) {
                    val uploaded = part.localGroups.map { g ->
                        toGpuGroup(g, model.textureFiles, texIdCache, doubleSided = false)
                    }
                    gpuRigParts.add(GpuPartNode(part.name, uploaded))
                }
            }
            rig.accessories.forEach { acc ->
                val uploaded = acc.groups.map { g ->
                    toGpuGroup(g, model.textureFiles, texIdCache, doubleSided = acc.isRealAssetMesh)
                }
                gpuAccessories.add(GpuAccessoryNode(acc, uploaded))
            }
            model.groups.firstOrNull { it.materialName == "floor_shadow" }?.let { sh ->
                gpuFloorShadow = toGpuGroup(sh, model.textureFiles, texIdCache, doubleSided = true)
            }
        } else {
            for (group in model.groups) {
                gpuStaticGroups.add(
                    toGpuGroup(group, model.textureFiles, texIdCache, doubleSided = model.isRealObjMesh)
                )
            }
        }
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
            val dstRect = android.graphics.Rect(0, 0, 585, 559)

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
                texIdCache[key] = uploadBitmapToGl(bmp)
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
    ): GpuMeshGroup {
        val byteBuf = ByteBuffer.allocateDirect(group.vertices.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(group.vertices)
                position(0)
            }

        val texHash = group.material.textureHash
        val texId = when {
            group.material.isProceduralFace || texHash == RobloxRigBuilder.PROCEDURAL_FACE_KEY -> {
                texIdCache.getOrPut(RobloxRigBuilder.PROCEDURAL_FACE_KEY) {
                    uploadBitmapToGl(createClassicFaceBitmap())
                }
            }
            texHash == RobloxRigBuilder.REAL_FACE_TEXTURE_KEY -> {
                texIdCache.getOrPut(texHash) {
                    val filePath = textureFiles[texHash]
                    if (filePath != null) loadFaceTextureFromFile(filePath) else 0
                }
            }
            !texHash.isNullOrBlank() -> {
                texIdCache.getOrPut(texHash) {
                    val filePath = textureFiles[texHash] ?: textureFiles[texHash.lowercase()]
                    if (filePath != null) loadTextureFromFile(filePath) else 0
                }
            }
            else -> 0
        }

        return GpuMeshGroup(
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

    private fun createClassicFaceBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 22, 26)
            style = Paint.Style.FILL
        }
        val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            style = Paint.Style.FILL
        }
        canvas.drawOval(RectF(72f, 78f, 102f, 122f), paint)
        canvas.drawOval(RectF(154f, 78f, 184f, 122f), paint)
        canvas.drawCircle(91f, 92f, 6f, highlight)
        canvas.drawCircle(173f, 92f, 6f, highlight)

        val smilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 22, 26)
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(RectF(82f, 114f, 174f, 186f), 20f, 140f, false, smilePaint)
        return bmp
    }

    private fun decodeSampledBitmap(path: String, maxAllowedDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        var sample = 1
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxDim / sample > maxAllowedDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun loadFaceTextureFromFile(path: String): Int {
        val bmp = decodeSampledBitmap(path, 512) ?: return 0
        val corner = bmp.getPixel(0, 0)
        val cornerAlpha = Color.alpha(corner)
        // If thumbnail fallback returned a uniform opaque studio background, key it out cleanly
        if (cornerAlpha > 235) {
            val cr = Color.red(corner)
            val cg = Color.green(corner)
            val cb = Color.blue(corner)
            val maxSpread = maxOf(kotlin.math.abs(cr - cg), kotlin.math.abs(cg - cb), kotlin.math.abs(cr - cb))
            if (cr > 205 && cg > 205 && cb > 205 && maxSpread < 16) {
                val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true).also { bmp.recycle() }
                val w = mutable.width
                val h = mutable.height
                val pixels = IntArray(w * h)
                mutable.getPixels(pixels, 0, w, 0, 0, w, h)
                for (idx in pixels.indices) {
                    val p = pixels[idx]
                    val dr = kotlin.math.abs(Color.red(p) - cr)
                    val dg = kotlin.math.abs(Color.green(p) - cg)
                    val db = kotlin.math.abs(Color.blue(p) - cb)
                    if (dr <= 18 && dg <= 18 && db <= 18) {
                        pixels[idx] = Color.TRANSPARENT
                    }
                }
                mutable.setPixels(pixels, 0, w, 0, 0, w, h)
                return uploadBitmapToGl(mutable)
            }
        }
        return uploadBitmapToGl(bmp)
    }

    private fun loadTextureFromFile(path: String): Int {
        val bitmap = decodeSampledBitmap(path, 1024) ?: return 0
        return uploadBitmapToGl(bitmap)
    }

    private fun uploadBitmapToGl(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        if (id != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            allocatedTextureIds.add(id)
        }
        bitmap.recycle()
        return id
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
            varying vec3 vWorldPos;
            void main() {
                vec4 worldPos = uModel * vec4(aPosition, 1.0);
                gl_Position = uMvp * vec4(aPosition, 1.0);
                vec3 transformed = mat3(uModel) * aNormal;
                float len = length(transformed);
                vNormal = (len > 0.0001) ? (transformed / len) : vec3(0.0, 1.0, 0.0);
                vTexCoord = aTexCoord;
                vWorldPos = worldPos.xyz;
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
            varying vec3 vWorldPos;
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
                vec3 keyLight = normalize(vec3(0.42, 0.78, 0.68));
                vec3 fillLight = normalize(vec3(-0.62, 0.25, -0.45));
                vec3 viewDir = normalize(vec3(0.0, 0.2, 1.0));
                float diffKey = max(dot(n, keyLight), 0.0);
                float diffFill = max(dot(n, fillLight), 0.0) * 0.34;
                float hemi = 0.38 + 0.14 * n.y;
                float rim = pow(clamp(1.0 - max(dot(n, viewDir), 0.0), 0.0, 1.0), 3.0) * 0.16;
                float spec = pow(max(dot(reflect(-keyLight, n), viewDir), 0.0), 22.0) * 0.12;
                float shade = clamp(hemi + diffKey * 0.58 + diffFill + rim, 0.24, 1.15);
                gl_FragColor = vec4(albedo * shade + vec3(spec), outAlpha);
            }
        """
    }
}
