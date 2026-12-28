package ximora.core

import kotlin.test.Test
import kotlin.test.assertEquals

class WordsTest {
    private val indonesian = Words("id", mapOf("{n} steps" to "{n} langkah", "Failed: {reason}" to "Gagal: {reason}", "Nouride answered {code}." to "Nouride menjawab {code}."))
    private val english = Words("en", singular = mapOf("{n} steps" to "{n} step"))
    @Test fun `singulars, only where the language has them`() { assertEquals("1 step", english.say(said("{n} steps", "n" to 1))); assertEquals("2 steps", english.say(said("{n} steps", "n" to 2L))); assertEquals("1 langkah", indonesian.say(said("{n} steps", "n" to 1))) }
    @Test fun `a cause inside a sentence is translated too`() = assertEquals("Gagal: Nouride menjawab 500.", indonesian.say(said("Failed: {reason}", "reason" to said("Nouride answered {code}.", "code" to 500))))
    @Test fun `what Nouride says stays as it is`() = assertEquals("Straight from {Nouride}", indonesian.say(Said("Straight from {Nouride}")))
    @Test fun `a failure has a plain message for logs`() { assertEquals("Nouride answered 409.", NourideRejected(409, said("Nouride answered {code}.", "code" to 409)).message) }
}
