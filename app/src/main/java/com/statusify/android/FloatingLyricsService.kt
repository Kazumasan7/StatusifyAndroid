package com.statusify.android

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatingLyricsService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wm: WindowManager? = null
    private var labelView: TextView? = null
    private var bgDrawable: GradientDrawable? = null
    private lateinit var store: SettingsStore

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        store = SettingsStore(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val padH = dp(16)
        val padV = dp(10)
        val bg = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
        }
        bgDrawable = bg

        val tv = TextView(this).apply {
            text = "Statusify Lyrics"
            setTextColor(Color.WHITE)
            setPadding(padH, padV, padH, padV)
            background = bg
            maxLines = 2
        }
        applyOverlayStyle(tv)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(120)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        tv.setOnTouchListener { _, event ->
            if (store.overlayLocked) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    wm?.updateViewLayout(tv, params)
                    true
                }
                else -> false
            }
        }

        wm?.addView(tv, params)
        labelView = tv

        scope.launch {
            StatusifyService.status.collectLatest { st ->
                applyOverlayStyle(tv)
                tv.text = st.currentLyric.ifBlank { st.trackTitle.ifBlank { "♪" } }
            }
        }
    }

    private fun applyOverlayStyle(tv: TextView) {
        val alphaInt = (store.overlayAlpha.coerceIn(0.25f, 1f) * 255f).toInt().coerceIn(64, 255)
        bgDrawable?.apply {
            setColor(Color.argb(alphaInt, 18, 18, 24))
            setStroke(dp(1), Color.argb((alphaInt * 0.55f).toInt(), 255, 255, 255))
        }
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, store.overlayTextSizeSp.coerceIn(11f, 26f))
    }

    override fun onDestroy() {
        scope.cancel()
        labelView?.let { runCatching { wm?.removeView(it) } }
        labelView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
