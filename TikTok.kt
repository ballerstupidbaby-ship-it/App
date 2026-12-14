package com.example.dailyvideo
import android.content.Context
import android.net.Uri
import android.util.Base64
import okhttp3.*
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

object TikTok {
    const val REDIRECT = "dailyvideo://auth"
    val http: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(java.time.Duration.ofMinutes(5)).writeTimeout(java.time.Duration.ofMinutes(5)).build()

    /** Returns the URL to open in the browser to log in. */
    fun authUrl(c: Context): String {
        val b = ByteArray(48).also { SecureRandom().nextBytes(it) }
        val verifier = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        Store.put(c, "verifier", verifier)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return Uri.parse("https://www.tiktok.com/v2/auth/authorize/").buildUpon()
            .appendQueryParameter("client_key", Store.get(c, "ck"))
            .appendQueryParameter("scope", "video.publish")
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT)
            .appendQueryParameter("state", "x")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256").build().toString()
    }

    private fun token(c: Context, form: FormBody.Builder) {
        val req = Request.Builder().url("https://open.tiktokapis.com/v2/oauth/token/")
            .post(form.add("client_key", Store.get(c, "ck")).add("client_secret", Store.get(c, "cs")).build()).build()
        val j = JSONObject(http.newCall(req).execute().body!!.string())
        if (!j.has("access_token")) error("TikTok auth failed: $j")
        Store.put(c, "access", j.getString("access_token"))
        Store.put(c, "refresh", j.getString("refresh_token"))
    }
    fun exchange(c: Context, code: String) = token(c, FormBody.Builder()
        .add("code", code).add("grant_type", "authorization_code")
        .add("redirect_uri", REDIRECT).add("code_verifier", Store.get(c, "verifier")))
    fun refresh(c: Context) = token(c, FormBody.Builder()
        .add("grant_type", "refresh_token").add("refresh_token", Store.get(c, "refresh")))

    /** Uploads the video as a single chunk (files under 64 MB). */
    fun post(c: Context, file: File, title: String) {
        val size = file.length()
        val body = JSONObject()
            .put("post_info", JSONObject().put("title", title.take(150))
                // Unaudited TikTok apps can only post as SELF_ONLY. Change to PUBLIC_TO_everyone after audit.
                .put("privacy_level", "SELF_ONLY"))
            .put("source_info", JSONObject().put("source", "FILE_UPLOAD")
                .put("video_size", size).put("chunk_size", size).put("total_chunk_count", 1))
        val init = Request.Builder().url("https://open.tiktokapis.com/v2/post/publish/video/init/")
            .header("Authorization", "Bearer ${Store.get(c, "access")}")
            .post(body.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())).build()
        val j = JSONObject(http.newCall(init).execute().body!!.string())
        val upload = j.optJSONObject("data")?.optString("upload_url").orEmpty()
        if (upload.isEmpty()) error("TikTok init failed: $j")
        val put = Request.Builder().url(upload)
            .header("Content-Range", "bytes 0-${size - 1}/$size")
            .put(file.asRequestBody("video/mp4".toMediaType())).build()
        http.newCall(put).execute().use { if (!it.isSuccessful) error("Upload failed: ${it.code}") }
    }
}
