package io.github.auborddulit.johnmcclean.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TexteDuMailTest {
    private fun html(source: String) = TexteDuMail.nettoyer(TexteDuMail.sansBalises(source))

    @Test
    fun `les balises, styles et signes codes deviennent du texte simple`() {
        assertEquals(
            "Bonjour à tous & merci… 10 €",
            html("<html><head><title>x</title><STYLE>p{color:red}</STYLE></head><!-- caché --><body><p>Bonjour<br>&agrave;&nbsp;tous &amp; merci&hellip;</p>10&nbsp;&#8364;<script>alert('a>b')</script></body>"),
        )
        assertEquals("a & b &inconnu; &#; &#xZZ; &#x110000;", html("a & b &inconnu; &#; &#xZZ; &#x110000;"))
        assertEquals("avant", html("avant<style>jamais fermé"))
        assertEquals("avant", html("avant<a href="))
    }

    @Test
    fun `les caracteres invisibles ou trompeurs disparaissent`() {
        assertEquals("ab cd", TexteDuMail.nettoyer("  a\u200B\u202Eb \r\n\t\u00A0\u034F c\u0000\u00ADd ".replace("\u0000", "")))
        assertEquals("a b", TexteDuMail.nettoyer("a\u0000b"))
    }

    @Test
    fun `la coupe respecte la longueur et les emojis`() {
        assertEquals("abc", TexteDuMail.couper("abc", 3))
        assertEquals("ab", TexteDuMail.couper("ab\uD83D\uDE00", 3))
    }

    @Test
    fun `un mail piege ne ralentit pas la lecture`() {
        val debut = System.nanoTime()
        for (motif in listOf("<style", "<", "&", "<!--", "&#")) html(motif.repeat(128 * 1024 / motif.length))
        assertTrue((System.nanoTime() - debut) / 1_000_000 < 2_000)
    }
}
