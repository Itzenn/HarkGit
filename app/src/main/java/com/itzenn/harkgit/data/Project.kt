package com.itzenn.harkgit.data

import org.json.JSONObject
import java.util.UUID

enum class ProjectType(val label: String, val defaultPort: Int) {
    STATIC("Estático", 8080),
    NODE("Node.js", 3000),
    PYTHON("Python", 8000);

    val defaultInstall: String
        get() = when (this) {
            STATIC -> ""
            NODE -> "npm install && npm run build --if-present"
            PYTHON -> "if [ -f requirements.txt ]; then pip install -r requirements.txt; fi"
        }

    val defaultStart: String
        get() = when (this) {
            STATIC -> ""
            NODE -> "npm start"
            PYTHON -> "python main.py"
        }
}

data class Project(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val repoFullName: String,
    val branch: String = "main",
    val type: ProjectType,
    val port: Int = type.defaultPort,
    val installCmd: String = type.defaultInstall,
    val startCmd: String = type.defaultStart,
    /** Subcarpeta servida en proyectos estáticos ("", "dist", "docs", "public"...) */
    val root: String = "",
    val isPrivate: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /** SHA corto del commit desplegado por última vez. */
    val deployedSha: String? = null,
) {
    /** Nombre de carpeta seguro, usado tanto en Termux como en el almacenamiento de la app. */
    val slug: String
        get() = name.lowercase().replace(Regex("[^a-z0-9._-]+"), "-").trim('-').ifEmpty { id }

    val cloneUrl: String get() = "https://github.com/$repoFullName.git"

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("repo", repoFullName).put("branch", branch)
        .put("type", type.name).put("port", port).put("install", installCmd)
        .put("start", startCmd).put("root", root).put("private", isPrivate)
        .put("createdAt", createdAt).put("deployedSha", deployedSha ?: "")

    companion object {
        /** Comandos por defecto de la 0.1.0 que ocultaban errores; se migran solos. */
        private val LEGACY_INSTALL = setOf(
            "[ -f package.json ] && npm install --omit=dev || true",
            "[ -f requirements.txt ] && pip install -r requirements.txt || true",
        )

        fun fromJson(o: JSONObject): Project {
            val type = runCatching { ProjectType.valueOf(o.getString("type")) }.getOrDefault(ProjectType.STATIC)
            return Project(
                id = o.getString("id"),
                name = o.getString("name"),
                repoFullName = o.getString("repo"),
                branch = o.optString("branch", "main"),
                type = type,
                port = o.optInt("port", type.defaultPort),
                installCmd = o.optString("install", type.defaultInstall).let { if (it in LEGACY_INSTALL) type.defaultInstall else it },
                startCmd = o.optString("start", type.defaultStart),
                root = o.optString("root", ""),
                isPrivate = o.optBoolean("private", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                deployedSha = o.optString("deployedSha").ifBlank { null },
            )
        }
    }
}
