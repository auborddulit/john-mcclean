package io.github.auborddulit.johnmcclean.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainesTest {
    @Test
    fun `les domaines partages sont reconnus`() {
        for (d in listOf("gmail.com", "Outlook.com", "orange.fr", "free.fr", "yahoo.fr", "hotmail.co.uk", "live.com", "outlook.com.br")) {
            assertTrue(d, Domaines.partage(d))
        }
        for (d in listOf("exemple.fr", "gmail.com.exemple.fr", "mon-orange.fr", "live.exemple.fr")) assertFalse(d, Domaines.partage(d))
    }

    @Test
    fun `une saisie est mise au propre, ou refusee`() {
        assertEquals("paul@exemple.fr", Domaines.normaliser(" Paul@Exemple.FR "))
        assertEquals("exemple.fr", Domaines.normaliser("*@exemple.fr"))
        assertEquals("exemple.fr", Domaines.normaliser("@exemple.fr"))
        for (s in listOf("", "exemple", "paul@", "paul@exemple", "a b@exemple.fr", "https://exemple.fr", "a@b@exemple.fr", ".fr", "-a.fr")) {
            assertNull(s, Domaines.normaliser(s))
        }
    }
}
