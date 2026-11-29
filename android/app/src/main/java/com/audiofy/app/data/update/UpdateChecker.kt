package com.audiofy.app.data.update

import com.audiofy.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

data class AvailableUpdate(
    val version: String,
    val downloadUrl: String,
    val notesUrl: String,
    /** Release notes (markdown) shown in the "What's new" sheet. */
    val notes: String = "",
    /** SHA-256 of the APK as published by GitHub ("digest" field), lowercase hex; empty if unknown. */
    val sha256: String = "",
    val sizeBytes: Long = 0L
)

/**
 * Sideloaded apps never update themselves, so check GitHub's public "latest release" once a day.
 * This is a plain read of a public page; nothing about the user is sent.
 */
@Singleton
class UpdateChecker @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun check(): AvailableUpdate? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/dipesh-as-ai/Audiofy/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@use null
                val page = obj["html_url"]?.jsonPrimitive?.contentOrNull ?: RELEASES_URL
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@use null
                val apk = (obj["assets"] as? JsonArray).orEmpty()
                    .mapNotNull { it as? JsonObject }
                    .firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull?.endsWith(".apk") == true }
                AvailableUpdate(
                    version = tag.removePrefix("v"),
                    downloadUrl = apk?.get("browser_download_url")?.jsonPrimitive?.contentOrNull ?: LATEST_APK_URL,
                    notesUrl = page,
                    notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    sha256 = parseDigest(apk?.get("digest")?.jsonPrimitive?.contentOrNull),
                    sizeBytes = apk?.get("size")?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                )
            }
        }.getOrNull()
    }

    companion object {
        const val RELEASES_URL = "https://github.com/dipesh-as-ai/Audiofy/releases"
        const val LATEST_APK_URL = "$RELEASES_URL/latest/download/Audiofy.apk"

        /** GitHub asset digests look like "sha256:ab12…"; anything else yields "". */
        fun parseDigest(raw: String?): String {
            val hex = raw?.trim()?.lowercase()?.removePrefix("sha256:") ?: return ""
            return hex.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }.orEmpty()
        }

        /** "v1.10.0" > "1.9.3"; suffixes like "-beta" are ignored; unparsable tags never count as newer. */
        fun isNewer(candidate: String, current: String): Boolean {
            val a = parts(candidate) ?: return false
            val b = parts(current) ?: return false
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        private fun parts(v: String): List<Int>? {
            val nums = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() }
            return if (nums.isEmpty() || nums.any { it == null }) null else nums.filterNotNull()
        }
    }
}
