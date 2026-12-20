package com.riko.ai.network

import android.content.Context
import com.riko.ai.BuildConfig

/**
 * Decodes the build-time XOR-protected API key and allows optional in-app
 * user override via SharedPreferences.
 */
object RikoKeyStore {
    private const val PREFS_NAME = "riko_ai_secure_prefs"
    private const val KEY_OVERRIDE_API_KEY = "override_api_key"
    private val XOR_MASK = intArrayOf(0x5A, 0xA5, 0x3C, 0xC3, 0x69, 0x96, 0x1F, 0xE1)

    fun decodeBundledKey(payload: String = BuildConfig.RIKO_KEY_PAYLOAD): String {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val parts = trimmed.split(",")
            val bytes = ByteArray(parts.size) { index ->
                val encoded = parts[index].trim().toInt()
                ((encoded xor XOR_MASK[index % XOR_MASK.size]) and 0xFF).toByte()
            }
            bytes.decodeToString()
        }.getOrDefault("")
    }

    fun getActiveApiKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val overrideKey = prefs.getString(KEY_OVERRIDE_API_KEY, null)?.trim().orEmpty()
        return if (overrideKey.isNotEmpty()) overrideKey else decodeBundledKey()
    }

    fun setOverrideApiKey(context: Context, newKey: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleaned = newKey.trim()
        if (cleaned.isEmpty()) {
            prefs.edit().remove(KEY_OVERRIDE_API_KEY).apply()
        } else {
            prefs.edit().putString(KEY_OVERRIDE_API_KEY, cleaned).apply()
        }
    }

    fun hasCustomOverride(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_OVERRIDE_API_KEY, null).isNullOrBlank()
    }

    fun maskedPreview(key: String): String {
        if (key.length <= 10) return if (key.isEmpty()) "Not configured" else "Configured"
        return "${key.take(6)}••••${key.takeLast(4)}"
    }
}
