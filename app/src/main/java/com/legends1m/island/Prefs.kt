package com.legends1m.island

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    lateinit var sp: SharedPreferences
    val colors = intArrayOf(0xFF30D158.toInt(), 0xFF0A84FF.toInt(), 0xFFFF375F.toInt(), 0xFFFF9F0A.toInt(), 0xFFBF5AF2.toInt(), 0xFFFFFFFF.toInt())
    fun init(c: Context) { if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("island", Context.MODE_PRIVATE) }
    fun b(k: String, d: Boolean = true) = sp.getBoolean(k, d)
    fun i(k: String, d: Int) = sp.getInt(k, d)
    fun accent() = colors[i("color", 0) % colors.size]
}
