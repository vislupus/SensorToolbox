package com.vislupus.toolbox.platform

import android.annotation.TargetApi
import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.vislupus.toolbox.config.AppConfig

/**
 * Android 13+ only APIs, kept in one class so older devices never load it.
 * Every caller must check Build.VERSION.SDK_INT >= 33 first.
 */
@TargetApi(33)
object Api33 {
    /** Per-app language kept by the system: "system", or a tag from AppConfig.LANGUAGES. */
    fun languageTag(context: Context): String {
        val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
        if (locales.isEmpty) return AppConfig.LANG_SYSTEM
        val language = locales[0].language
        return if (language in AppConfig.LANGUAGES) language else AppConfig.LANG_SYSTEM
    }

    /** The system persists the choice and recreates the activity by itself. */
    fun setLanguage(context: Context, tag: String) {
        val manager = context.getSystemService(LocaleManager::class.java)
        manager.applicationLocales =
            if (tag == AppConfig.LANG_SYSTEM) LocaleList.getEmptyLocaleList()
            else LocaleList.forLanguageTags(tag)
    }

    fun registerBack(activity: Activity, onBack: () -> Unit): Any {
        val callback = OnBackInvokedCallback { onBack() }
        activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback
        )
        return callback
    }

    fun unregisterBack(activity: Activity, callback: Any) {
        if (callback is OnBackInvokedCallback) {
            activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
        }
    }
}
