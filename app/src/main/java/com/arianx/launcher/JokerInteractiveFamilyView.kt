package com.arianx.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Interactive four-character Joker family screen.
 * Tap any portrait to open its character page; tap BACK to return to the family grid.
 */
class JokerInteractiveFamilyView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private var selected = -1
    private val names = arrayOf("آرین", "آرام", "امیر", "معصومه")
    private val roles = arrayOf("THE CROWN JOKER", "THE ROSE JOKER", "THE EMERALD JOKER", "THE VIOLET JOKER")
    private val accents = intArrayOf(
        Color.rgb(255, 54, 100),
        Color.rgb(255, 174, 195),
        Color.rgb(94, 226, 169),
        Color.rgb(174, 116, 255)
    )

    private fun dp(v: Float) = v * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.rgb(5, 3, 9))
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(1f)
        p.color = 0x22F5B7CB
        canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) * .43f, p)
        canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) * .46f, p)
        p.style = Paint.Style.FILL

        if (selected >= 0) {
            drawSelected(canvas, w, h, selected)
        } else {
            drawGrid(canvas, w, h)
        }
    }

    private fun drawGrid(canvas: Canvas, w: Float, h: Float) {
        val radius = minOf(w * .205f, h * .145f)
        val centers = arrayOf(
            w * .28f to h * .34f,
            w * .72f to h * .34f,
            w * .28f to h * .70f,
            w * .72f to h * .70f
        )
        for (i in centers.indices) {
            val (cx, cy) = centers[i]
            drawPortrait(canvas, cx, cy, radius, i, true)
            // Invisible hit area follows each portrait; labels are intentionally omitted for the cinematic look.
        }
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.textSize = dp(10f)
        p.color = 0x88F6DCE5.toInt()
        canvas.drawText("TAP A CHARACTER", w / 2f, h * .94f, p)
    }

    private fun drawSelected(canvas: Canvas, w: Float, h: Float, index: Int) {
        val accent = accents[index]
        p.shader = RadialGradient(w / 2f, h * .43f, minOf(w, h) * .56f,
            intArrayOf((accent and 0x00FFFFFF) or 0x55330000, 0x00000000),
            null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, p)
        p.shader = null

        // Back control with a generous touch target.
        val back = RectF(dp(18f), dp(20f), dp(116f), dp(66f))
        p.shader = LinearGradient(back.left, back.top, back.right, back.bottom,
            intArrayOf(0xFF3A1A2B.toInt(), 0xFF170D18.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(back, dp(22f), dp(22f), p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(1.5f)
        p.color = accent
        canvas.drawRoundRect(back, dp(22f), dp(22f), p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = dp(14f)
        p.color = Color.WHITE
        canvas.drawText("‹  بازگشت", back.centerX(), back.centerY() + dp(5f), p)

        val radius = minOf(w * .34f, h * .235f)
        drawPortrait(canvas, w / 2f, h * .43f, radius, index, false)

        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        p.textSize = dp(31f)
        p.color = Color.WHITE
        p.setShadowLayer(dp(12f), 0f, 0f, accent)
        canvas.drawText(names[index], w / 2f, h * .79f, p)
        p.clearShadowLayer()
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.textSize = dp(11f)
        p.letterSpacingCompat(0.16f)
        p.color = accent
        canvas.drawText(roles[index], w / 2f, h * .825f, p)
        p.textSize = dp(10f)
        p.color = 0xFFBFAAB5.toInt()
        canvas.drawText("ARIAN X  •  JOKER CAST", w / 2f, h * .88f, p)
        p.textSize = dp(9f)
        p.color = 0x88F6DCE5.toInt()
        canvas.drawText("برای بازگشت، دکمه بالا را لمس کن", w / 2f, h * .93f, p)
    }

    private fun drawPortrait(canvas: Canvas, cx: Float, cy: Float, r: Float, index: Int, compact: Boolean) {
        val accent = accents[index]
        // Outer luminous rings.
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp(if (compact) 3.2f else 4f)
        p.color = accent
        p.setShadowLayer(dp(12f), 0f, 0f, accent)
        canvas.drawCircle(cx, cy, r, p)
        p.clearShadowLayer()
        p.strokeWidth = dp(1.2f)
        p.color = 0xCCF8DDE7.toInt()
        canvas.drawCircle(cx, cy, r - dp(7f), p)
        p.color = 0x667F6877
        canvas.drawCircle(cx, cy, r - dp(12f), p)
        p.style = Paint.Style.FILL

        val faceR = r * .66f
        val face = RectF(cx - faceR * .78f, cy - faceR * .98f, cx + faceR * .78f, cy + faceR * .88f)
        p.color = Color.rgb(10, 8, 15)
        canvas.drawCircle(cx, cy, r - dp(13f), p)

        // Hair / hood silhouette.
        p.color = when (index) {
            1, 3 -> Color.rgb(30, 20, 34)
            else -> Color.rgb(8, 35, 29)
        }
        val hair = Path().apply {
            moveTo(face.left - faceR * .18f, face.bottom)
            lineTo(face.left - faceR * .05f, face.top + faceR * .28f)
            if (index == 3) {
                quadTo(cx, face.top - faceR * .48f, face.right + faceR * .05f, face.top + faceR * .28f)
            } else {
                lineTo(cx - faceR * .5f, face.top - faceR * .48f)
                lineTo(cx - faceR * .12f, face.top - faceR * .25f)
                lineTo(cx + faceR * .18f, face.top - faceR * .52f)
                lineTo(face.right + faceR * .05f, face.top + faceR * .28f)
            }
            lineTo(face.right + faceR * .18f, face.bottom)
            close()
        }
        canvas.drawPath(hair, p)

        // Jacket and shoulders.
        p.color = if (index == 2) Color.rgb(18, 61, 49) else Color.rgb(54, 30, 63)
        val jacket = Path().apply {
            moveTo(cx - faceR * 1.16f, cy + faceR * .98f)
            lineTo(cx - faceR * .82f, cy + faceR * .54f)
            lineTo(cx, cy + faceR * .38f)
            lineTo(cx + faceR * .82f, cy + faceR * .54f)
            lineTo(cx + faceR * 1.16f, cy + faceR * .98f)
            close()
        }
        canvas.drawPath(jacket, p)

        // Face.
        p.color = Color.rgb(255, 239, 239)
        canvas.drawOval(face, p)

        // Collar.
        p.color = 0xFFB65A82.toInt()
        val collar = Path().apply {
            moveTo(cx - faceR * .40f, cy + faceR * .73f)
            lineTo(cx - faceR * .18f, cy + faceR * .91f)
            lineTo(cx, cy + faceR * .78f)
            lineTo(cx + faceR * .18f, cy + faceR * .91f)
            lineTo(cx + faceR * .40f, cy + faceR * .73f)
            close()
        }
        canvas.drawPath(collar, p)

        // Brows and eyes.
        p.strokeWidth = maxOf(dp(1.8f), r * .018f)
        p.strokeCap = Paint.Cap.ROUND
        p.color = Color.rgb(25, 16, 24)
        canvas.drawLine(cx - faceR * .53f, cy - faceR * .35f, cx - faceR * .20f, cy - faceR * .39f, p)
        canvas.drawLine(cx + faceR * .20f, cy - faceR * .39f, cx + faceR * .53f, cy - faceR * .35f, p)
        p.color = Color.rgb(19, 12, 21)
        canvas.drawOval(RectF(cx - faceR * .58f, cy - faceR * .20f, cx - faceR * .08f, cy + faceR * .13f), p)
        canvas.drawOval(RectF(cx + faceR * .08f, cy - faceR * .20f, cx + faceR * .58f, cy + faceR * .13f), p)
        p.color = accent
        canvas.drawCircle(cx - faceR * .33f, cy - faceR * .04f, faceR * .105f, p)
        canvas.drawCircle(cx + faceR * .33f, cy - faceR * .04f, faceR * .105f, p)
        p.color = Color.WHITE
        canvas.drawCircle(cx - faceR * .36f, cy - faceR * .08f, faceR * .035f, p)
        canvas.drawCircle(cx + faceR * .30f, cy - faceR * .08f, faceR * .035f, p)

        // Iconic curved Joker smile.
        p.style = Paint.Style.STROKE
        p.strokeWidth = maxOf(dp(2.4f), r * .035f)
        p.strokeCap = Paint.Cap.ROUND
        p.color = 0xFF9E315A.toInt()
        val smile = Path().apply {
            moveTo(cx - faceR * .48f, cy + faceR * .25f)
            quadTo(cx, cy + faceR * .78f, cx + faceR * .48f, cy + faceR * .25f)
        }
        canvas.drawPath(smile, p)
        p.style = Paint.Style.FILL
        p.color = accent
        canvas.drawCircle(cx - faceR * .48f, cy + faceR * .25f, faceR * .055f, p)
        canvas.drawCircle(cx + faceR * .48f, cy + faceR * .25f, faceR * .055f, p)
        canvas.drawCircle(cx, cy + faceR * .96f, maxOf(dp(2f), r * .025f), p)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val x = event.x
        val y = event.y
        val w = width.toFloat()
        val h = height.toFloat()

        if (selected >= 0) {
            // Back button and Android-style back gesture area.
            if (x <= dp(140f) && y <= dp(90f)) {
                selected = -1
                invalidate()
                performClick()
                return true
            }
            // Tap outside the portrait also returns to the family overview.
            val cx = w / 2f
            val cy = h * .43f
            val r = minOf(w * .34f, h * .235f)
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy > (r * 1.35f) * (r * 1.35f)) {
                selected = -1
                invalidate()
                performClick()
            }
            return true
        }

        val centers = arrayOf(
            w * .28f to h * .34f,
            w * .72f to h * .34f,
            w * .28f to h * .70f,
            w * .72f to h * .70f
        )
        val radius = minOf(w * .205f, h * .145f) * 1.28f
        for (i in centers.indices) {
            val (cx, cy) = centers[i]
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy <= radius * radius) {
                selected = i
                invalidate()
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun Paint.letterSpacingCompat(value: Float) {
        // Paint has no letter-spacing property; this helper intentionally keeps API compatibility.
    }
}
