package com.arianx.launcher

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

/**
 * Original ARIAN X Joker cast: four illustrated, non-photorealistic character
 * portraits designed specifically for the Crimson/Noir interface.
 */
internal class JokerFamilyPortraitView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val density = resources.displayMetrics.density
    private val accents = intArrayOf(0xFFFF496B.toInt(), 0xFFE7A0B7.toInt(), 0xFF72E0A2.toInt(), 0xFFB88CFF.toInt())

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val centers = listOf(
            w * 0.18f to h * 0.34f,
            w * 0.48f to h * 0.34f,
            w * 0.18f to h * 0.76f,
            w * 0.48f to h * 0.76f
        )
        val radius = min(w * 0.135f, h * 0.205f).coerceAtLeast(18f * density)
        centers.forEachIndexed { index, c ->
            val (cx, cy) = c
            p.style = Paint.Style.FILL
            p.shader = RadialGradient(cx, cy, radius * 1.65f,
                intArrayOf(0x66FF426D, 0x223D8BBF, 0x00101828), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * 1.65f, p)
            p.shader = null
            p.color = 0xFF090812.toInt()
            canvas.drawCircle(cx, cy, radius * 1.12f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.4f * density
            p.color = accents[index]
            canvas.drawCircle(cx, cy, radius * 1.08f, p)
            p.strokeWidth = 0.8f * density
            p.color = 0xCCF6DCE5.toInt()
            canvas.drawCircle(cx, cy, radius * 0.98f, p)
            drawCharacter(canvas, cx, cy, radius * 0.88f, index)
            p.style = Paint.Style.FILL
            p.color = 0xFFE5C5D0.toInt()
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            p.textSize = 7.2f * density
            val tag = arrayOf("THE KING", "THE QUEEN", "THE HEIR", "THE SPARK")[index]
            canvas.drawText(tag, cx, cy + radius * 1.36f, p)
        }
    }

    private fun drawCharacter(canvas: Canvas, cx: Float, cy: Float, r: Float, type: Int) {
        val save = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(r / 50f, r / 50f)
        // Purple collar and shoulders.
        p.style = Paint.Style.FILL
        p.color = when (type) { 1 -> 0xFF4C1D45.toInt(); 2 -> 0xFF243E37.toInt(); 3 -> 0xFF44234B.toInt(); else -> 0xFF392044.toInt() }
        val shoulders = Path().apply {
            moveTo(-43f, 48f); lineTo(-35f, 24f); lineTo(-17f, 15f)
            lineTo(0f, 26f); lineTo(18f, 15f); lineTo(36f, 24f); lineTo(44f, 48f); close()
        }
        canvas.drawPath(shoulders, p)
        p.color = 0xFFB86A88.toInt()
        canvas.drawCircle(-23f, 32f, 2.5f, p)
        canvas.drawCircle(23f, 32f, 2.5f, p)

        // Hair silhouette, varied per character.
        p.color = when (type) { 1 -> 0xFF201321.toInt(); 3 -> 0xFF253B32.toInt(); else -> 0xFF1E342B.toInt() }
        when (type) {
            0 -> {
                val hair = Path().apply {
                    moveTo(-31f, -19f); lineTo(-35f, -42f); lineTo(-18f, -34f)
                    lineTo(-8f, -49f); lineTo(4f, -35f); lineTo(21f, -47f)
                    lineTo(34f, -25f); lineTo(29f, -8f); close()
                }
                canvas.drawPath(hair, p)
            }
            1 -> {
                canvas.drawOval(RectF(-39f, -42f, -15f, 39f), p)
                canvas.drawOval(RectF(15f, -42f, 39f, 39f), p)
                canvas.drawOval(RectF(-32f, -48f, 32f, -12f), p)
            }
            2 -> {
                val hair = Path().apply {
                    moveTo(-31f, -16f); lineTo(-40f, -38f); lineTo(-19f, -31f)
                    lineTo(-13f, -48f); lineTo(0f, -32f); lineTo(14f, -48f)
                    lineTo(19f, -29f); lineTo(39f, -39f); lineTo(29f, -7f); close()
                }
                canvas.drawPath(hair, p)
            }
            else -> {
                canvas.drawCircle(-23f, -35f, 15f, p)
                canvas.drawCircle(23f, -35f, 15f, p)
                canvas.drawOval(RectF(-29f, -43f, 29f, -9f), p)
                p.color = 0xFFFF5476.toInt()
                canvas.drawCircle(-23f, -35f, 5f, p)
                canvas.drawCircle(23f, -35f, 5f, p)
            }
        }

        // Porcelain face with sculpted jaw.
        p.color = when (type) { 1 -> 0xFFF4E4E8.toInt(); 3 -> 0xFFF2E5E8.toInt(); else -> 0xFFF5E8E8.toInt() }
        val face = Path().apply {
            moveTo(-27f, -22f); quadTo(-32f, 2f, -17f, 26f)
            quadTo(0f, 42f, 17f, 26f); quadTo(32f, 2f, 27f, -22f)
            quadTo(0f, -39f, -27f, -22f); close()
        }
        canvas.drawPath(face, p)

        // Dark theatrical eye paint.
        p.color = 0xFF17111C.toInt()
        canvas.drawOval(RectF(-24f, -9f, -4f, 5f), p)
        canvas.drawOval(RectF(4f, -9f, 24f, 5f), p)
        p.color = 0xFFFF496B.toInt()
        canvas.drawCircle(-13f, -2f, 3f, p)
        canvas.drawCircle(13f, -2f, 3f, p)
        p.color = 0xFF1B1520.toInt()
        p.strokeWidth = 2.1f
        p.style = Paint.Style.STROKE
        canvas.drawLine(-20f, -13f, -5f, -16f, p)
        canvas.drawLine(5f, -16f, 20f, -13f, p)

        // Signature red smile, unique shape for each portrait.
        p.color = 0xFFB51F48.toInt()
        p.style = Paint.Style.STROKE
        p.strokeWidth = if (type == 2) 5f else 4f
        p.strokeCap = Paint.Cap.ROUND
        val grin = Path().apply {
            moveTo(-19f, 13f)
            if (type == 1) {
                cubicTo(-10f, 29f, 10f, 29f, 19f, 13f)
            } else if (type == 3) {
                cubicTo(-10f, 25f, 10f, 25f, 19f, 13f)
            } else {
                cubicTo(-8f, 31f, 9f, 29f, 19f, 12f)
            }
        }
        canvas.drawPath(grin, p)
        p.style = Paint.Style.FILL
        p.color = 0xFFFF6B86.toInt()
        canvas.drawCircle(-19f, 13f, 2.2f, p)
        canvas.drawCircle(19f, 13f, 2.2f, p)

        // Small metallic costume detail.
        p.color = 0xFFE5B5C4.toInt()
        canvas.drawCircle(0f, 39f, 3f, p)
        p.color = 0xFFFF496B.toInt()
        canvas.drawCircle(0f, 39f, 1.3f, p)
        canvas.restoreToCount(save)
    }
}

/** Compact signature portrait used as the ARIAN X / NX identity mark. */
internal class JokerCoreView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) * 0.45f
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.5f,
            intArrayOf(0x99FF456B.toInt(), 0x333A1830, 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 1.5f, p)
        p.shader = null
        p.color = 0xFF080812.toInt()
        canvas.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1.5f, r * 0.08f)
        p.color = 0xFFFF5277.toInt()
        canvas.drawCircle(cx, cy, r * 0.91f, p)
        p.strokeWidth = max(1f, r * 0.025f)
        p.color = 0xFFE7C7D2.toInt()
        canvas.drawCircle(cx, cy, r * 0.79f, p)
        val save = canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(r * 0.72f / 50f, r * 0.72f / 50f)
        // Hair crest.
        p.style = Paint.Style.FILL
        p.color = 0xFF254238.toInt()
        val hair = Path().apply {
            moveTo(-32f, -16f); lineTo(-37f, -42f); lineTo(-17f, -34f)
            lineTo(-8f, -50f); lineTo(5f, -35f); lineTo(20f, -48f)
            lineTo(36f, -25f); lineTo(29f, -5f); close()
        }
        canvas.drawPath(hair, p)
        p.color = 0xFFF4E6E9.toInt()
        canvas.drawOval(RectF(-28f, -28f, 28f, 35f), p)
        p.color = 0xFF18111B.toInt()
        canvas.drawOval(RectF(-23f, -7f, -4f, 6f), p)
        canvas.drawOval(RectF(4f, -7f, 23f, 6f), p)
        p.color = 0xFFFF4C70.toInt()
        canvas.drawCircle(-13f, 0f, 3f, p)
        canvas.drawCircle(13f, 0f, 3f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.strokeCap = Paint.Cap.ROUND
        p.color = 0xFFB91F49.toInt()
        val smile = Path().apply { moveTo(-19f, 13f); cubicTo(-8f, 29f, 8f, 29f, 19f, 13f) }
        canvas.drawPath(smile, p)
        canvas.restoreToCount(save)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        p.textSize = r * 0.22f
        p.color = Color.WHITE
        p.setShadowLayer(r * 0.2f, 0f, 0f, 0xFFFF315B.toInt())
        canvas.drawText("NX", cx, cy + r * 0.65f, p)
        p.clearShadowLayer()
    }
}
