package com.itzenn.harkgit.host

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicLong

/** Servidor estático con fallback SPA (rutas desconocidas sirven index.html). */
class StaticServer(port: Int, private val root: File) : NanoHTTPD("0.0.0.0", port) {
    val hits = AtomicLong(0)
    var onRequest: ((String, Int) -> Unit)? = null

    override fun serve(session: IHTTPSession): Response {
        hits.incrementAndGet()
        val uri = java.net.URLDecoder.decode(session.uri.substringBefore('?'), "UTF-8")
        var f = File(root, uri.trimStart('/'))
        if (!f.canonicalPath.startsWith(root.canonicalPath)) {
            return log(uri, newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "403"))
        }
        if (f.isDirectory) f = File(f, "index.html")
        if (!f.exists() && !uri.substringAfterLast('/').contains('.')) {
            f = File(root, "index.html") // SPA
        }
        if (!f.exists() || !f.isFile) {
            val custom = File(root, "404.html")
            return if (custom.exists()) log(uri, newChunkedResponse(Response.Status.NOT_FOUND, "text/html", FileInputStream(custom)))
            else log(uri, newFixedLengthResponse(Response.Status.NOT_FOUND, "text/html", NOT_FOUND))
        }
        val res = newFixedLengthResponse(Response.Status.OK, mime(f.name), FileInputStream(f), f.length())
        res.addHeader("Cache-Control", "no-cache")
        res.addHeader("X-Powered-By", "HarkGit")
        return log(uri, res)
    }

    private fun log(uri: String, r: Response): Response {
        onRequest?.invoke(uri, r.status.requestStatus)
        return r
    }

    companion object {
        private const val NOT_FOUND =
            "<html><body style='background:#07060D;color:#7CF7FF;font-family:monospace;display:grid;place-items:center;height:100vh'>" +
                "<div><h1>404</h1><p>Servido por HarkGit</p></div></body></html>"

        private val types = mapOf(
            "html" to "text/html; charset=utf-8", "htm" to "text/html; charset=utf-8",
            "css" to "text/css; charset=utf-8", "js" to "text/javascript; charset=utf-8",
            "mjs" to "text/javascript; charset=utf-8", "json" to "application/json",
            "map" to "application/json", "svg" to "image/svg+xml", "png" to "image/png",
            "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif",
            "webp" to "image/webp", "avif" to "image/avif", "ico" to "image/x-icon",
            "woff" to "font/woff", "woff2" to "font/woff2", "ttf" to "font/ttf",
            "otf" to "font/otf", "txt" to "text/plain; charset=utf-8", "xml" to "application/xml",
            "wasm" to "application/wasm", "mp4" to "video/mp4", "webm" to "video/webm",
            "mp3" to "audio/mpeg", "pdf" to "application/pdf", "webmanifest" to "application/manifest+json",
        )

        fun mime(name: String) = types[name.substringAfterLast('.', "").lowercase()] ?: "application/octet-stream"
    }
}
