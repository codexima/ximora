package id.paimon.app

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

/** Light, dark, or whatever the phone uses. Kept on the phone, so it survives closing the app. */
enum class ThemeChoice(private val night: Int, private val appMode: Int) {
    Light(Configuration.UI_MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_NO),
    Dark(Configuration.UI_MODE_NIGHT_YES, UiModeManager.MODE_NIGHT_YES),
    /** For a single app, Android reads "auto" as: do what the phone does. */
    Phone(Configuration.UI_MODE_NIGHT_UNDEFINED, UiModeManager.MODE_NIGHT_AUTO);

    /** Goes over the phone's own setting before the screen is built, so colors, system bars and artifact pages all agree. */
    fun overrideConfiguration(): Configuration? = if (this == Phone) null else Configuration().also { it.fontScale = 0f; it.uiMode = night }

    fun apply(activity: Activity) {
        save(activity)
        // From Android 12 the system keeps the choice too: it redraws the app, and the very first frame at launch has the right color.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) activity.getSystemService(UiModeManager::class.java).setApplicationNightMode(appMode) else activity.recreate()
    }
    /** Written at once, because the screen is rebuilt right after and reads it. */
    private fun save(c: Context) { store(c).edit().putString(KEY, name).commit() }

    companion object {
        private const val KEY = "theme"
        private fun store(c: Context) = c.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        fun read(c: Context): ThemeChoice = store(c).getString(KEY, null).let { saved -> entries.find { it.name == saved } } ?: Phone
    }
}
