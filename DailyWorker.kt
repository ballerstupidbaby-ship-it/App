package com.example.dailyvideo
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

class DailyWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val prompt = Store.get(ctx, "prompt")
            val key = Store.get(ctx, "luma")
            val auth = "Bearer $key"
            TikTok.refresh(ctx)

            // 1. Start generation. Same prompt each day, but each run yields a different video.
            val create = Request.Builder().url("https://api.lumalabs.ai/dream-machine/v1/generations")
                .header("Authorization", auth)
                .post(JSONObject().put("prompt", prompt).put("model", "ray-2")
                    .put("aspect_ratio", "9:16").toString()
                    .toRequestBody("application/json".toMediaType())).build()
            val id = JSONObject(TikTok.http.newCall(create).execute().body!!.string()).getString("id")

            // 2. Poll until finished (max ~20 min).
            var url: String? = null
            repeat(120) {
                delay(10_000)
                val r = Request.Builder().url("https://api.lumalabs.ai/dream-machine/v1/generations/$id")
                    .header("Authorization", auth).build()
                val j = JSONObject(TikTok.http.newCall(r).execute().body!!.string())
                when (j.optString("state")) {
                    "completed" -> { url = j.getJSONObject("assets").getString("video"); return@repeat }
                    "failed" -> error("Generation failed: ${j.optString("failure_reason")}")
                }
                if (url != null) return@repeat
            }
            if (url == null) error("Generation timed out")

            // 3. Download.
            val file = File(ctx.cacheDir, "daily.mp4")
            TikTok.http.newCall(Request.Builder().url(url!!).build()).execute().use { resp ->
                file.outputStream().use { resp.body!!.byteStream().copyTo(it) }
            }

            // 4. Post.
            TikTok.post(ctx, file, prompt)
            Store.log(ctx, "Posted OK")
            Result.success()
        } catch (e: Exception) {
            Store.log(ctx, "Error: ${e.message}")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
