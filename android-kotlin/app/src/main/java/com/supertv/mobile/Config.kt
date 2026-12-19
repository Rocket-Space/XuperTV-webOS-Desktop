package com.supertv.mobile

import android.content.Context
import android.util.Base64

object Config {
    private const val PREFS = "supertv_prefs"

    private var serverBase: String? = null
    private var serverUser: String? = null
    private var serverPass: String? = null

    private fun unseal(encoded: String, salt: Int): String {
        if (encoded.isBlank()) return ""
        return try {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val out = ByteArray(bytes.size) { i ->
                (bytes[i].toInt() xor ((salt + i * 31) and 0xFF)).toByte()
            }
            String(out, Charsets.UTF_8).trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun loadOverrides(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        serverBase = p.getString("provider_base", null)?.takeIf { it.isNotBlank() }
        serverUser = p.getString("provider_user", null)?.takeIf { it.isNotBlank() }
        serverPass = p.getString("provider_pass", null)?.takeIf { it.isNotBlank() }
    }

    fun saveServer(context: Context, base: String, user: String, pass: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("provider_base", base.trim())
            .putString("provider_user", user.trim())
            .putString("provider_pass", pass)
            .apply()
        loadOverrides(context)
    }

    fun clearServer(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("provider_base")
            .remove("provider_user")
            .remove("provider_pass")
            .apply()
        loadOverrides(context)
    }

    val starLatinoBase: String
        get() = serverBase ?: unseal(BuildConfig.SL_BASE, 73).trimEnd('/')
    val starLatinoUser: String
        get() = serverUser ?: unseal(BuildConfig.SL_USER, 109)
    val starLatinoPass: String
        get() = serverPass ?: unseal(BuildConfig.SL_PASS, 145)
    val tmdbKey: String by lazy { unseal(BuildConfig.TMDB_KEY, 181) }
    val laMovieBase: String by lazy { unseal(BuildConfig.LAMOVIE_URL, 217).trimEnd('/') }
    val androidLatinoUrl: String by lazy { unseal(BuildConfig.ANDROIDLATINO, 53) }
}
