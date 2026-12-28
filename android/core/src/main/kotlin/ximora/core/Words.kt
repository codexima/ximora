package ximora.core

import java.io.IOException

/** Text that is kept for later and translated when it is shown. Text from Nouride itself has no translation, and stays as it is. */
data class Said(val key: String, val args: Map<String, Any> = emptyMap())
fun said(key: String, vararg args: Pair<String, Any>) = Said(key, args.toMap())
/** Marks a key that is translated somewhere else, so shared/check.mjs can find it. */
fun word(key: String) = key
/** A failure whose cause can be told in the language on screen. Its plain message is the English one, for logs. */
open class SaidException(val said: Said) : IOException(Words.English.say(said))

/**
 * The interface's own words in one language. The English text in the code is the key; `translated` comes from
 * shared/words/, which the web client reads too, and `singular` is what a key becomes when `{n}` is 1.
 */
class Words(val language: String, private val translated: Map<String, String> = emptyMap(), private val singular: Map<String, String> = emptyMap()) {
    fun say(s: Said): String {
        val text = (if (s.args["n"]?.toString() == "1") singular[s.key] else null) ?: translated[s.key] ?: s.key
        return if (s.args.isEmpty()) text else NAME.replace(text) { m -> when (val v = s.args[m.groupValues[1]]) { null -> m.value; is Said -> say(v); else -> "$v" } }
    }
    companion object { private val NAME = Regex("\\{(\\w+)\\}"); val English = Words("en") }
}
