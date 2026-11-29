package com.audiofy.app.data.update

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Downloading(val progress: Float) : UpdateState
    data object Verifying : UpdateState
    /** Android needs "Install unknown apps" allowed for Audiofy once. */
    data object NeedsPermission : UpdateState
    data object Installing : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Downloads a newer Audiofy APK from GitHub Releases, proves it is genuine (GitHub's published
 * SHA-256 + the same signing certificate as the installed app) and hands it to Android's installer.
 * Android always asks the user to confirm unless Audiofy itself installed the current version.
 */
@Singleton
class UpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val dir get() = File(context.cacheDir, "updates").apply { mkdirs() }

    init {
        instance = this
    }

    /** Deletes downloaded APKs that are no longer needed (call on launch). */
    fun cleanUp() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun permissionSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun reset() {
        _state.value = UpdateState.Idle
    }

    suspend fun downloadAndInstall(update: AvailableUpdate) = withContext(Dispatchers.IO) {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Verifying) return@withContext
        val apk = File(dir, "Audiofy-${update.version}.apk")
        try {
            if (!apk.exists() || (update.sizeBytes > 0 && apk.length() != update.sizeBytes)) {
                download(update, apk)
            }
            _state.value = UpdateState.Verifying
            val problem = verify(apk, update)
            if (problem != null) {
                apk.delete()
                _state.value = UpdateState.Failed(problem)
                return@withContext
            }
            if (!canInstall()) {
                _state.value = UpdateState.NeedsPermission
                return@withContext
            }
            _state.value = UpdateState.Installing
            install(apk)
        } catch (t: Throwable) {
            apk.delete()
            _state.value = UpdateState.Failed("Couldn't download the update. Check your connection and try again.")
        }
    }

    private fun download(update: AvailableUpdate, target: File) {
        _state.value = UpdateState.Downloading(0f)
        val partial = File(target.parentFile, target.name + ".part")
        val req = Request.Builder().url(update.downloadUrl).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty response")
            val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
            if (total > MAX_APK_BYTES) throw IllegalStateException("Update file is too large")
            body.byteStream().use { input ->
                partial.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        if (read > MAX_APK_BYTES) throw IllegalStateException("Update file is too large")
                        if (total > 0) _state.value = UpdateState.Downloading((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        if (!partial.renameTo(target)) throw IllegalStateException("Couldn't save the update")
    }

    /** Returns a user-facing problem, or null when the APK is safe to install. */
    private fun verify(apk: File, update: AvailableUpdate): String? {
        if (update.sha256.isNotBlank() && !sha256(apk).equals(update.sha256, ignoreCase = true)) {
            return "The download was damaged. Please try again."
        }
        val pm = context.packageManager
        val archive = archiveInfo(pm, apk) ?: return "The downloaded file isn't a valid Audiofy update."
        if (archive.packageName != context.packageName) return "The downloaded file isn't Audiofy."
        val installed = installedInfo(pm)
        if (installed != null && versionCode(archive) < versionCode(installed)) {
            return "This update is older than the version you have."
        }
        val newCerts = certificateHashes(archive)
        val currentCerts = installed?.let(::certificateHashes).orEmpty()
        if (newCerts.isEmpty() || newCerts != currentCerts) {
            return "This update isn't signed by Audiofy, so it was blocked for your safety."
        }
        return null
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Lets Android skip the confirm dialog when Audiofy installed the current version itself
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("audiofy.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val callback = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, callback, flags)
            session.commit(pending.intentSender)
        }
    }

    internal fun onInstallResult(status: Int, message: String?) {
        _state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateState.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateState.Idle // user tapped Cancel
            else -> UpdateState.Failed(
                if (message.isNullOrBlank()) "Android couldn't install the update." else "Android couldn't install the update ($message)."
            )
        }
    }

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, apk: File): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        return pm.getPackageArchiveInfo(apk.absolutePath, flags)?.also { info ->
            info.applicationInfo?.sourceDir = apk.absolutePath
            info.applicationInfo?.publicSourceDir = apk.absolutePath
        }
    }

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    private fun installedInfo(pm: PackageManager): PackageInfo? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        pm.getPackageInfo(context.packageName, flags)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun certificateHashes(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return sigs.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    companion object {
        private const val MAX_APK_BYTES = 200L * 1024 * 1024

        /** Set when Hilt creates the singleton so the manifest receiver can report back. */
        @Volatile
        internal var instance: UpdateInstaller? = null

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** Gets the install session result; shows Android's confirm screen when it's needed. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            return
        }
        UpdateInstaller.instance?.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
