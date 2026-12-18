package com.nexus.touch

import android.content.Context
import android.content.res.Configuration
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class Point(var x: Int, var y: Int, var on: Boolean = true)

object Store {
    fun prefs(c: Context) = c.getSharedPreferences("nexus", Context.MODE_PRIVATE)

    fun localized(c: Context): Context {
        val cfg = Configuration(c.resources.configuration)
        val loc = Locale(prefs(c).getString("lang", "ar")!!)
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return c.createConfigurationContext(cfg)
    }

    fun load(c: Context, key: String = "points"): MutableList<Point> = runCatching {
        val a = JSONArray(prefs(c).getString(key, "[]"))
        MutableList(minOf(a.length(), 100)) {
            val o = a.getJSONObject(it)
            Point(o.getInt("x"), o.getInt("y"), o.getBoolean("on"))
        }
    }.getOrDefault(mutableListOf())

    fun save(c: Context, list: List<Point>, key: String = "points") {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("x", it.x).put("y", it.y).put("on", it.on)) }
        prefs(c).edit().putString(key, a.toString()).apply()
    }
}
