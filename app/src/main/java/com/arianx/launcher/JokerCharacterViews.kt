package com.arianx.launcher

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.min
import kotlin.math.max

/**
 * Four original ARIAN X character portraits.
 * The compact mode is used inside the dashboard panel; immersive mode is a
 * clean, full-page character-only home screen.
 */
internal class JokerFamilyPortraitView(
    context: Context,
    private val immersive: Boolean = false
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val density = resources.displayMetrics.density
    private val accent = intArrayOf(
        0xFFFF496B.toInt(), 0xFFE7A0B7.toInt(),
        0xFF72E0A2.toInt(), 0xFFB88CFF.toInt()
    )
    private val names = arrayOf("THE KING", "THE QUEEN", "THE HEIR", "THE SPARK")

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (immersive) {
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(
                w * 0.5f, h * 0.48f, max(w, h) * 0.72f,
                intArrayOf(0xFF21101D.toInt(), 0xFF0D0812.toInt(), 0xFF050309.toInt()),
                floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            // Fine atmospheric rings add depth without turning the page into a panel.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f * density
            paint.color = 0x22FF7898
            canvas.drawCircle(w * 0.5f, h * 0.5f, min(w, h) * 0.43f, paint)
            paint.color = 0x16E7C7D2
            canvas.drawCircle(w * 0.5f, h * 0.5f, min(w, h) * 0.47f, paint)
        }

        val radius = if (immersive) {
            min(w * 0.205f, h * 0.135f)
        } else {
            min(w * 0.18f, h * 0.22f)
        }.coerceAtLeast(16f * density)

        val centers = if (immersive) {
            arrayOf(
                w * 0.27f to h * 0.34f,
                w * 0.73f to h * 0.34f,
                w * 0.27f to h * 0.68f,
                w * 0.73f to h * 0.68f
            )
        } else {
            arrayOf(
                w * 0.27f to h * 0.30f,
                w * 0.73f to h * 0.30f,
                w * 0.27f to h * 0.73f,
                w * 0.73f to h * 0.73f
            )
        }

        centers.forEachIndexed { index, point ->
            drawPortrait(canvas, point.first, point.second, radius, index)
        }
    }

    private fun drawPortrait(canvas: Canvas, cx: Float, cy: Float, r: Float, type: Int) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, r * 1.48f,
            intArrayOf(
                withAlpha(accent[type], 105),
                withAlpha(accent[type], 34),
                0x00000000
            ),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.48f, paint)
        paint.shader = null

        paint.color = 0xFF07070D.toInt()
        canvas.drawCircle(cx, cy, r * 1.10f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.7f * density, r * 0.055f)
        paint.color = accent[type]
        canvas.drawCircle(cx, cy, r * 1.055f, paint)
        paint.strokeWidth = max(0.7f * density, r * 0.016f)
        paint.color = 0xCCF7E5EB.toInt()
        canvas.drawCircle(cx, cy, r * 0.965f, paint)

        drawCharacter(canvas, cx, cy, r * 0.83f, type)

        // Tiny top glint makes the ring read as polished metal.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f * density, r * 0.018f)
        paint.color = 0x99FFFFFF.toInt()
        canvas.drawArc(
            RectF(cx - r * 0.91f, cy - r * 0.91f, cx + r * 0.91f, cy + r * 0.91f),
            218f, 58f, false, paint
        )
        paint.style = Paint.Style.FILL
    }

    private fun drawCharacter(canvas: Canvas, cx: Float, cy: Float, size: Float, type: Int) {
        val save = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(size / 50f, size / 50f)

        // Long hair is drawn first so it frames the face instead of sitting on top of it.
        paint.style = Paint.Style.FILL
        paint.color = when (type) {
            0 -> 0xFF1D382F.toInt()
            1 -> 0xFF211725.toInt()
            2 -> 0xFF203D34.toInt()
            else -> 0xFF2C1B35.toInt()
        }
        when (type) {
            1 -> {
                canvas.drawOval(RectF(-39f, -39f, -15f, 43f), paint)
                canvas.drawOval(RectF(15f, -39f, 39f, 43f), paint)
                canvas.drawOval(RectF(-32f, -49f, 32f, -12f), paint)
            }
            3 -> {
                canvas.drawCircle(-24f, -34f, 14f, paint)
                canvas.drawCircle(24f, -34f, 14f, paint)
                canvas.drawOval(RectF(-30f, -45f, 30f, -8f), paint)
            }
            else -> {
                val hair = Path().apply {
                    moveTo(-31f, -18f)
                    lineTo(-37f, -43f)
                    lineTo(-19f, -34f)
                    lineTo(-9f, -51f)
                    lineTo(3f, -36f)
                    lineTo(20f, -49f)
                    lineTo(37f, -25f)
                    lineTo(29f, -7f)
                    close()
                }
                canvas.drawPath(hair, paint)
            }
        }

        // Neck and tailored shoulders.
        paint.color = 0xFFE5C5C9.toInt()
        canvas.drawRoundRect(RectF(-8f, 23f, 8f, 42f), 4f, 4f, paint)
        paint.color = when (type) {
            0 -> 0xFF392044.toInt()
            1 -> 0xFF4A203F.toInt()
            2 -> 0xFF24433C.toInt()
            else -> 0xFF45264F.toInt()
        }
        val shoulders = Path().apply {
            moveTo(-44f, 49f)
            lineTo(-36f, 25f)
            lineTo(-17f, 14f)
            lineTo(0f, 28f)
            lineTo(17f, 14f)
            lineTo(36f, 25f)
            lineTo(44f, 49f)
            close()
        }
        canvas.drawPath(shoulders, paint)

        // Lapels and a small metallic clasp.
        paint.color = 0xFFB86A88.toInt()
        val lapels = Path().apply {
            moveTo(-18f, 17f); lineTo(-5f, 30f); lineTo(-17f, 39f); close()
            moveTo(18f, 17f); lineTo(5f, 30f); lineTo(17f, 39f); close()
        }
        canvas.drawPath(lapels, paint)
        paint.color = 0xFFE7C7D2.toInt()
        canvas.drawCircle(0f, 39f, 3f, paint)
        paint.color = accent[type]
        canvas.drawCircle(0f, 39f, 1.35f, paint)

        // Porcelain face with a softly shaded edge.
        paint.shader = LinearGradient(
            -28f, -8f, 28f, 25f,
            intArrayOf(0xFFFFF5F4.toInt(), 0xFFEBD5DC.toInt()),
            null, Shader.TileMode.CLAMP
        )
        val face = Path().apply {
            moveTo(-27f, -23f)
            quadTo(-32f, 2f, -17f, 26f)
            quadTo(0f, 42f, 17f, 26f)
            quadTo(32f, 2f, 27f, -23f)
            quadTo(0f, -40f, -27f, -23f)
            close()
        }
        canvas.drawPath(face, paint)
        paint.shader = null

        // Eye makeup and pupils.
        paint.color = 0xFF17111C.toInt()
        canvas.drawOval(RectF(-24f, -9f, -4f, 5f), paint)
        canvas.drawOval(RectF(4f, -9f, 24f, 5f), paint)
        paint.color = accent[type]
        canvas.drawCircle(-13f, -2f, if (type == 1) 3.4f else 3f, paint)
        canvas.drawCircle(13f, -2f, if (type == 1) 3.4f else 3f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(-14f, -3f, 0.9f, paint)
        canvas.drawCircle(12f, -3f, 0.9f, paint)

        // Brows and individual character marks.
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = if (type == 2) 2.8f else 2.1f
        paint.color = 0xFF211721.toInt()
        canvas.drawLine(-21f, -14f, -6f, -16f, paint)
        canvas.drawLine(6f, -16f, 21f, -14f, paint)
        when (type) {
            0 -> {
                paint.color = 0xFFB83D5B.toInt()
                paint.strokeWidth = 1.8f
                canvas.drawLine(-25f, 9f, -20f, 17f, paint) // King's cheek scar.
            }
            1 -> {
                paint.color = 0xFF2A1728.toInt()
                paint.strokeWidth = 1.5f
                canvas.drawLine(-23f, -7f, -27f, -12f, paint)
                canvas.drawLine(23f, -7f, 27f, -12f, paint)
            }
            2 -> {
                paint.color = 0xFFB83D5B.toInt()
                paint.strokeWidth = 1.8f
                canvas.drawLine(20f, 9f, 25f, 14f, paint)
            }
            else -> {
                paint.color = 0xFFFF7898.toInt()
                paint.strokeWidth = 1.6f
                canvas.drawCircle(-23f, 11f, 2.1f, paint)
                canvas.drawCircle(23f, 11f, 2.1f, paint)
            }
        }

        // Four distinct smiles; the spark has a smaller, softer grin.
        paint.color = if (type == 3) 0xFFB83B60.toInt() else 0xFF9F1E43.toInt()
        paint.strokeWidth = when (type) { 2 -> 4.8f; 3 -> 3.1f; else -> 4f }
        paint.strokeCap = Paint.Cap.ROUND
        val smile = Path().apply {
            moveTo(-19f, 13f)
            when (type) {
                1 -> cubicTo(-10f, 28f, 10f, 28f, 19f, 13f)
                2 -> cubicTo(-8f, 31f, 9f, 29f, 19f, 12f)
                3 -> cubicTo(-9f, 23f, 9f, 23f, 19f, 13f)
                else -> cubicTo(-8f, 30f, 9f, 29f, 19f, 12f)
            }
        }
        canvas.drawPath(smile, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFF8099.toInt()
        canvas.drawCircle(-19f, 13f, 2f, paint)
        canvas.drawCircle(19f, 13f, 2f, paint)

        // Small signature details distinguish the cast at a glance.
        when (type) {
            1 -> {
                paint.color = 0xFFE7A0B7.toInt()
                canvas.drawCircle(-36f, 30f, 3f, paint)
                canvas.drawCircle(36f, 30f, 3f, paint)
            }
            3 -> {
                paint.color = 0xFFFF5476.toInt()
                canvas.drawCircle(-24f, -34f, 4f, paint)
                canvas.drawCircle(24f, -34f, 4f, paint)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)
}

/** Compact signature portrait used as the ARIAN X / NX identity mark. */
internal class JokerCoreView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.45f
        if (r <= 0f) return

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx, cy, r * 1.5f,
            intArrayOf(0x99FF456B.toInt(), 0x333A1830, 0x00000000),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 1.5f, paint)
        paint.shader = null
        paint.color = 0xFF080812.toInt()
        canvas.drawCircle(cx, cy, r, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.5f, r * 0.08f)
        paint.color = 0xFFFF5277.toInt()
        canvas.drawCircle(cx, cy, r * 0.91f, paint)
        paint.strokeWidth = max(1f, r * 0.025f)
        paint.color = 0xFFE7C7D2.toInt()
        canvas.drawCircle(cx, cy, r * 0.79f, paint)

        val save = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(r * 0.72f / 50f, r * 0.72f / 50f)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF254238.toInt()
        val hair = Path().apply {
            moveTo(-32f, -16f); lineTo(-37f, -42f); lineTo(-17f, -34f)
            lineTo(-8f, -50f); lineTo(5f, -35f); lineTo(20f, -48f)
            lineTo(36f, -25f); lineTo(29f, -5f); close()
        }
        canvas.drawPath(hair, paint)
        paint.color = 0xFFF4E6E9.toInt()
        canvas.drawOval(RectF(-28f, -28f, 28f, 35f), paint)
        paint.color = 0xFF18111B.toInt()
        canvas.drawOval(RectF(-23f, -7f, -4f, 6f), paint)
        canvas.drawOval(RectF(4f, -7f, 23f, 6f), paint)
        paint.color = 0xFFFF4C70.toInt()
        canvas.drawCircle(-13f, 0f, 3f, paint)
        canvas.drawCircle(13f, 0f, 3f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0xFFB91F49.toInt()
        val smile = Path().apply {
            moveTo(-19f, 13f)
            cubicTo(-8f, 29f, 8f, 29f, 19f, 13f)
        }
        canvas.drawPath(smile, paint)
        canvas.restoreToCount(save)

        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        paint.textSize = r * 0.22f
        paint.color = Color.WHITE
        paint.setShadowLayer(r * 0.2f, 0f, 0f, 0xFFFF315B.toInt())
        canvas.drawText("NX", cx, cy + r * 0.65f, paint)
        paint.clearShadowLayer()
    }
}
