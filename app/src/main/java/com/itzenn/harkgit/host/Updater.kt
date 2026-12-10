package com.itzenn.harkgit.host

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.itzenn.harkgit.BuildConfig
import com.itzenn.harkgit.github.GitHubApi
import com.itzenn.harkgit.github.ReleaseInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val current: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val read: Long, val total: Long) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Actualizador nativo basado en GitHub Releases de Itzenn/HarkGit. */
object Updater {
    const val REPO = "Itzenn/HarkGit"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    /** Se muestra el modal cuando hay versión nueva o el usuario buscó a mano. */
    private val _dialog = MutableStateFlow(false)
    val dialog: StateFlow<Boolean> = _dialog.asStateFlow()

    val current: String get() = BuildConfig.VERSION_NAME

    fun check(manual: Boolean) {
        if (_state.value is UpdateState.Downloading) { _dialog.value = true; return }
        scope.launch {
            _state.value = UpdateState.Checking
            if (manual) _dialog.value = true
            runCatching { GitHubApi.latestRelease(REPO) }
                .onSuccess { r ->
                    if (r.apkUrl != null && isNewer(r.tag, current)) {
                        _state.value = UpdateState.Available(r); _dialog.value = true
                    } else _state.value = UpdateState.UpToDate(current)
                }
                .onFailure { e ->
                    _state.value = if (e is com.itzenn.harkgit.github.GitHubException && e.code == 404)
                        UpdateState.UpToDate(current) else UpdateState.Failed(e.message ?: "Sin conexión")
                }
        }
    }

    fun download(ctx: Context, r: ReleaseInfo) {
        val url = r.apkUrl ?: return
        job?.cancel()
        job = scope.launch {
            val dir = File(ctx.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
            val out = File(dir, "HarkGit-${r.tag}.apk")
            try {
                var c = URL(url).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "HarkGit-Android")
                val total = c.contentLengthLong.takeIf { it > 0 } ?: r.apkSize
                var read = 0L
                _state.value = UpdateState.Downloading(r, 0, total)
                c.inputStream.use { input ->
                    out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024)
                        var last = 0L
                        while (isActive) {
                            val n = input.read(buf); if (n < 0) break
                            os.write(buf, 0, n); read += n
                            if (read - last > 128 * 1024) { last = read; _state.value = UpdateState.Downloading(r, read, total) }
                        }
                    }
                }
                c.disconnect()
                if (!isActive) return@launch
                _state.value = UpdateState.ReadyToInstall(r, out)
            } catch (e: Exception) {
                _state.value = UpdateState.Failed("Descarga fallida: ${e.message}")
            }
        }
    }

    fun cancel() { job?.cancel(); _state.value = UpdateState.Idle; _dialog.value = false }

    fun dismiss() {
        _dialog.value = false
        if (_state.value !is UpdateState.Downloading && _state.value !is UpdateState.ReadyToInstall) _state.value = UpdateState.Idle
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Compara "v0.2.0" con "0.1.1-dev" por números. */
    fun isNewer(tag: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(tag); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
