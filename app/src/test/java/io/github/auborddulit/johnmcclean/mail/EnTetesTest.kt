package io.github.auborddulit.johnmcclean.mail

import org.junit.Assert.assertEquals
import org.junit.Test

class EnTetesTest {
    private fun brut(texte: String) = String(texte.toByteArray(), Charsets.ISO_8859_1)

    @Test
    fun `l'expediteur se lit meme mal ecrit`() {
        assertEquals("Élan" to "a@exemple.com", EnTetes.expediteur("=?UTF-8?Q?=C3=89lan?= <a@exemple.com>"))
        assertEquals("Élan" to "a@exemple.com", EnTetes.expediteur(brut("Élan <a@exemple.com>")))
        assertEquals("a@exemple.com" to "a@exemple.com", EnTetes.expediteur("a@exemple.com"))
        assertEquals("Durand, Paul" to "a@exemple.com", EnTetes.expediteur("\"Durand, Paul\" <a@exemple.com>"))
        assertEquals("undisclosed" to "", EnTetes.expediteur("undisclosed"))
        assertEquals("" to "", EnTetes.expediteur(null))
        assertEquals("" to "", EnTetes.expediteur(""))
    }

    @Test
    fun `l'objet se lit code, non code, ou sur deux lignes`() {
        assertEquals("Réunion", EnTetes.texte("=?UTF-8?B?UsOpdW5pb24=?="))
        assertEquals("Réunion", EnTetes.texte(brut("Réunion")))
        assertEquals("Réunion", EnTetes.texte("Réunion"))
        assertEquals("un deux", EnTetes.texte("un\r\n deux"))
        assertEquals("=?inconnu?Q?abc?=", EnTetes.texte("=?inconnu?Q?abc?="))
    }
}
