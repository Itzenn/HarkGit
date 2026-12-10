package com.itzenn.harkgit.github

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

data class Repo(
    val fullName: String,
    val name: String,
    val description: String,
    val language: String?,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val stars: Int,
    val updatedAt: String,
    val hasPages: Boolean,
)

data class CommitInfo(val sha: String, val message: String, val date: String)

data class ReleaseInfo(val tag: String, val name: String, val notes: String, val apkUrl: String?, val apkSize: Long)

class GitHubException(val code: Int, message: String) : IOException(message)

object GitHubApi {
    private const val BASE = "https://api.github.com"

    private fun open(path: String, token: String?): HttpURLConnection {
        val c = URL(if (path.startsWith("http")) path else BASE + path).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "HarkGit-Android")
        if (!token.isNullOrBlank()) c.setRequestProperty("Authorization", authHeader(token))
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        return c
    }

    private fun getText(path: String, token: String?): String {
        val c = open(path, token)
        try {
            val code = c.responseCode
            if (code !in 200..299) {
                val err = c.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = runCatching { JSONObject(err).optString("message") }.getOrNull()
                throw GitHubException(code, msg?.ifBlank { null } ?: "HTTP $code")
            }
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    /** Tokens clásicos (ghp_, gho_…) usan el esquema "token"; los fine-grained, "Bearer". */
    fun authHeader(token: String): String =
        if (token.startsWith("github_pat_")) "Bearer $token" else "token $token"

    fun tokenKind(token: String): String? = when {
        token.startsWith("github_pat_") -> "Fine-grained"
        Regex("^gh[pousr]_[A-Za-z0-9]{30,}$").matches(token) -> "Clásico"
        Regex("^[a-f0-9]{40}$").matches(token) -> "Clásico (formato antiguo)"
        else -> null
    }

    suspend fun me(token: String): String = withContext(Dispatchers.IO) {
        JSONObject(getText("/user", token)).getString("login")
    }

    suspend fun latestCommit(fullName: String, branch: String, token: String?): CommitInfo = withContext(Dispatchers.IO) {
        val o = JSONObject(getText("/repos/$fullName/commits/$branch", token))
        val commit = o.getJSONObject("commit")
        CommitInfo(
            sha = o.getString("sha"),
            message = commit.optString("message"),
            date = commit.optJSONObject("committer")?.optString("date").orEmpty().take(10),
        )
    }

    /** Lee un archivo del repo (texto) o null si no existe. */
    suspend fun fileText(fullName: String, branch: String, path: String, token: String?): String? = withContext(Dispatchers.IO) {
        val c = open("/repos/$fullName/contents/$path?ref=$branch", token)
        c.setRequestProperty("Accept", "application/vnd.github.raw")
        try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        } catch (_: Exception) { null } finally { c.disconnect() }
    }

    suspend fun rootFiles(fullName: String, branch: String, token: String?): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray(getText("/repos/$fullName/contents/?ref=$branch", token))
            (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
        }.getOrDefault(emptyList())
    }

    suspend fun latestRelease(fullName: String): ReleaseInfo = withContext(Dispatchers.IO) {
        val o = JSONObject(getText("/repos/$fullName/releases/latest", null))
        val assets = o.optJSONArray("assets") ?: JSONArray()
        var url: String? = null; var size = 0L
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk")) { url = a.getString("browser_download_url"); size = a.optLong("size"); break }
        }
        ReleaseInfo(o.getString("tag_name"), o.optString("name"), o.optString("body"), url, size)
    }

    /** Con token: repos propios (incluye privados). Sin token: repos públicos del usuario indicado. */
    suspend fun repos(token: String?, publicUser: String?): List<Repo> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Repo>()
        var page = 1
        while (page <= 5) {
            val path = if (!token.isNullOrBlank())
                "/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator&page=$page"
            else "/users/${publicUser ?: return@withContext out}/repos?per_page=100&sort=updated&page=$page"
            val arr = JSONArray(getText(path, token))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out += Repo(
                    fullName = o.getString("full_name"),
                    name = o.getString("name"),
                    description = o.optString("description").takeUnless { it == "null" }.orEmpty(),
                    language = o.optString("language").takeUnless { it.isBlank() || it == "null" },
                    defaultBranch = o.optString("default_branch", "main"),
                    isPrivate = o.optBoolean("private"),
                    stars = o.optInt("stargazers_count"),
                    updatedAt = o.optString("pushed_at").take(10),
                    hasPages = o.optBoolean("has_pages"),
                )
            }
            if (arr.length() < 100) break
            page++
        }
        out
    }

    /**
     * Descarga el zipball de una rama y lo extrae en [dest] (reemplazando su contenido).
     * Devuelve el SHA corto del commit descargado cuando GitHub lo informa.
     */
    suspend fun downloadSnapshot(
        fullName: String, branch: String, token: String?, dest: File,
        onProgress: (Long) -> Unit = {},
    ): String? = withContext(Dispatchers.IO) {
        val tmp = File(dest.parentFile, dest.name + ".incoming")
        tmp.deleteRecursively(); tmp.mkdirs()
        var c = open("/repos/$fullName/zipball/$branch", token)
        c.instanceFollowRedirects = false
        var code = c.responseCode
        if (code in 300..399) {
            val loc = c.getHeaderField("Location")
            c.disconnect()
            // La URL firmada de codeload no necesita el token.
            c = open(loc, null)
            code = c.responseCode
        }
        if (code !in 200..299) {
            c.disconnect()
            throw GitHubException(code, if (code == 404) "Repo o rama no encontrados" else "HTTP $code")
        }
        var sha: String? = null
        var read = 0L
        try {
            ZipInputStream(c.inputStream.buffered()).use { zip ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val e = zip.nextEntry ?: break
                    // Las entradas vienen como "owner-repo-sha/ruta"; se quita el primer segmento.
                    val first = e.name.substringBefore('/')
                    if (sha == null) sha = first.substringAfterLast('-').take(7)
                    val rel = e.name.substringAfter('/', "")
                    if (rel.isEmpty()) continue
                    val f = File(tmp, rel)
                    if (!f.canonicalPath.startsWith(tmp.canonicalPath)) continue // zip-slip
                    if (e.isDirectory) { f.mkdirs(); continue }
                    f.parentFile?.mkdirs()
                    f.outputStream().use { os ->
                        while (true) {
                            val n = zip.read(buf); if (n < 0) break
                            os.write(buf, 0, n); read += n
                        }
                    }
                    onProgress(read)
                }
            }
        } finally {
            c.disconnect()
        }
        dest.deleteRecursively()
        if (!tmp.renameTo(dest)) {
            tmp.copyRecursively(dest, overwrite = true); tmp.deleteRecursively()
        }
        sha
    }
}
