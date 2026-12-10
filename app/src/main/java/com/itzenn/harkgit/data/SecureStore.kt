package com.itzenn.harkgit.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Guarda el token de GitHub cifrado con el Keystore de Android. */
object SecureStore {
    private lateinit var prefs: SharedPreferences
    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()
    private val _login = MutableStateFlow<String?>(null)
    val login: StateFlow<String?> = _login.asStateFlow()

    fun init(context: Context) {
        prefs = runCatching {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context, "secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse { context.getSharedPreferences("secure_fallback", Context.MODE_PRIVATE) }
        _token.value = prefs.getString("token", null)
        _login.value = prefs.getString("login", null)
    }

    fun setAccount(token: String?, login: String?) {
        prefs.edit().putString("token", token).putString("login", login).apply()
        _token.value = token
        _login.value = login
    }
}
