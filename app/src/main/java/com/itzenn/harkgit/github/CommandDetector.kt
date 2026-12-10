package com.itzenn.harkgit.github

import com.itzenn.harkgit.data.ProjectType
import org.json.JSONObject

data class Detected(
    val type: ProjectType,
    val install: String,
    val start: String,
    val root: String,
    val port: Int?,
    val notes: List<String>,
)

/** Sugiere comandos leyendo los archivos del repo (package.json, requirements, README…). */
object CommandDetector {
    suspend fun detect(repo: String, branch: String, token: String?): Detected {
        val files = GitHubApi.rootFiles(repo, branch, token).toSet()
        val notes = mutableListOf<String>()
        val readme = files.firstOrNull { it.equals("README.md", true) }
            ?.let { GitHubApi.fileText(repo, branch, it, token) }.orEmpty()
        if (".env.example" in files) notes += "Tiene .env.example: HarkGit crea .env automáticamente; revisa sus valores."
        if (readme.contains("termux", true)) notes += "El README trae una guía para Termux: compárala con estos comandos."
        val envPort = GitHubApi.takeIf { ".env.example" in files }
            ?.let { GitHubApi.fileText(repo, branch, ".env.example", token) }
            ?.let { Regex("(?m)^PORT\\s*=\\s*\"?(\\d{4,5})").find(it)?.groupValues?.get(1)?.toIntOrNull() }

        if ("package.json" in files) {
            val pkg = GitHubApi.fileText(repo, branch, "package.json", token)
            val scripts = runCatching { JSONObject(pkg ?: "{}").optJSONObject("scripts") }.getOrNull() ?: JSONObject()
            val has = { k: String -> scripts.has(k) }
            val deps = runCatching { JSONObject(pkg ?: "{}").optJSONObject("dependencies")?.keys()?.asSequence()?.toList() }.getOrNull().orEmpty()
            val isServer = has("start") || has("start:termux") || has("start:android") ||
                deps.any { it in setOf("express", "fastify", "koa", "hono", "@whiskeysockets/baileys", "discord.js", "telegraf", "next") }
            if (!isServer && has("build")) {
                val out = when {
                    "vite.config.ts" in files || "vite.config.js" in files -> "dist"
                    else -> "build"
                }
                notes += "Parece un sitio estático con build: compílalo y publica la carpeta $out, o súbela a una rama."
                return Detected(ProjectType.STATIC, "", "", out, null, notes)
            }
            val pm = when {
                "pnpm-lock.yaml" in files -> "pnpm"
                "yarn.lock" in files -> "yarn"
                else -> "npm"
            }
            if ("bun.lock" in files || "bun.lockb" in files) notes += "Usa bun.lock, pero npm funciona en Termux."
            val install = buildString {
                append(if (pm == "npm") "npm install" else "npm install -g $pm && $pm install")
                if (has("build")) append(" && ${pm} run build")
            }
            val start = when {
                has("start:termux") -> "$pm run start:termux"
                has("start:android") -> "$pm run start:android"
                has("start:prod") -> "$pm run start:prod"
                has("start") -> "$pm start"
                else -> "node index.js"
            }
            val needs = mutableListOf<String>()
            if (readme.contains("ffmpeg", true) || deps.any { it.contains("ffmpeg") }) needs += "ffmpeg"
            if (readme.contains("yt-dlp", true)) needs += "yt-dlp"
            val fullInstall = if (needs.isEmpty()) install else "pkg install -y ${needs.joinToString(" ")} && $install"
            return Detected(ProjectType.NODE, fullInstall, start, "", envPort, notes)
        }

        if ("requirements.txt" in files || "pyproject.toml" in files || files.any { it.endsWith(".py") }) {
            val install = when {
                "requirements.txt" in files -> "pip install -r requirements.txt"
                "pyproject.toml" in files -> "pip install ."
                else -> ""
            }
            val entry = listOf("main.py", "app.py", "bot.py", "run.py", "server.py", "manage.py").firstOrNull { it in files }
            val start = when (entry) {
                "manage.py" -> "python manage.py runserver 0.0.0.0:\$PORT"
                null -> "python main.py"
                else -> "python $entry"
            }
            if (entry == null) notes += "No encontré el archivo principal; ajusta el comando de inicio."
            return Detected(ProjectType.PYTHON, install, start, "", envPort, notes)
        }

        val root = listOf("dist", "docs", "public", "build", "site").firstOrNull { it in files && "index.html" !in files }.orEmpty()
        if ("index.html" !in files && root.isEmpty()) notes += "No vi index.html en la raíz; indica la carpeta a servir."
        return Detected(ProjectType.STATIC, "", "", root, null, notes)
    }
}
