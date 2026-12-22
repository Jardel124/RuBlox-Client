package com.example.avatar3d

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.math.abs
import kotlin.math.max

/**
 * Shared OpenGL ES 2.0 helper used by both [Avatar3DRenderer] and
 * [com.example.world3d.RuBloxWorldRenderer] for:
 * - Inverse-transpose upper 3x3 normal matrix computation (correct shading under non-uniform scales)
 * - 585x559 Roblox classic Shirt + Pants skin composite baking
 * - Chroma-keyed transparent Face texture loading (preventing opaque white boxes on thumbnails)
 * - Downsampled bitmap decoding and mipmapped GL texture uploads
 */
object GlAvatarTextureHelper {

    /**
     * Computes column-major inverse-transpose of the upper-left 3x3 block of [m] into [out3x3].
     * Falls back cleanly to upper-left 3x3 if [m] is singular.
     */
    fun computeNormalMatrix3(m: FloatArray, out3x3: FloatArray) {
        // Column-major 4x4: col 0 = m[0..2], col 1 = m[4..6], col 2 = m[8..10]
        val a00 = m[0]; val a10 = m[1]; val a20 = m[2]
        val a01 = m[4]; val a11 = m[5]; val a21 = m[6]
        val a02 = m[8]; val a12 = m[9]; val a22 = m[10]

        val b00 = a11 * a22 - a21 * a12
        val b01 = -(a10 * a22 - a20 * a12)
        val b02 = a10 * a21 - a20 * a11

        val b10 = -(a01 * a22 - a21 * a02)
        val b11 = a00 * a22 - a20 * a02
        val b12 = -(a00 * a21 - a20 * a01)

        val b20 = a01 * a12 - a11 * a02
        val b21 = -(a00 * a12 - a10 * a02)
        val b22 = a00 * a11 - a10 * a01

        val det = a00 * b00 + a01 * b01 + a02 * b02
        if (abs(det) < 1e-6f) {
            out3x3[0] = a00; out3x3[1] = a10; out3x3[2] = a20
            out3x3[3] = a01; out3x3[4] = a11; out3x3[5] = a21
            out3x3[6] = a02; out3x3[7] = a12; out3x3[8] = a22
            return
        }
        val invDet = 1f / det
        // Inverse-transpose in column-major means cofactor matrix columns = inverse rows = b00,b01,b02 in col 0...
        out3x3[0] = b00 * invDet; out3x3[1] = b01 * invDet; out3x3[2] = b02 * invDet
        out3x3[3] = b10 * invDet; out3x3[4] = b11 * invDet; out3x3[5] = b12 * invDet
        out3x3[6] = b20 * invDet; out3x3[7] = b21 * invDet; out3x3[8] = b22 * invDet
    }

    fun preuploadRigCompositeTextures(
        rig: ArticulatedAvatarRig,
        texIdCache: MutableMap<String, Int>,
        allocatedIds: MutableList<Int>,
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
                texIdCache[key] = uploadBitmapToGl(bmp, wrapRepeat = false, allocatedIds = allocatedIds)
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

    fun loadFaceTextureFromFile(path: String, allocatedIds: MutableList<Int>): Int {
        val bmp = decodeSampledBitmap(path, 512) ?: return 0
        val corner = bmp.getPixel(0, 0)
        val cornerAlpha = Color.alpha(corner)
        // If thumbnail fallback returned a uniform opaque studio background, key it out cleanly
        if (cornerAlpha > 235) {
            val cr = Color.red(corner)
            val cg = Color.green(corner)
            val cb = Color.blue(corner)
            val maxSpread = maxOf(abs(cr - cg), abs(cg - cb), abs(cr - cb))
            if (cr > 195 && cg > 195 && cb > 195 && maxSpread < 20) {
                val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true).also { bmp.recycle() }
                val w = mutable.width
                val h = mutable.height
                val pixels = IntArray(w * h)
                mutable.getPixels(pixels, 0, w, 0, 0, w, h)
                for (idx in pixels.indices) {
                    val p = pixels[idx]
                    val dr = abs(Color.red(p) - cr)
                    val dg = abs(Color.green(p) - cg)
                    val db = abs(Color.blue(p) - cb)
                    if (dr <= 22 && dg <= 22 && db <= 22) {
                        pixels[idx] = Color.TRANSPARENT
                    }
                }
                mutable.setPixels(pixels, 0, w, 0, 0, w, h)
                return uploadBitmapToGl(mutable, wrapRepeat = false, allocatedIds = allocatedIds)
            }
        }
        return uploadBitmapToGl(bmp, wrapRepeat = false, allocatedIds = allocatedIds)
    }

    fun loadTextureFromFile(path: String, maxDim: Int, allocatedIds: MutableList<Int>): Int {
        val bitmap = decodeSampledBitmap(path, maxDim) ?: return 0
        return uploadBitmapToGl(bitmap, wrapRepeat = false, allocatedIds = allocatedIds)
    }

    fun createClassicFaceBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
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

    fun decodeSampledBitmap(path: String, maxAllowedDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        var sample = 1
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight)
        while (maxDim / sample > maxAllowedDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    fun uploadBitmapToGl(bitmap: Bitmap, wrapRepeat: Boolean, allocatedIds: MutableList<Int>?): Int {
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
            allocatedIds?.add(id)
        }
        bitmap.recycle()
        return id
    }
}
