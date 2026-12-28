package ximora.app

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ximora.core.Said
import ximora.core.SaidException
import ximora.core.Words
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Indonesian, English, or whatever the phone uses. Kept on the phone. Until someone picks, the brand's own setting counts. */
enum class LanguageChoice(val id: String) {
    Indonesian("id"), English("en"), Phone("device");

    /** Any language the app doesn't speak becomes English. Older Android versions call Indonesian "in". */
    fun language(): String = if (this != Phone) id else if (Resources.getSystem().configuration.locales[0].language in setOf("id", "in")) "id" else "en"
    fun apply(c: Context) { store(c).edit().putString(KEY, id).apply(); AppWords.load(c) }

    companion object {
        private const val KEY = "language"
        private fun store(c: Context) = c.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        private fun find(id: String?) = entries.find { it.id == id }
        fun read(c: Context): LanguageChoice = find(store(c).getString(KEY, null)) ?: find(readJson(c, "brand.json")["language"]?.jsonPrimitive?.content) ?: Phone
    }
}

private fun readJson(c: Context, file: String): JsonObject = Json.parseToJsonElement(c.assets.open(file).use { it.readBytes().decodeToString() }).jsonObject

/** The words on screen now. Being Compose state, every text that was drawn from it is drawn again when the language changes. */
object AppWords {
    var current by mutableStateOf(Words.English); private set
    fun load(c: Context) {
        val language = LanguageChoice.read(c).language(); if (language == current.language && current !== Words.English) return
        fun words(file: String) = readJson(c, file).mapValues { it.value.jsonPrimitive.content }
        current = if (language == "en") Words("en", singular = words("one.json")) else Words(language, words("$language.json"))
    }
}

/** The text for an English key, in the language on screen. */
fun tr(key: String, vararg args: Pair<String, Any>) = AppWords.current.say(Said(key, args.toMap()))
fun say(s: Said) = AppWords.current.say(s)
/** What went wrong, in the language on screen when the app knows the cause. */
fun reasonOf(e: Throwable, otherwise: String) = (e as? SaidException)?.let { say(it.said) } ?: e.message ?: otherwise
/** "28 Des" or "Dec 28". */
fun shortDate(at: Long): String { val l = Locale.forLanguageTag(AppWords.current.language); return SimpleDateFormat(DateFormat.getBestDateTimePattern(l, "dMMM"), l).format(Date(at)) }
