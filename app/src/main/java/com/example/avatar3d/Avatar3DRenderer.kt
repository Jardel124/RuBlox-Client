package com.example.avatar3d

import android.graphics.BitmapFactory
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

private class GpuMeshGroup(
    val vertexBuffer: FloatBuffer,
    val vertexCount: Int,
    val r: Float,
    val g: Float,
    val b: Float,
    val textureId: Int,
)

/**
 * Hardware-accelerated OpenGL ES 2.0 renderer for real Roblox 3D OBJ/MTL avatars
 * and real-time R6/R15 BrickColor rigs.
 */
class Avatar3DRenderer(
    private var bgR: Float = 0.08f,
    private var bgG: Float = 0.08f,
    private var bgB: Float = 0.10f,
) : GLSurfaceView.Renderer {

    @Volatile var yawDegrees: Float = 18f
    @Volatile var pitchDegrees: Float = 10f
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
    private var uUseTexture = 0
    private var uTexture = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private var lastFrameMs = 0L

    fun setBackgroundColor(r: Float, g: Float, b: Float) {
        bgR = r; bgG = g; bgB = b
    }

    fun submitModel(model: ParsedAvatarModel) {
        pendingModel.set(model)
    }

    fun resetCamera() {
        yawDegrees = 18f
        pitchDegrees = 10f
        zoomFactor = 1.0f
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
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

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
        uUseTexture = GLES20.glGetUniformLocation(program, "uUseTexture")
        uTexture = GLES20.glGetUniformLocation(program, "uTexture")

        lastFrameMs = System.currentTimeMillis()
        // Re-upload active model if EGL context was recreated
        activeModel?.let { pendingModel.compareAndSet(null, it) }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 38f, ratio, 0.5f, 40f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.currentTimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(0L, 64L)) / 1000f
        lastFrameMs = now

        if (autoRotate) {
            yawDegrees = (yawDegrees + dt * 16f) % 360f
        }

        // Upload new model if posted from UI/coroutine
        pendingModel.getAndSet(null)?.let { newModel ->
            uploadModelToGpu(newModel)
        }

        GLES20.glClearColor(bgR, bgG, bgB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (gpuGroups.isEmpty()) return

        val baseDist = activeModel?.recommendedDistance ?: 8.5f
        val dist = (baseDist / zoomFactor.coerceIn(0.45f, 2.4f))
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0.35f, dist, 0f, -0.05f, 0f, 0f, 1f, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, pitchDegrees.coerceIn(-45f, 55f), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, yawDegrees, 0f, 1f, 0f)

        Matrix.multiplyMM(tempMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, tempMatrix, 0)

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)

        val strideBytes = 8 * 4
        for (group in gpuGroups) {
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
            val texId = if (!texHash.isNullOrBlank()) {
                texIdCache.getOrPut(texHash) {
                    val filePath = model.textureFiles[texHash]
                    if (filePath != null) loadTextureFromFile(filePath) else 0
                }
            } else {
                0
            }

            gpuGroups.add(
                GpuMeshGroup(
                    vertexBuffer = byteBuf,
                    vertexCount = group.vertexCount,
                    r = group.material.diffuseR,
                    g = group.material.diffuseG,
                    b = group.material.diffuseB,
                    textureId = texId,
                )
            )
        }
    }

    private fun loadTextureFromFile(path: String): Int {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(path, opts) ?: return 0
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        if (id != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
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
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
                vNormal = normalize(mat3(uModel) * aNormal);
                vTexCoord = aTexCoord;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uBaseColor;
            uniform int uUseTexture;
            uniform sampler2D uTexture;
            varying vec3 vNormal;
            varying vec2 vTexCoord;
            void main() {
                vec3 tex = (uUseTexture == 1) ? texture2D(uTexture, vTexCoord).rgb : uBaseColor;
                vec3 n = normalize(vNormal);
                vec3 keyLight = normalize(vec3(0.45, 0.72, 0.65));
                vec3 fillLight = normalize(vec3(-0.6, 0.25, -0.4));
                float diffKey = max(dot(n, keyLight), 0.0);
                float diffFill = max(dot(n, fillLight), 0.0) * 0.35;
                float hemi = 0.28 + 0.14 * n.y;
                float shade = clamp(hemi + diffKey * 0.62 + diffFill, 0.18, 1.15);
                gl_FragColor = vec4(tex * shade, 1.0);
            }
        """
    }
}
