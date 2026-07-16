package com.imi.dolphin.livechat.service

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

internal class SharedPreferencesService(context: Context) {
    companion object {
        private const val SHARED_PREFERENCES_NAME = "dolphins_live_chat"
    }

    private val sharedPreferences: SharedPreferences =
        context.getSharedPreferences(SHARED_PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun getStringValueFromSharedPreferences(key: String, defaultValue: String?): String? {
        return sharedPreferences.getString(key, defaultValue)
    }

    fun writeStringValueToSharedPreferences(key: String, value: String) {
        sharedPreferences.edit {
            putString(key, value)
            apply()
        }
    }
}