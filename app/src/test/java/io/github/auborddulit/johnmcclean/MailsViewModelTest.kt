package io.github.auborddulit.johnmcclean

import android.app.Application
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.ListeMails
import io.github.auborddulit.johnmcclean.mail.Mail
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class MailsViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val coffre = CoffreFort(app) { SecretKeySpec(ByteArray(32), "AES") }
    private val mail = Mail(7, "Claire Martin", "claire@exemple.com", "Compte « rendu »", 1_000, "Bonjour 😀")
    private var reponse: Lecture = Lecture.Reussie(listOf(mail))
    private var heure = 10_000_000L
    private var lectures = 0
    private fun modele() = MailsViewModel(app, coffre, { lectures++; reponse }, Dispatchers.Unconfined, { heure })
    private fun connecter() = coffre.ecrire(CoffreFort.COMPTE, Compte("contact@exemple.fr", "contact", "imap.exemple.fr", 993, "x").versTexte())

    @Test
    fun `sans boite, l'app ne se connecte pas`() {
        val m = modele().apply { ouverture() }
        assertEquals(0, lectures)
        assertNull(m.liste)
        assertFalse(m.enCours)
    }

    @Test
    fun `la liste gardee revient au lancement suivant, meme sans reseau`() {
        connecter()
        modele().ouverture()
        reponse = Lecture.Ratee(ResultatConnexion.SERVEUR_INTROUVABLE)
        heure += 3_600_000
        val m = modele()
        assertEquals(ListeMails(listOf(mail), 10_000_000), m.liste)
        m.ouverture()
        assertEquals(Probleme.SERVEUR_INTROUVABLE, m.probleme)
        assertEquals(listOf(mail), m.liste?.mails)
        reponse = Lecture.Reussie(emptyList())
        m.actualiser()
        assertNull(m.probleme)
        assertEquals(emptyList<Mail>(), m.liste?.mails)
    }

    @Test
    fun `chaque ouverture relit, sauf si la lecture date de moins d'une minute`() {
        connecter()
        val m = modele().apply { ouverture() }
        heure += 30_000; m.ouverture()
        assertEquals(1, lectures)
        heure += 60_000; m.ouverture()
        assertEquals(2, lectures)
    }

    @Test
    fun `la liste est chiffree sur le telephone, et oublier le compte l'efface`() {
        connecter()
        val m = modele().apply { ouverture() }
        val brut = app.getSharedPreferences("coffre", 0).getString("mails", "")!!
        assertFalse("Claire" in String(android.util.Base64.decode(brut, 0), Charsets.ISO_8859_1))
        val compte = CompteViewModel(app, coffre, { ResultatConnexion.REUSSIE }, Dispatchers.Unconfined)
        compte.surChangement = m::boiteChangee
        compte.oublier()
        assertNull(m.liste)
        assertNull(coffre.lire(CoffreFort.MAILS))
        assertNull(modele().liste)
    }

    @Test
    fun `les dates sont courtes`() {
        val jour = LocalDate.of(2026, 12, 25)
        fun a(j: LocalDate) = dateCourte(app, j.atTime(9, 42).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), jour)
        assertEquals("09:42", a(jour))
        assertEquals("hier", a(jour.minusDays(1)))
        assertEquals("23 déc.", a(jour.minusDays(2)))
        assertEquals("23 déc. 2025", a(jour.minusDays(367)))
        assertEquals("", dateCourte(app, 0, jour))
    }
}
