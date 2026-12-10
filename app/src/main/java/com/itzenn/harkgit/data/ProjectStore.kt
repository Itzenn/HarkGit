package com.itzenn.harkgit.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

object ProjectStore {
    private lateinit var prefs: SharedPreferences
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("projects", Context.MODE_PRIVATE)
        val raw = prefs.getString("list", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        _projects.value = (0 until arr.length()).mapNotNull {
            runCatching { Project.fromJson(arr.getJSONObject(it)) }.getOrNull()
        }
    }

    fun get(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    fun upsert(p: Project) {
        val list = _projects.value.toMutableList()
        val i = list.indexOfFirst { it.id == p.id }
        if (i >= 0) list[i] = p else list.add(0, p)
        save(list)
    }

    fun remove(id: String) = save(_projects.value.filterNot { it.id == id })

    private fun save(list: List<Project>) {
        _projects.value = list
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("list", arr.toString()).apply()
    }
}
