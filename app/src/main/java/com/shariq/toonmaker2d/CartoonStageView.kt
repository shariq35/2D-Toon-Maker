package com.shariq.toonmaker2d

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

class CartoonStageView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Action { IDLE, WALK, WAVE, JUMP, TALK }

    var charX = 0.50f
    var charY = 0.65f
    var flip = false
    var action = Action.IDLE
    var isVertical916 = false // false = 16:9, true = 9:16
    var micAmplitude = 0f
    var isRecording = false

    private var dragging = false
    private var tick = 0f
    private val stageRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#334155")
    }

        // Safe Memory-Efficient Bitmap Loader (Never Crashes on HD Images)
    private fun loadSafeBitmap(resId: Int, reqSize: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, resId, opts)
            var scale = 1
            while (opts.outWidth / scale > reqSize || opts.outHeight / scale > reqSize) {
                scale *= 2
            }
            val finalOpts = BitmapFactory.Options().apply { inSampleSize = scale }
            BitmapFactory.decodeResource(resources, resId, finalOpts)
        } catch (e: Exception) {
            null
        }
    }

    private val bgBmp = loadSafeBitmap(R.drawable.bg, 800)
    private val head1Bmp = loadSafeBitmap(R.drawable.boy_head1, 300)
    private val head2Bmp = loadSafeBitmap(R.drawable.boy_head2, 300)
    private val bodyBmp = loadSafeBitmap(R.drawable.boy_body, 400)
    private val armBmp = loadSafeBitmap(R.drawable.boy_arm, 300)
    private val legBmp = loadSafeBitmap(R.drawable.boy_leg, 400)

    private val loopRunnable = object : Runnable {
        override fun run() {
            tick += 0.14f
            if (action == Action.WALK) {
                charX += if (flip) -0.0045f else 0.0045f
                if (charX < 0.14f) flip = false
                if (charX > 0.86f) flip = true
            }
            invalidate()
            postDelayed(this, 16L) // 60 FPS Smooth Loop
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(loopRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(loopRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.parseColor("#020617"))

        // Calculate 16:9 or 9:16 Stage Box
        val ratio = if (isVertical916) (9f / 16f) else (16f / 9f)
        var sw = width.toFloat()
        var sh = sw / ratio
        if (sh > height) {
            sh = height.toFloat()
            sw = sh * ratio
        }
        val left = (width - sw) / 2f
        val top = (height - sh) / 2f
        stageRect.set(left, top, left + sw, top + sh)

        canvas.save()
        canvas.clipRect(stageRect)

        // 1. Draw Background Image
        if (bgBmp != null) {
            val scale = maxOf(sw / bgBmp.width, sh / bgBmp.height)
            val bw = bgBmp.width * scale
            val bh = bgBmp.height * scale
            val bx = stageRect.left + (sw - bw) / 2f
            val by = stageRect.top + (sh - bh) / 2f
            canvas.drawBitmap(bgBmp, null, RectF(bx, by, bx + bw, by + bh), paint)
        }

        // 2. Draw Bone-Rigged Character
        drawRiggedBoy(canvas, stageRect)

        // 3. Watermark
        paint.color = Color.argb(190, 255, 255, 255)
        paint.textSize = sw * 0.026f
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("2D Toon Maker", stageRect.right - 16f, stageRect.bottom - 14f, paint)

        canvas.restore()
        canvas.drawRect(stageRect, borderPaint)
    }

    private fun drawRiggedBoy(canvas: Canvas, rect: RectF) {
        val cx = rect.left + charX * rect.width()
        val cy = rect.top + charY * rect.height()
        val charH = rect.height() * 0.56f

        var legL = 0f
        var legR = 0f
        var armL = 0f
        var armR = 0f
        var bounce = 0f
        var headTilt = 0f
        val isTalking = (action == Action.TALK || micAmplitude > 12f)

        when (action) {
            Action.WALK -> {
                legL = sin(tick * 1.1f) * 22f
                legR = -legL
                armL = -legL * 0.8f
                armR = legL * 0.8f
                bounce = abs(sin(tick * 1.1f)) * (-charH * 0.025f)
            }
            Action.JUMP -> {
                bounce = -abs(sin(tick * 1.5f)) * (charH * 0.22f)
                armR = -125f
                armL = 125f
            }
            Action.WAVE -> {
                armR = -135f + sin(tick * 2.2f) * 20f
            }
            else -> {
                bounce = sin(tick * 0.6f) * (charH * 0.008f)
            }
        }

        if (isTalking) {
            headTilt = sin(tick * 2.5f) * 4f
            armR += sin(tick * 1.8f) * 8f
        }

        canvas.save()
        canvas.translate(cx, cy + bounce)
        if (flip) canvas.scale(-1f, 1f)

                // Ground Shadow
        paint.color = Color.argb(75, 0, 0, 0)
        canvas.drawOval(-charH * 0.16f, charH * 0.44f - bounce, charH * 0.16f, charH * 0.49f - bounce, paint)

        // 100% Solid Opacity (ताकि लड़का धुंधला न दिखे)
        paint.alpha = 255

        // 1. Back Arm (Left - कंधे से जुड़ा हुआ)
        drawPart(canvas, armBmp, -charH * 0.06f, -charH * 0.24f, armL, charH * 0.34f, 0.5f, 0.10f)

        // 2. Back Leg & 3. Front Leg (कमर के अंदर जुड़े हुए)
        drawPart(canvas, legBmp, -charH * 0.035f, -charH * 0.04f, legL, charH * 0.48f, 0.5f, 0.06f)
        drawPart(canvas, legBmp, charH * 0.035f, -charH * 0.04f, legR, charH * 0.48f, 0.5f, 0.06f)

        // 4. Torso (पीली हुडी बीच में)
        drawPart(canvas, bodyBmp, 0f, -charH * 0.15f, 0f, charH * 0.38f, 0.5f, 0.5f)

        // 5. Front Arm (Right - कंधे से जुड़ा हुआ)
        drawPart(canvas, armBmp, charH * 0.06f, -charH * 0.24f, armR, charH * 0.34f, 0.5f, 0.10f)

        // 6. Head (कॉलर पर बिल्कुल सटा हुआ)
        val mouthOpen = isTalking && (if (micAmplitude > 12f) (tick.toInt() % 4 < 2) else (sin(tick * 2.8f) > 0))
        val activeHead = if (mouthOpen) head2Bmp else head1Bmp
        drawPart(canvas, activeHead, 0f, -charH * 0.28f, headTilt, charH * 0.32f, 0.5f, 0.90f)

        canvas.restore()

        // Drag Indicator (Hidden while recording)
        if (!isRecording) {
            paint.color = Color.argb(210, 250, 204, 21)
            canvas.drawCircle(cx, cy - charH * 0.1f, 18f, paint)
        }
    }

    private fun drawPart(canvas: Canvas, bmp: Bitmap?, jx: Float, jy: Float, angle: Float, targetH: Float, px: Float, py: Float) {
        if (bmp == null) return
        val w = targetH * (bmp.width.toFloat() / bmp.height.toFloat())
        canvas.save()
        canvas.translate(jx, jy)
        canvas.rotate(angle)
        canvas.drawBitmap(bmp, null, RectF(-w * px, -targetH * py, w * (1f - px), targetH * (1f - py)), paint)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (stageRect.width() <= 0) return false
        val nx = ((event.x - stageRect.left) / stageRect.width()).coerceIn(0.12f, 0.88f)
        val ny = ((event.y - stageRect.top) / stageRect.height()).coerceIn(0.35f, 0.85f)
        when (event.action) {
            MotionEvent.ACTION_DOWN -> if (abs(nx - charX) < 0.15f && abs(ny - charY) < 0.28f) dragging = true
            MotionEvent.ACTION_MOVE -> if (dragging) { charX = nx; charY = ny; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }

    fun captureCurrentFrame(): Bitmap {
        val w = stageRect.width().toInt().coerceAtLeast(1)
        val h = stageRect.height().toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(-stageRect.left, -stageRect.top)
        draw(c)
        return bmp
    }
}
