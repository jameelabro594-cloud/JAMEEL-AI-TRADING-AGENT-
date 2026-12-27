package com.agent.trader.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.TextView
import com.agent.trader.ai.Agent
import kotlin.math.abs

class FloatingAgentService : Service() {
    private var bubble: TextView? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        Agent.init(this)
        val wm = getSystemService(WindowManager::class.java)
        val size = (64 * resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.y = 300
        val v = TextView(this).apply {
            text = "Scan"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(255, 196, 61)) }
        }
        var x = 0f; var y = 0f; var sx = 0; var sy = 0
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x = e.rawX; y = e.rawY; sx = lp.x; sy = lp.y }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - x).toInt()
                    lp.y = sy + (e.rawY - y).toInt()
                    wm.updateViewLayout(v, lp)
                }
                MotionEvent.ACTION_UP -> if (abs(e.rawX - x) < 15 && abs(e.rawY - y) < 15) {
                    v.visibility = View.INVISIBLE
                    Agent.analyze(this, 400) { v.visibility = View.VISIBLE }
                }
            }
            true
        }
        wm.addView(v, lp)
        bubble = v
    }

    override fun onDestroy() {
        bubble?.let { getSystemService(WindowManager::class.java).removeView(it) }
        super.onDestroy()
    }
}
