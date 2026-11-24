package com.decisionmate.app

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreenViewProvider
import kotlin.math.roundToInt

internal fun animateLaunchExit(splash: SplashScreenViewProvider) {
    val window = splash.view as? ViewGroup
    val icon = splash.iconView
    if (window == null || icon.width == 0 || !ValueAnimator.areAnimatorsEnabled()) {
        splash.remove()
        return
    }

    // 以系统图标为基准定位星光和文字，兼容不同尺寸的启动窗口。
    val density = window.resources.displayMetrics.density
    val windowLocation = IntArray(2).also(window::getLocationOnScreen)
    val iconLocation = IntArray(2).also(icon::getLocationOnScreen)
    val centerX = iconLocation[0] - windowLocation[0] + icon.width / 2
    val centerY = iconLocation[1] - windowLocation[1] + icon.height / 2
    val sparkleSize = (36 * density).roundToInt()
    val sparkle = LaunchSparkles(window.context).apply {
        val left = centerX + (51 * density).roundToInt()
        val top = centerY - (90 * density).roundToInt()
        layout(left, top, left + sparkleSize, top + sparkleSize)
        alpha = 0f
        scaleX = 0.65f
        scaleY = 0.65f
    }
    val wordmark = TextView(window.context).apply {
        setText(R.string.brand_name)
        textSize = 24f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(Color.rgb(255, 246, 233))
        gravity = Gravity.CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        measure(View.MeasureSpec.makeMeasureSpec(window.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val top = (centerY + 77 * density).roundToInt().coerceIn(0, (window.height - measuredHeight).coerceAtLeast(0))
        layout(0, top, window.width, top + measuredHeight)
        alpha = 0f
        translationY = 7 * density
    }
    window.overlay.add(sparkle)
    window.overlay.add(wordmark)

    // 直接移动系统图标，保留初始帧的位置和大小。
    ObjectAnimator.ofFloat(icon, View.TRANSLATION_Y, 0f, -13f * density, 0f, -2f * density, 0f).apply {
        duration = 530
        start()
    }
    ObjectAnimator.ofFloat(icon, View.ROTATION, 0f, -7f, 3f, 0f).apply {
        duration = 495
        start()
    }
    sparkle.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(145).setDuration(260)
        .setInterpolator(DecelerateInterpolator()).start()
    wordmark.animate().alpha(1f).translationY(0f).setStartDelay(230).setDuration(280)
        .setInterpolator(DecelerateInterpolator()).start()
    ObjectAnimator.ofFloat(window, View.ALPHA, 1f, 0f).apply {
        startDelay = 620
        duration = 200
        doOnEnd {
            window.overlay.remove(sparkle)
            window.overlay.remove(wordmark)
            splash.remove()
        }
        start()
    }
}

private class LaunchSparkles(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 181, 144) }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawStar(canvas, width * 0.32f, height * 0.66f, width * 0.27f)
        drawStar(canvas, width * 0.78f, height * 0.24f, width * 0.16f)
    }

    private fun drawStar(canvas: Canvas, x: Float, y: Float, radius: Float) {
        val waist = radius * 0.23f
        path.reset()
        path.moveTo(x, y - radius)
        path.quadTo(x + waist, y - waist, x + radius, y)
        path.quadTo(x + waist, y + waist, x, y + radius)
        path.quadTo(x - waist, y + waist, x - radius, y)
        path.quadTo(x - waist, y - waist, x, y - radius)
        path.close()
        canvas.drawPath(path, paint)
    }
}
