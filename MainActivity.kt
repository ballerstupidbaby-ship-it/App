package com.example.dailyvideo
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.*

import androidx.work.*
import java.util.concurrent.TimeUnit

class MainActivity : android.app.Activity() {
    private lateinit var logView: TextView
    private val fields = mutableMapOf<String, EditText>()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        fun field(key: String, hint: String, secret: Boolean = false, multi: Boolean = false) {
            val e = EditText(this).apply {
                this.hint = hint; setText(Store.get(this@MainActivity, key))
                if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                if (multi) { minLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
            }
            fields[key] = e; root.addView(e)
        }
        fun button(t: String, f: () -> Unit) = root.addView(Button(this).apply { text = t; setOnClickListener { save(); f() } })

        field("prompt", "Video prompt", multi = true)
        field("luma", "Luma API key", secret = true)
        field("ck", "TikTok client key")
        field("cs", "TikTok client secret", secret = true)
        button("Log in to TikTok") { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TikTok.authUrl(this)))) }
        button("Start daily posting") {
            val req = PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(this).enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.UPDATE, req)
            Store.log(this, "Daily posting scheduled"); refresh()
        }
        button("Stop daily posting") { WorkManager.getInstance(this).cancelUniqueWork("daily"); Store.log(this, "Stopped"); refresh() }
        button("Run once now") {
            WorkManager.getInstance(this).enqueue(OneTimeWorkRequestBuilder<DailyWorker>().build())
            Store.log(this, "Manual run queued"); refresh()
        }
        logView = TextView(this); root.addView(logView)
        setContentView(ScrollView(this).apply { addView(root) })
        handle(intent); refresh()
    }

    private fun save() = fields.forEach { (k, e) -> Store.put(this, k, e.text.toString().trim()) }
    private fun refresh() { logView.text = Store.get(this, "log") }
    override fun onResume() { super.onResume(); refresh() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }

    private fun handle(i: Intent?) {
        val code = i?.data?.takeIf { it.scheme == "dailyvideo" }?.getQueryParameter("code") ?: return
        Thread {
            try { TikTok.exchange(this, code); Store.log(this, "TikTok connected") }
            catch (e: Exception) { Store.log(this, "Login error: ${e.message}") }
            runOnUiThread { refresh() }
        }.start()
    }
}
