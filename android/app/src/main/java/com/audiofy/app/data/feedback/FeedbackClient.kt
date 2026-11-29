package com.audiofy.app.data.feedback

import android.net.Uri
import android.os.Build
import com.audiofy.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

enum class FeedbackType(val label: String) { REVIEW("Review"), BUG("Bug"), IDEA("Idea"), CRASH("Crash") }

data class FeedbackReport(
    val type: FeedbackType,
    val rating: Int? = null,
    val message: String = "",
    val contact: String = "",
    val themeId: String = "",
    val crashLog: String = ""
)

sealed interface FeedbackResult {
    data object Sent : FeedbackResult
    /** No form configured or the post failed: open this page so the user can still send it. */
    data class OpenInBrowser(val url: String) : FeedbackResult
}

/**
 * Sends reviews, bug reports and crash logs to the project's Google Form. Only ever called
 * when the user taps Send. Nothing identifying is attached: app version, Android version and
 * phone model are included so bugs can be reproduced.
 */
@Singleton
class FeedbackClient @Inject constructor(
    private val httpClient: OkHttpClient
) {
    suspend fun send(report: FeedbackReport): FeedbackResult = withContext(Dispatchers.IO) {
        val info = deviceInfo()
        val form = FeedbackForm.fromBuildConfig()
        if (form != null) {
            val ok = runCatching {
                val body = FormBody.Builder().apply {
                    buildFields(form, report, info).forEach { (k, v) -> add(k, v) }
                }.build()
                val req = Request.Builder().url(form.submitUrl).post(body).build()
                httpClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ok) return@withContext FeedbackResult.Sent
        }
        FeedbackResult.OpenInBrowser(githubIssueUrl(report, info))
    }

    data class DeviceInfo(val appVersion: String, val android: String, val device: String)

    companion object {
        const val REPO_URL = "https://github.com/dipesh-as-ai/Audiofy"
        const val WEBSITE_URL = "https://dipesh-as-ai.github.io/Audiofy/"
        const val DISCUSSIONS_URL = "$REPO_URL/discussions"
        const val PRIVACY_URL = "${WEBSITE_URL}#privacy"

        fun deviceInfo() = DeviceInfo(
            appVersion = BuildConfig.VERSION_NAME,
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        )

        /** Google Form `entry.*` fields for one report; blank values are left out. */
        fun buildFields(form: FeedbackForm, r: FeedbackReport, info: DeviceInfo): List<Pair<String, String>> = listOf(
            form.type to r.type.label,
            form.rating to (r.rating?.toString() ?: ""),
            form.message to r.message.take(4000),
            form.contact to r.contact.take(200),
            form.appVersion to info.appVersion,
            form.android to info.android,
            form.device to info.device,
            form.theme to r.themeId,
            form.crashLog to r.crashLog.take(20_000)
        ).filter { (key, value) -> key.isNotBlank() && value.isNotBlank() }

        /** Pre-filled GitHub issue form (field ids match the repo issue templates). */
        fun githubIssueUrl(r: FeedbackReport, info: DeviceInfo): String {
            val details = buildString {
                if (r.rating != null) append("Rating: ${r.rating}/5\n")
                append(r.message)
                if (r.crashLog.isNotBlank()) append("\n\nCrash log:\n```\n${r.crashLog.take(3000)}\n```")
            }
            val builder = Uri.parse("$REPO_URL/issues/new").buildUpon()
            if (r.type == FeedbackType.IDEA) {
                builder.appendQueryParameter("template", "feature_request.yml")
                    .appendQueryParameter("problem", details)
            } else {
                builder.appendQueryParameter("template", "bug_report.yml")
                    .appendQueryParameter("version", info.appVersion)
                    .appendQueryParameter("android", "${info.android}, ${info.device}")
                    .appendQueryParameter("expected", details)
            }
            return builder.build().toString()
        }
    }
}

/** Google Form wiring, injected at build time from app/build.gradle.kts. */
data class FeedbackForm(
    val submitUrl: String,
    val type: String,
    val rating: String,
    val message: String,
    val contact: String,
    val appVersion: String,
    val android: String,
    val device: String,
    val theme: String,
    val crashLog: String
) {
    companion object {
        /** FEEDBACK_ENTRIES looks like "type=entry.1;rating=entry.2;…". */
        fun parse(formId: String, entries: String): FeedbackForm? {
            if (formId.isBlank() || entries.isBlank()) return null
            val map = entries.split(';').mapNotNull { pair ->
                val parts = pair.split('=', limit = 2)
                if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
            }.toMap()
            return FeedbackForm(
                submitUrl = "https://docs.google.com/forms/d/e/$formId/formResponse",
                type = map["type"].orEmpty(),
                rating = map["rating"].orEmpty(),
                message = map["message"].orEmpty(),
                contact = map["contact"].orEmpty(),
                appVersion = map["version"].orEmpty(),
                android = map["android"].orEmpty(),
                device = map["device"].orEmpty(),
                theme = map["theme"].orEmpty(),
                crashLog = map["crash"].orEmpty()
            )
        }

        fun fromBuildConfig(): FeedbackForm? = parse(BuildConfig.FEEDBACK_FORM_ID, BuildConfig.FEEDBACK_ENTRIES)
    }
}
