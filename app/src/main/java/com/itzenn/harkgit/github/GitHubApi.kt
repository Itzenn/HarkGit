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

class GitHubException(val code: Int, message: String) : IOException(message)

object GitHubApi {
    private const val BASE = "https://api.github.com"

    private fun open(path: String, token: String?): HttpURLConnection {
        val c = URL(if (path.startsWith("http")) path else BASE + path).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "HarkGit-Android")
        if (!token.isNullOrBlank()) c.setRequestProperty("Authorization", "Bearer $token")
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

    suspend fun me(token: String): String = withContext(Dispatchers.IO) {
        JSONObject(getText("/user", token)).getString("login")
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
