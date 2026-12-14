package com.example.dailyvideo
import android.content.Context
object Store {
    fun p(c: Context) = c.getSharedPreferences("s", Context.MODE_PRIVATE)
    fun get(c: Context, k: String) = p(c).getString(k, "") ?: ""
    fun put(c: Context, k: String, v: String) = p(c).edit().putString(k, v).apply()
    fun log(c: Context, m: String) {
        val t = java.text.SimpleDateFormat("MM-dd HH:mm").format(java.util.Date())
        put(c, "log", ("$t  $m\n" + get(c, "log")).take(4000))
    }
}
