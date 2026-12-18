package com.nexus.touch

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*

class TouchService : AccessibilityService() {
    companion object { var instance: TouchService? = null }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private lateinit var status: TextView
    private val markers = mutableListOf<TextView>()
    private var points = mutableListOf<Point>()
    private var batches = listOf<List<PointF>>()
    private var visible = true
    private var running = false
    private var paused = false
    private var run = 0
    private var batch = 0
    private var cycle = 0
    private var reps = 1
    private var delay = 100L
    private var ok = 0
    private var failed = 0
    private var active = 0
    private var started = 0L
    private var cycleMs = 0L
    private var hold = 1L
    private var waitMs = 0L
    private var limit = 0L
    private var deadline = 0L

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        rebuild()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun params(w: Int, h: Int) = WindowManager.LayoutParams(w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun drag(handle: View, window: View, p: WindowManager.LayoutParams, done: () -> Unit = {}) {
        var dx = 0f
        var dy = 0f
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = p.x - e.rawX; dy = p.y - e.rawY }
                MotionEvent.ACTION_MOVE -> {
                    p.x = (e.rawX + dx).toInt()
                    p.y = (e.rawY + dy).toInt()
                    wm.updateViewLayout(window, p)
                }
                MotionEvent.ACTION_UP -> done()
            }
            true
        }
    }

    fun rebuild() {
        stop()
        panel?.let { wm.removeView(it) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEE18181E.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        status = TextView(this).apply { setTextColor(Color.CYAN); textSize = 12f; setPadding(dp(8), dp(4), dp(8), dp(4)) }
        val bar = LinearLayout(this)
        val p = params(-2, -2).apply { y = dp(40) }
        val handle = TextView(this).apply { text = "⠿"; textSize = 24f; setTextColor(0xFFB388FF.toInt()); setPadding(dp(12), 0, dp(12), 0) }
        bar.addView(handle)
        drag(handle, box, p)
        for ((t, a) in listOf<Pair<String, () -> Unit>>("▶" to ::start, "⏸" to ::pause, "⏹" to ::stop, "👁" to ::toggleMarkers))
            bar.addView(Button(this).apply { text = t; setOnClickListener { a() } }, dp(64), dp(48))
        box.addView(bar)
        box.addView(status, dp(300), -2)
        panel = box
        wm.addView(box, p)
        reload()
    }

    fun reload() {
        stop()
        markers.forEach { wm.removeView(it) }
        markers.clear()
        points = Store.load(this)
        val size = dp(28)
        points.forEachIndexed { i, pt ->
            val m = TextView(this).apply {
                text = "${i + 1}"
                textSize = 11f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (pt.on) 0xCC7C4DFF.toInt() else 0x88555555.toInt())
                    setStroke(dp(1), Color.CYAN)
                }
                visibility = if (visible) View.VISIBLE else View.GONE
            }
            val p = params(size, size).apply { x = pt.x - size / 2; y = pt.y - size / 2 }
            drag(m, m, p) { pt.x = p.x + size / 2; pt.y = p.y + size / 2; Store.save(this, points) }
            markers.add(m)
            wm.addView(m, p)
        }
        show()
    }

    fun toggleMarkers() {
        visible = !visible
        markers.forEach { it.visibility = if (visible) View.VISIBLE else View.GONE }
    }

    private fun touchable(on: Boolean) = markers.forEach {
        val p = it.layoutParams as WindowManager.LayoutParams
        p.flags = if (on) p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        wm.updateViewLayout(it, p)
    }

    private fun show() {
        val s = Store.localized(this)
        status.text = s.getString(R.string.status, cycle, if (reps == Int.MAX_VALUE) "∞" else reps, active, ok, failed, cycleMs.toInt())
    }

    private fun start() {
        if (running) return
        val fresh = !paused
        if (fresh) {
            val at = IntArray(2)
            panel!!.getLocationOnScreen(at)
            val blocked = Rect(at[0], at[1], at[0] + panel!!.width, at[1] + panel!!.height)
            val m = resources.displayMetrics
            // Points under the panel or off screen are skipped, so "active" shows what is really sent.
            val targets = points.filter {
                it.on && it.x >= 0 && it.y >= 0 && it.x < m.widthPixels * 1.2 && it.y < m.heightPixels * 1.2
                    && !blocked.contains(it.x, it.y)
            }.map { PointF(it.x.toFloat(), it.y.toFloat()) }
            active = targets.size
            batches = targets.chunked(GestureDescription.getMaxStrokeCount())
            val pr = Store.prefs(this)
            reps = pr.getInt("reps", 1).let { if (it == 0) Int.MAX_VALUE else it }
            delay = pr.getInt("delay", 100).coerceAtLeast(1).toLong()
            hold = pr.getInt("hold", 1).coerceAtLeast(1).toLong()
            waitMs = pr.getInt("wait", 0) * 1000L
            limit = pr.getInt("mins", 0) * 60000L
            batch = 0; cycle = 0; ok = 0; failed = 0; cycleMs = 0
        }
        show()
        if (batches.isEmpty()) return
        running = true
        paused = false
        touchable(false)
        val id = ++run
        if (fresh) deadline = if (limit > 0) SystemClock.uptimeMillis() + waitMs + limit else 0L
        handler.postDelayed({ send(id) }, 300 + if (fresh) waitMs else 0L)
    }

    private fun send(id: Int) {
        if (!running || id != run) return
        if (batch == 0) started = SystemClock.uptimeMillis()
        val g = GestureDescription.Builder()
        batches[batch].forEach {
            g.addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(it.x, it.y) }, 0, hold))
        }
        val accepted = dispatchGesture(g.build(), object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription) { if (id == run) { ok++; advance(id) } }
            override fun onCancelled(d: GestureDescription) { if (id == run) { failed++; advance(id) } }
        }, null)
        if (!accepted) { failed++; advance(id) }
    }

    private fun advance(id: Int) {
        batch++
        if (batch < batches.size) { handler.post { send(id) }; return }
        batch = 0
        cycle++
        cycleMs = SystemClock.uptimeMillis() - started
        show()
        if (cycle >= reps || (deadline > 0 && SystemClock.uptimeMillis() > deadline)) stop() else handler.postDelayed({ send(id) }, delay)
    }

    private fun pause() {
        if (!running) return
        running = false
        paused = true
        run++
        touchable(true)
        show()
    }

    private fun stop() {
        running = false
        paused = false
        run++
        if (panel != null) {
            touchable(true)
            show()
            if (cycle > 0) Store.prefs(this).edit().putString("last", status.text.toString()).apply()
        }
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (running && e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) { stop(); return true }
        return false
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() = stop()

    override fun onDestroy() {
        running = false
        run++
        instance = null
        markers.forEach { wm.removeView(it) }
        panel?.let { wm.removeView(it) }
        super.onDestroy()
    }
}
