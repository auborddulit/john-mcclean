package io.github.auborddulit.johnmcclean.mail

import android.content.Context
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Le chiffrement, avec une clé d'essai : la vraie n'existe que sur un téléphone (Android Keystore). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoffreFortTest {
    private val contexte: Context = RuntimeEnvironment.getApplication()
    private val fichier get() = contexte.getSharedPreferences("coffre", Context.MODE_PRIVATE)
    private fun cle(n: Int): () -> SecretKey = { SecretKeySpec(ByteArray(32) { n.toByte() }, "AES") }
    private val compte = Compte("contact@exemple.fr", "contact", "imap.exemple.fr", 993, "mot « secret » é€")

    @Test
    fun `un compte range se relit et n'apparait jamais en clair`() {
        val coffre = CoffreFort(contexte, cle(1))
        coffre.ecrire("compte", compte.versTexte())
        assertEquals(compte, Compte.depuisTexte(coffre.lire("compte")!!))
        val brut = String(android.util.Base64.decode(fichier.getString("compte", ""), 0), Charsets.ISO_8859_1)
        assertFalse("secret" in brut)
        assertFalse("exemple" in brut)
        assertFalse("secret" in compte.toString())
    }

    @Test
    fun `la securite est gardee, et un compte d'avant ce reglage reste en SSL TLS`() {
        val starttls = compte.copy(port = 143, securite = Securite.STARTTLS)
        assertEquals(starttls, Compte.depuisTexte(starttls.versTexte()))
        val ancien = """{"adresse":"contact@exemple.fr","identifiant":"contact","serveur":"imap.exemple.fr","port":993,"motDePasse":"x"}"""
        assertEquals(Securite.TLS, Compte.depuisTexte(ancien)?.securite)
    }

    @Test
    fun `le meme secret donne deux textes differents`() {
        val coffre = CoffreFort(contexte, cle(1))
        coffre.ecrire("compte", "x"); val un = fichier.getString("compte", null)
        coffre.ecrire("compte", "x")
        assertNotEquals(un, fichier.getString("compte", null))
    }

    @Test
    fun `une autre cle, un fichier abime ou un secret deplace donnent absent, sans planter`() {
        val coffre = CoffreFort(contexte, cle(1))
        coffre.ecrire("compte", "x")
        assertNull(CoffreFort(contexte, cle(2)).lire("compte"))
        fichier.edit().putString("autre", fichier.getString("compte", null)).putString("abime", "AAAA").commit()
        assertNull(coffre.lire("autre"))
        assertNull(coffre.lire("abime"))
        assertNull(coffre.lire("inconnu"))
    }

    @Test
    fun `effacer efface`() {
        val coffre = CoffreFort(contexte, cle(1))
        coffre.ecrire("compte", "x")
        coffre.effacer("compte")
        assertFalse(fichier.contains("compte"))
    }
}
