package com.example.treel_tpms.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks the Release folder of the GitHub repository for a newer APK, downloads it and offers to install it.
 *
 * The repository publishes Release/latest.json (written by the `publishRelease` Gradle task / release.bat):
 *   { "versionCode": 6, "versionName": "1.06", "apk": "NX_TPMS_V1.06.apk", "sha256": "...", "notes": "..." }
 * Android never allows a silent install, so the last step is always the system "Install" confirmation.
 */
@Singleton
class UpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        /** Change this one line if the repository, branch or folder ever moves. */
        const val BASE_URL = "https://raw.githubusercontent.com/sachinxp/NX_tpms/master/Release/"
        private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    }

    data class Info(
        val versionCode: Int,
        val versionName: String,
        val apk: String,
        val sha256: String,
        val notes: String
    )

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Downloading(val info: Info, val percent: Int) : State
        data class Ready(val info: Info, val file: File) : State
        data class Error(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val dir = File(context.getExternalFilesDir(null) ?: context.cacheDir, "updates")

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    val currentVersionCode: Long
        get() = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    val currentVersionName: String
        get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    /** Starts a check in the background. `force` ignores the 6-hour pause between automatic checks. */
    fun check(force: Boolean = false) {
        scope.launch {
            if (!mutex.tryLock()) return@launch          // a check/download is already running
            try {
                if (_state.value is State.Ready && !force) return@launch
                val now = System.currentTimeMillis()
                if (!force && now - prefs.getLong("last_check", 0L) < CHECK_INTERVAL_MS) return@launch
                run()
            } finally {
                mutex.unlock()
            }
        }
    }

    private fun run() {
        try {
            _state.value = State.Checking
            val j = JSONObject(httpText(BASE_URL + "latest.json?t=" + System.currentTimeMillis()))
            val info = Info(
                versionCode = j.getInt("versionCode"),
                versionName = j.getString("versionName"),
                apk = j.getString("apk"),
                sha256 = j.optString("sha256").lowercase(),
                notes = j.optString("notes")
            )
            prefs.edit().putLong("last_check", System.currentTimeMillis()).apply()

            if (info.versionCode <= currentVersionCode) {
                cleanup(keep = null)
                _state.value = State.UpToDate
                return
            }

            dir.mkdirs()
            val dest = File(dir, info.apk)
            if (!(dest.exists() && matches(dest, info))) {
                download(info, dest)
            }
            cleanup(keep = dest)
            _state.value = State.Ready(info, dest)
        } catch (e: Exception) {
            _state.value = State.Error(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun httpText(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            useCaches = false
        }
        try {
            if (c.responseCode != 200) throw IllegalStateException("Server answered ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun download(info: Info, dest: File) {
        val part = File(dest.path + ".part")
        val c = (URL(BASE_URL + info.apk).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (c.responseCode != 200) throw IllegalStateException("Download failed (${c.responseCode})")
            val total = c.contentLengthLong
            var done = 0L
            var lastPct = -1
            _state.value = State.Downloading(info, 0)
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                _state.value = State.Downloading(info, pct)
                            }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        if (!matches(part, info)) {
            part.delete()
            throw IllegalStateException("Downloaded file failed the integrity check")
        }
        dest.delete()
        if (!part.renameTo(dest)) throw IllegalStateException("Cannot store the downloaded update")
    }

    /** SHA-256 must match latest.json, and the file must be this app with a higher version. */
    private fun matches(file: File, info: Info): Boolean {
        if (info.sha256.isNotEmpty() && sha256(file) != info.sha256) return false
        val pi = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
        return pi.packageName == context.packageName &&
            PackageInfoCompat.getLongVersionCode(pi) > currentVersionCode
    }

    private fun sha256(file: File): String {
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

    private fun cleanup(keep: File?) {
        dir.listFiles()?.forEach { if (it != keep) it.delete() }
    }

    /** Opens the system installer for the downloaded APK (or the "allow installs" screen the first time). */
    fun install() {
        val ready = _state.value as? State.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".update_provider", ready.file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
