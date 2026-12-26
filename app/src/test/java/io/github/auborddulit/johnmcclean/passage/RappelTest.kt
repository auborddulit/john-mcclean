package io.github.auborddulit.johnmcclean.passage

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import io.github.auborddulit.johnmcclean.mail.BilanRangement
import io.github.auborddulit.johnmcclean.mail.PanneRangement
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Essais
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.johnmcclean.tri.ReponseIa
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La notification du jour, avec une horloge et une boîte inventées. Le 25 décembre 2026 est un vendredi. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class RappelTest {
    private val e = Essais().apply { connecter(); activerIa() }
    private val reglages = ReglagesPassages(e.app).apply { prevenir = true }
    private val rappel = Rappel(e.app, e.stock, e.reglages, reglages) { e.heure }
    private val notifications = e.app.getSystemService(NotificationManager::class.java)
    private val alarmes = shadowOf(e.app.getSystemService(AlarmManager::class.java))

    init {
        autoriser(true)
        horloge(25, 10)
        e.ia = { if ("claire" in it.expediteur) ReponseIa.Classe(Categorie.A_VERIFIER, 0.6, "Peu clair") else Essais.DEMARCHAGE }
    }

    @After fun fermer() = e.fermer()

    private fun autoriser(oui: Boolean) = shadowOf(e.app).run {
        if (oui) grantPermissions(Manifest.permission.POST_NOTIFICATIONS) else denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(notifications).setNotificationsEnabled(oui)
    }

    /** L'heure des deux alarmes, qui est toujours la même. */
    private fun alarme() = alarmes.scheduledAlarms.also { assertEquals(2, it.size) }.map { it.triggerAtMs }.distinct().single()

    private fun instant(jour: Int, heure: Int, minute: Int = 0) =
        LocalDateTime.of(2026, 12, 1, heure, minute).plusDays(jour - 1L).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun horloge(jour: Int, heure: Int, minute: Int = 0) { e.heure = instant(jour, heure, minute) }

    private fun passer() = runBlocking { e.trieur.passer(automatique = true) {} }

    /** La notification affichée, « titre | texte », puis balayée. Null s'il n'y en a pas. */
    private fun lue(): String? = notifications.activeNotifications.singleOrNull()?.notification?.extras
        ?.let { "${it.getCharSequence(Notification.EXTRA_TITLE)} | ${it.getCharSequence(Notification.EXTRA_TEXT)}" }
        .also { notifications.cancelAll() }

    @Test
    fun `a l'heure dite, des chiffres seulement, une seule fois`() {
        rappel.programmer()
        assertEquals(instant(25, 18), alarme())
        e.lecture = { e.releve(e.mail(1, "a@agence.example"), e.mail(2, "b@agence.example"), e.mail(3, "claire@exemple.com")) }
        passer()
        rappel.verifier()
        assertNull(lue())

        horloge(25, 18, 1)
        rappel.verifier()
        assertEquals("3 nouveaux mails à trier | 2 démarchages · 1 à vérifier", lue())
        rappel.verifier()
        assertNull(lue())
        // La suivante saute le week-end, et ne compte plus les mêmes mails.
        assertEquals(instant(28, 18), alarme())
        horloge(28, 18)
        rappel.verifier()
        assertNull(lue())
    }

    @Test
    fun `les mails deja ranges ne comptent pas, un seul s'ecrit au singulier`() {
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example"), e.mail(2, "b@agence.example")) }
        passer()
        e.stock.modifier(1) { it.copy(avis = Avis.ECARTER) }
        horloge(25, 18)
        rappel.verifier()
        assertEquals("1 nouveau mail à trier | 1 démarchage", lue())
    }

    @Test
    fun `un jour calme reste silencieux`() {
        rappel.programmer()
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertNull(lue())
    }

    @Test
    fun `une cle refusee s'annonce, meme sans nouveau mail`() {
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example")) }
        e.ia = { ReponseIa.Echec(PanneIa.CLE_REFUSEE) }
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertEquals("Le tri est arrêté | Clé API refusée. Touche pour voir quoi faire.", lue())
    }

    @Test
    fun `panne et nouveaux mails tiennent dans la meme notification`() {
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example")) }
        passer()
        e.lecture = { Lecture.Ratee(ResultatConnexion.IDENTIFIANTS_REFUSES) }
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertEquals("Le tri est arrêté | Connexion refusée · 1 nouveau mail à trier", lue())
    }

    @Test
    fun `une coupure passagere ne s'annonce que si elle dure`() {
        rappel.programmer()
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_MUET) }
        horloge(25, 17)
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertNull(lue())
        horloge(28, 18)
        passer()
        rappel.verifier()
        assertEquals("Le tri est arrêté | Le serveur ne répond pas. Touche pour voir quoi faire.", lue())
    }

    @Test
    fun `un telephone eteint a l'heure dite rattrape la notification, mais pas un jour non choisi`() {
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example")) }
        passer()
        horloge(27, 11) // dimanche
        rappel.verifier()
        assertNull(lue())
        horloge(29, 9) // mardi, éteint tout le lundi
        rappel.verifier()
        assertEquals("1 nouveau mail à trier | 1 démarchage", lue())
        assertEquals(instant(29, 18), reglages.prochaine)
    }

    @Test
    fun `eteinte ou sans jour choisi, plus d'alarme`() {
        rappel.programmer()
        reglages.jours = emptySet()
        rappel.programmer()
        assertTrue(alarmes.scheduledAlarms.isEmpty())
        reglages.jours = setOf(DayOfWeek.SUNDAY)
        reglages.heure = LocalTime.of(7, 45)
        rappel.programmer()
        assertEquals(instant(27, 7, 45), alarme())
        reglages.prevenir = false
        rappel.programmer()
        assertTrue(alarmes.scheduledAlarms.isEmpty())
        assertEquals(0L, reglages.prochaine)
    }

    @Test
    fun `si Android bloque la notification, les mails seront annonces plus tard`() {
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example")) }
        passer()
        autoriser(false)
        horloge(25, 18)
        rappel.verifier()
        assertNull(lue())
        autoriser(true)
        horloge(28, 18)
        rappel.verifier()
        assertEquals("1 nouveau mail à trier | 1 démarchage", lue())
    }

    @Test
    fun `hors mode test, elle dit combien ont ete ranges, une seule fois`() {
        e.trieur.verifierBoite()
        e.couperModeTest()
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example"), e.mail(2, "b@agence.example"), e.mail(3, "claire@exemple.com")) }
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertEquals(false, versHistorique())
        assertEquals("1 mail à vérifier | 2 démarchages rangés", lue())

        horloge(28, 10)
        e.lecture = { e.releve(e.mail(4, "c@agence.example")) }
        passer()
        horloge(28, 18)
        rappel.verifier()
        assertEquals(true, versHistorique())
        assertEquals("1 démarchage rangé | Touche pour vérifier.", lue())
        horloge(29, 18)
        rappel.verifier()
        assertNull(lue())
    }

    @Test
    fun `un dossier de rangement disparu arrete le tri et se dit`() {
        e.trieur.verifierBoite()
        e.couperModeTest()
        rappel.programmer()
        e.lecture = { e.releve(e.mail(1, "a@agence.example")) }
        e.issue = { null }
        e.bilanRangement = BilanRangement(PanneRangement.DOSSIER_INTROUVABLE)
        passer()
        horloge(25, 18)
        rappel.verifier()
        assertTrue(lue()!!.startsWith("Le tri est arrêté | Dossier de rangement introuvable"))
    }

    /** Vrai si toucher la notification ouvre l'historique. */
    private fun versHistorique() = shadowOf(notifications.activeNotifications.single().notification.contentIntent)
        .savedIntent.getBooleanExtra(io.github.auborddulit.johnmcclean.MainActivity.HISTORIQUE, false)
}
