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
import kotlin.math.sin

private class GpuMeshGroup(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val alpha: Float,
    val textureId: Int,
    val isShadow: Boolean,
    val isProceduralFace: Boolean,
)

/**
 * Hardware-accelerated OpenGL ES 2.0 renderer for real Roblox 3D OBJ/MTL avatars
 * and high-fidelity R6/R15 rigs.
 * Fixes from v0.0.1.2:
 * - Alpha blending & cutout discard (`alpha < 0.08`) for hair, eyelashes, face decals, and floor shadow.
 * - Safe GLSL normal normalization preventing NaN black triangles.
 * - Double-sided rendering on real OBJ meshes (`GL_CULL_FACE` disabled for thin cloth/hair).
 * - Front-facing initial yaw from Roblox `avatar-3d` manifest camera.
 * - Crisp procedural classic Roblox face texture (zero external dependency).
 * - Studio 3-point lighting with subtle rim highlight + idle breathing motion.
 * - Downsampled bitmap decoding (<= 1024px) to protect memory on modest devices.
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

    private val pendingModel = AtomicReference<ParsedAvatarModel?>(null)
    private var activeModel: ParsedAvatarModel? = null
    private val gpuGroups = mutableListOf<GpuMeshGroup>()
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
    private val modelMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameMs = 0L
    private var elapsedSeconds = 0f
    private var userInteracted = false

    fun setBackgroundColor(r: Float, g: Float, b: Float) {
        bgR = r; bgG = g; bgB = b
    }

    fun submitModel(model: ParsedAvatarModel) {
        pendingModel.set(model)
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
        gpuGroups.clear()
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
        elapsedSeconds += dt

        pendingModel.getAndSet(null)?.let { newModel ->
            val wasDifferentType = activeModel?.isRealObjMesh != newModel.isRealObjMesh
            uploadModelToGpu(newModel)
            if (!userInteracted || wasDifferentType) {
                yawDegrees = newModel.initialYawDegrees
            }
        }

        if (autoRotate) {
            yawDegrees = (yawDegrees + dt * 14f) % 360f
        }

        GLES20.glClearColor(bgR, bgG, bgB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val model = activeModel ?: return
        if (gpuGroups.isEmpty()) return

        // Disable face culling on real OBJ meshes so thin hair/capes render cleanly from both sides
        if (model.isRealObjMesh) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)
        }

        val baseDist = model.recommendedDistance
        val dist = baseDist / zoomFactor.coerceIn(0.45f, 2.3f)
        val bobY = sin(elapsedSeconds * 1.8f) * 0.035f
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0.45f, dist, 0f, -0.05f, 0f, 0f, 1f, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, pitchDegrees.coerceIn(-40f, 50f), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, yawDegrees, 0f, 1f, 0f)
        Matrix.translateM(modelMatrix, 0, 0f, bobY, 0f)

        Matrix.multiplyMM(tempMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tempMatrix, 0)

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)

        // Pass 1: Opaque geometry first (correct depth writes)
        for (group in gpuGroups) {
            if (group.isShadow || group.alpha < 0.98f) continue
            drawGroup(group)
        }
        // Pass 2: Transparent / shadow geometry (no depth overwrite artifacts)
        GLES20.glDepthMask(false)
        for (group in gpuGroups) {
            if (!group.isShadow && group.alpha >= 0.98f) continue
            if (group.isShadow) {
                GLES20.glDisable(GLES20.GL_CULL_FACE)
            }
            drawGroup(group)
        }
        GLES20.glDepthMask(true)
    }

    private fun drawGroup(group: GpuMeshGroup) {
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

        val texIdCache = mutableMapOf<String, Int>()
        for (group in model.groups) {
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
                !texHash.isNullOrBlank() -> {
                    texIdCache.getOrPut(texHash) {
                        val filePath = model.textureFiles[texHash]
                            ?: model.textureFiles[texHash.lowercase()]
                        if (filePath != null) loadTextureFromFile(filePath) else 0
                    }
                }
                else -> 0
            }

            gpuGroups.add(
                GpuMeshGroup(
                    vertexBuffer = byteBuf,
                    vertexCount = group.vertexCount,
                    r = group.material.diffuseR,
                    g = group.material.diffuseG,
                    b = group.material.diffuseB,
                    alpha = group.material.alpha,
                    textureId = texId,
                    isShadow = group.materialName == "floor_shadow",
                    isProceduralFace = group.material.isProceduralFace,
                )
            )
        }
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

        // Authentic classic Roblox eyes (rounded vertical ovals with subtle shine)
        canvas.drawOval(RectF(72f, 78f, 102f, 122f), paint)
        canvas.drawOval(RectF(154f, 78f, 184f, 122f), paint)
        canvas.drawCircle(91f, 92f, 6f, highlight)
        canvas.drawCircle(173f, 92f, 6f, highlight)

        // Clean classic Roblox smile curve
        val smilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 22, 26)
            style = Paint.Style.STROKE
            strokeWidth = 11f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(RectF(82f, 114f, 174f, 186f), 20f, 140f, false, smilePaint)
        return bmp
    }

    private fun loadTextureFromFile(path: String): Int {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        var sample = 1
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxDim / sample > 1024) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(path, opts) ?: return 0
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
