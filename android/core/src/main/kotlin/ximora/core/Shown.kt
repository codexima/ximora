package ximora.core

import java.text.Normalizer

/** Which of Nouride's agents and chats belong on screen. The web client has the same rules in shown.ts. */
object Shown {
    /** The id of every project made here starts with this. Nouride shows ids in its agent list, so both clients know their own projects without a store of their own. */
    const val PREFIX = "ximora-"
    fun agent(id: String, main: String, listed: List<String>) = id == main || id.startsWith(PREFIX) || id in listed
    /** Chats that live in a chat app stay there. A gateway id is `platform:name`. */
    fun isChatApp(gateway: String) = gateway.substringBefore(':', "") in setOf("telegram", "discord", "whatsapp")
    /** Lowercase letters, digits and hyphens, at most the 32 characters that Nouride allows, without clashing with an existing one. */
    fun newProjectId(name: String, taken: Set<String>): String {
        val slug = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFKD).replace(Regex("[^a-z0-9]+"), "-").trimStart('-').take(21).trimEnd('-').ifEmpty { "project" }
        return generateSequence(1) { it + 1 }.map { if (it == 1) "$PREFIX$slug" else "$PREFIX$slug-$it" }.first { it !in taken }
    }
}
