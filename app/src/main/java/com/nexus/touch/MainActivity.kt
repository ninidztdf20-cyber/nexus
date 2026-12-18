package com.nexus.touch

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    private var points = mutableListOf<Point>()
    private lateinit var box: LinearLayout

    override fun attachBaseContext(c: Context) = super.attachBaseContext(Store.localized(c))
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (!Store.prefs(this).getBoolean("agreed", false)) AlertDialog.Builder(this)
            .setCancelable(false)
            .setMessage(R.string.disc)
            .setPositiveButton(R.string.agree) { _, _ -> Store.prefs(this).edit().putBoolean("agreed", true).apply() }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .show()
    }

    override fun onResume() { super.onResume(); render() }

    private fun commit() {
        Store.save(this, points)
        TouchService.instance?.reload()
        render()
    }

    private fun row() = LinearLayout(this).also { box.addView(it) }

    private fun LinearLayout.button(text: String, action: () -> Unit) {
        addView(Button(context).apply {
            this.text = text
            setTextColor(Color.CYAN)
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun LinearLayout.number(key: String, def: Int): EditText {
        val e = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(Store.prefs(context).getInt(key, def).toString())
        }
        addView(e, LinearLayout.LayoutParams(0, -2, 1f))
        return e
    }

    private fun label(t: String) = box.addView(TextView(this).apply {
        text = t
        setTextColor(0xFFB388FF.toInt())
        textSize = 16f
        setPadding(0, 16, 0, 8)
    })

    private fun render() {
        points = Store.load(this)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 48)
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(0xFF121216.toInt())
            layoutDirection = resources.configuration.layoutDirection
            addView(box)
        })
        label("NEXUS MULTI-TOUCH PRO")
        row().apply {
            for (l in listOf("ar", "en", "fr")) button(l.uppercase()) {
                Store.prefs(context).edit().putString("lang", l).apply()
                TouchService.instance?.rebuild()
                recreate()
            }
        }
        row().button(getString(R.string.enable)) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        label(getString(R.string.note))
        Store.prefs(this).getString("last", null)?.let { label(getString(R.string.last) + ": " + it) }
        label(getString(R.string.reps) + " (0 = ∞) / " + getString(R.string.delay) + " / " + getString(R.string.hold))
        var f = listOf<EditText>()
        row().apply { f = listOf(number("reps", 1), number("delay", 100), number("hold", 1)) }
        label(getString(R.string.wait) + " / " + getString(R.string.mins) + " (0 = ∞)")
        row().apply {
            f = f + listOf(number("wait", 0), number("mins", 0))
            button(getString(R.string.apply)) {
                val k = listOf("reps", "delay", "hold", "wait", "mins")
                val max = listOf(100000, 60000, 5000, 60, 1440)
                val ed = Store.prefs(context).edit()
                k.indices.forEach { ed.putInt(k[it], (f[it].text.toString().toIntOrNull() ?: 0).coerceIn(0, max[it])) }
                ed.apply()
            }
        }
        row().apply {
            button(getString(R.string.add)) { if (points.size < 100) points.add(Point(300, 600)); commit() }
            button(getString(R.string.grid)) {
                val m = resources.displayMetrics
                points = MutableList(100) {
                    Point((it % 10 * 2 + 1) * m.widthPixels / 20, m.heightPixels / 5 + it / 10 * m.heightPixels / 14)
                }
                commit()
            }
        }
        row().apply {
            button(getString(R.string.circle)) {
                val m = resources.displayMetrics
                val cx = m.widthPixels / 2.0
                val cy = m.heightPixels / 2.0
                val r = minOf(cx, cy) * 0.7
                points = MutableList(24) {
                    val a = 2 * Math.PI * it / 24
                    Point((cx + r * Math.cos(a)).toInt(), (cy + r * Math.sin(a)).toInt())
                }
                commit()
            }
            button(getString(R.string.line)) {
                val m = resources.displayMetrics
                points = MutableList(20) { Point((it + 1) * m.widthPixels / 21, m.heightPixels / 2) }
                commit()
            }
        }
        row().apply {
            button(getString(R.string.all)) { points.forEach { it.on = true }; commit() }
            button(getString(R.string.none)) { points.forEach { it.on = false }; commit() }
        }
        row().apply { for (s in 1..3) button("${getString(R.string.save)} $s") { Store.save(context, points, "slot$s") } }
        row().apply { for (s in 1..3) button("${getString(R.string.load)} $s") { points = Store.load(context, "slot$s"); commit() } }
        row().button(getString(R.string.preview)) { TouchService.instance?.toggleMarkers() }
        label("${points.count { it.on }} / ${points.size}")
        points.forEachIndexed { i, p ->
            row().apply {
                addView(CheckBox(context).apply {
                    text = "${i + 1}:  X=${p.x}  Y=${p.y}"
                    isChecked = p.on
                    setOnCheckedChangeListener { _, v -> p.on = v; Store.save(context, points); TouchService.instance?.reload() }
                }, LinearLayout.LayoutParams(0, -2, 3f))
                button("✕") { points.removeAt(i); commit() }
            }
        }
    }
}
