package io.github.auborddulit.johnmcclean

import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Essais
import io.github.auborddulit.johnmcclean.tri.Expediteur
import io.github.auborddulit.johnmcclean.tri.Groupe
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class MailsViewModelTest {
    private val e = Essais()

    @After fun fermer() = e.fermer()

    private fun modele() = e.modele()
    private fun MailsViewModel.mail(uid: Long) = mails!!.single { it.uid == uid }
    private fun MailsViewModel.listes() = listes.expediteurs.associate { it.valeur to it.garder }

    /** Deux démarchages et un inconnu gardé, déjà triés par la fausse IA. */
    private fun trie(): MailsViewModel {
        e.connecter(); e.activerIa()
        e.lecture = {
            e.releve(e.mail(1, "julie@agence.example"), e.mail(2, "paul@agence.example"), e.mail(3, "ami@gmail.com"),
                liens = mapOf("ami@gmail.com" to Lien.ECRIT))
        }
        return modele().apply { ouverture() }
    }

    @Test
    fun `sans boite, l'app ne se connecte pas`() {
        val m = modele().apply { ouverture() }
        assertTrue(e.demandes.isEmpty())
        assertNull(m.mails)
        assertNull(m.etape)
    }

    @Test
    fun `le tri garde revient au lancement suivant, meme sans reseau`() {
        trie()
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_INTROUVABLE) }
        e.heure += 3_600_000
        val m = modele()
        assertEquals(listOf(3L, 2L, 1L), m.mails!!.map { it.uid })
        m.ouverture()
        assertEquals(ResultatConnexion.SERVEUR_INTROUVABLE, m.bilan.connexion)
        assertEquals(3, m.mails!!.size)
    }

    @Test
    fun `chaque ouverture analyse, sauf si l'analyse date de moins d'une minute`() {
        val m = trie()
        e.heure += 30_000; m.ouverture()
        assertEquals(1, e.demandes.size)
        e.heure += 60_000; m.ouverture()
        assertEquals(2, e.demandes.size)
    }

    @Test
    fun `un passage automatique se voit sur l'ecran ouvert`() {
        val m = trie()
        e.lecture = { e.releve(e.mail(4, "zoe@agence.example")) }
        runBlocking { e.trieur.passer(automatique = true) {} }
        assertEquals(4, m.mails!!.size)
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_MUET) }
        runBlocking { e.trieur.passer(automatique = true) {} }
        assertEquals(ResultatConnexion.SERVEUR_MUET, m.bilan.connexion)
    }

    @Test
    fun `une panne finie remet les passages automatiques a leur rythme`() {
        val m = trie()
        var reprises = 0
        m.surReprise = { reprises++ }
        m.analyser()
        assertEquals(0, reprises)
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_MUET) }
        m.analyser()
        e.lecture = { e.releve() }
        m.analyser()
        assertEquals(1, reprises)
    }

    @Test
    fun `garder ou ecarter note l'avis, sans rien demander au serveur, et s'annule`() {
        val m = trie()
        m.donnerAvis(m.mail(1), Avis.GARDER)
        assertEquals(Groupe.GARDE, m.mail(1).groupe)
        assertEquals(Categorie.DEMARCHAGE, m.mail(1).categorie)
        assertEquals(1, e.demandes.size)
        m.annulation!!.defaire()
        assertEquals(Groupe.A_TRIER, m.mail(1).groupe)
    }

    @Test
    fun `ecarter toute l'entreprise range ses mails deja la, et s'annule en entier`() {
        val m = trie()
        m.lister("agence.example", garder = false, depuis = m.mail(1))
        assertEquals(mapOf("agence.example" to false), m.listes())
        assertEquals(listOf(Groupe.ECARTE, Groupe.ECARTE, Groupe.GARDE), listOf(1L, 2L, 3L).map { m.mail(it).groupe })
        m.annulation!!.defaire()
        assertEquals(emptyMap<String, Boolean>(), m.listes())
        assertEquals(Groupe.A_TRIER, m.mail(2).groupe)
    }

    @Test
    fun `ecarter l'entreprise depuis un mail l'emporte sur l'ancien choix pour cette adresse`() {
        val m = trie()
        m.lister("julie@agence.example", garder = true)
        m.lister("agence.example", garder = false, depuis = m.mail(1))
        assertEquals(mapOf("agence.example" to false), m.listes())
        assertEquals(Groupe.ECARTE, m.mail(1).groupe)
        m.annulation!!.defaire()
        assertEquals(mapOf("julie@agence.example" to true), m.listes())
        assertEquals(Groupe.GARDE, m.mail(1).groupe)
    }

    @Test
    fun `un avis donne a la main n'est pas change par une liste`() {
        val m = trie()
        m.donnerAvis(m.mail(2), Avis.GARDER)
        m.lister("agence.example", garder = false, depuis = m.mail(1))
        assertEquals(Groupe.GARDE, m.mail(2).groupe)
    }

    @Test
    fun `ajouter a la main refuse un domaine partage et une saisie illisible`() {
        val m = trie()
        assertEquals(ErreurAjout.DOMAINE_PARTAGE, m.ajouter("Gmail.com", garder = false))
        assertEquals(ErreurAjout.ILLISIBLE, m.ajouter("bonjour", garder = false))
        assertNull(m.ajouter("ami@gmail.com", garder = false))
        assertEquals(mapOf("ami@gmail.com" to false), m.listes())
        m.retirer(Expediteur("ami@gmail.com", false))
        assertTrue(m.listes().isEmpty())
        m.annulation!!.defaire()
        assertEquals(mapOf("ami@gmail.com" to false), m.listes())
    }

    @Test
    fun `oublier le compte efface les mails, mais garde les listes et la cle`() {
        val m = trie()
        m.ajouter("agence.example", garder = false)
        val compte = CompteViewModel(e.app, e.coffre, { ResultatConnexion.REUSSIE }, Dispatchers.Unconfined)
        compte.surChangement = m::boiteChangee
        compte.oublier()
        assertNull(m.mails)
        assertTrue(e.stock.mails().isEmpty())
        assertNull(modele().mails)
        assertEquals(1, m.listes().size)
        assertEquals("cle-inventee", e.coffre.lire(CoffreFort.CLE_API))
    }

    @Test
    fun `la liste de l'ancienne version est effacee du telephone`() {
        e.coffre.ecrire(CoffreFort.ANCIENNE_LISTE, "x")
        CompteViewModel(e.app, e.coffre, { ResultatConnexion.REUSSIE }, Dispatchers.Unconfined)
        assertNull(e.coffre.lire(CoffreFort.ANCIENNE_LISTE))
    }

    @Test
    fun `les dates sont courtes`() {
        val jour = LocalDate.of(2026, 12, 25)
        fun a(j: LocalDate) = dateCourte(e.app, j.atTime(9, 42).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), jour)
        assertEquals("09:42", a(jour))
        assertEquals("hier", a(jour.minusDays(1)))
        assertEquals("23 déc.", a(jour.minusDays(2)))
        assertEquals("23 déc. 2025", a(jour.minusDays(367)))
        assertEquals("", dateCourte(e.app, 0, jour))
    }
}
