package io.github.auborddulit.johnmcclean.tri

import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class TrieurTest {
    private val e = Essais()

    @After fun fermer() = e.fermer()

    private fun passer() = runBlocking { e.trieur.passer {} }

    @Test
    fun `les listes, puis les gens connus, puis l'IA`() {
        e.connecter(); e.activerIa()
        e.stock.ajouter(Expediteur("agence.example", garder = false))
        e.stock.ajouter(Expediteur("paul@agence.example", garder = true))
        e.lecture = {
            e.releve(
                e.mail(1, "Paul@Agence.example"), e.mail(2, "julie@agence.example"), e.mail(3, "client@exemple.com"),
                e.mail(4, "collegue@exemple.org"), e.mail(5, "x@sousdomaine-agence.example"),
                liens = mapOf("client@exemple.com" to Lien.ECRIT, "collegue@exemple.org" to Lien.MEME_DOMAINE, "julie@agence.example" to Lien.ECRIT),
            )
        }
        assertEquals(Bilan(), passer())
        assertEquals(Origine.TOUJOURS_GARDER to Groupe.GARDE, e.trie(1).run { origine to groupe })
        assertEquals(Origine.TOUJOURS_ECARTER to Groupe.ECARTE, e.trie(2).run { origine to groupe })
        assertEquals(Origine.CONNU to Groupe.GARDE, e.trie(3).run { origine to groupe })
        assertEquals(Origine.IA to Groupe.A_TRIER, e.trie(4).run { origine to groupe })
        // Seuls les inconnus partent, avec l'indice pour le collègue d'un contact.
        assertEquals(
            mapOf("x (x@sousdomaine-agence.example)" to Lien.AUCUN, "collegue (collegue@exemple.org)" to Lien.MEME_DOMAINE),
            e.envoyes.associate { it.expediteur to it.lien },
        )
    }

    @Test
    fun `sans cle ou sans accord, rien ne part et le mail reste pas encore trie`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        passer()
        e.coffre.ecrire(CoffreFort.CLE_API, "cle-inventee")
        e.lecture = { e.releve() }
        passer()
        assertTrue(e.envoyes.isEmpty())
        assertEquals(Groupe.PAS_TRIE, e.trie(1).groupe)
        e.reglages.accord = true
        passer()
        assertEquals(Groupe.A_TRIER, e.trie(1).groupe)
    }

    @Test
    fun `retirer l'accord pendant le tri arrete les envois suivants`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        e.pendantIa = { e.reglages.accord = false }
        passer()
        assertEquals(1, e.envoyes.size)
    }

    @Test
    fun `un mail deja trie ne repart jamais vers l'IA`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        passer(); passer()
        assertEquals(2, e.envoyes.size)
        assertEquals(1L to 2L, e.demandes[1].uidValidite to e.demandes[1].dernierUid)
        assertEquals(setOf(1L, 2L), e.demandes[1].suivis)
    }

    @Test
    fun `une reponse invalide donne A verifier`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        e.ia = { ReponseIa.Invalide }
        passer()
        assertEquals(Categorie.A_VERIFIER, e.trie(1).categorie)
        assertEquals("Réponse de l'IA inutilisable", e.trie(1).raison)
    }

    @Test
    fun `une panne arrete les appels, et le tri reprend plus tard`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        e.ia = { ReponseIa.Echec(PanneIa.CREDIT_EPUISE) }
        assertEquals(PanneIa.CREDIT_EPUISE, passer().ia)
        assertEquals(1, e.envoyes.size)
        assertTrue(e.stock.mails().all { it.groupe == Groupe.PAS_TRIE })
        e.lecture = { e.releve() }
        e.ia = { Essais.DEMARCHAGE }
        assertNull(passer().ia)
        assertTrue(e.stock.mails().all { it.groupe == Groupe.A_TRIER })
    }

    @Test
    fun `un seul mail refuse ne bloque pas les autres`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        e.ia = { if ("b@" in it.expediteur) ReponseIa.Echec(PanneIa.DEMANDE_REFUSEE) else Essais.DEMARCHAGE }
        assertEquals(PanneIa.DEMANDE_REFUSEE, passer().ia)
        assertEquals(Groupe.A_TRIER, e.trie(1).groupe)
        assertEquals(Groupe.PAS_TRIE, e.trie(2).groupe)
    }

    @Test
    fun `un passage automatique ne represente un mail refuse qu'une fois par jour`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        e.ia = { ReponseIa.Echec(PanneIa.DEMANDE_REFUSEE) }
        fun automatique() = runBlocking { e.trieur.passer(automatique = true) {} }
        automatique()
        e.lecture = { e.releve() }
        assertEquals(PanneIa.DEMANDE_REFUSEE, automatique().ia)
        assertEquals(1, e.envoyes.size)
        passer() // l'utilisateur a touché « Analyser »
        assertEquals(2, e.envoyes.size)
        e.heure += 24 * 3_600_000L
        automatique()
        assertEquals(3, e.envoyes.size)
    }

    @Test
    fun `changer de boite pendant un passage n'y laisse aucun ancien mail`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        e.pendantIa = { e.connecter("imap.exemple.net"); e.trieur.verifierBoite() }
        assertEquals(Bilan(), passer())
        assertEquals(1, e.envoyes.size)
        assertTrue(e.stock.mails().isEmpty())
        assertNull(e.reglages.uidValidite)
    }

    @Test
    fun `oublier le compte pendant la lecture n'y laisse rien non plus`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.coffre.effacer(CoffreFort.COMPTE); e.releve(e.mail(1, "a@exemple.com")) }
        passer()
        assertTrue(e.envoyes.isEmpty())
        assertTrue(e.stock.mails().isEmpty())
    }

    @Test
    fun `le bilan et le debut d'une panne restent apres une fermeture`() {
        e.connecter(); e.activerIa()
        val debut = e.heure
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_MUET) }
        passer()
        e.heure += 3_600_000L
        passer()
        assertEquals(Bilan(connexion = ResultatConnexion.SERVEUR_MUET), ReglagesTri(e.app).bilan)
        assertEquals(debut, e.reglages.enPanneDepuis)
        e.lecture = { Lecture.Reussie(e.releve().releve.copy(dossiersPossibles = listOf("Boîte 2"))) }
        passer()
        assertEquals(Bilan(dossiersPossibles = listOf("Boîte 2")), ReglagesTri(e.app).bilan)
        assertEquals(0L, e.reglages.enPanneDepuis)
    }

    @Test
    fun `la limite du jour borne les appels, et repart le lendemain`() {
        e.connecter(); e.activerIa()
        e.reglages.limiteParJour = 2
        e.lecture = { e.releve(*Array(3) { i -> e.mail(i + 1L, "a$i@exemple.com") }) }
        assertEquals(PanneIa.LIMITE_DU_JOUR, passer().ia)
        assertEquals(2, e.envoyes.size)
        e.lecture = { e.releve() }
        passer()
        assertEquals(2, e.envoyes.size)
        e.heure += 24 * 3_600_000L
        assertNull(passer().ia)
        assertEquals(3, e.envoyes.size)
    }

    @Test
    fun `une offre dont l'IA n'est pas assez sure est a verifier`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        e.ia = { ReponseIa.Classe(Categorie.DEMARCHAGE, 0.89, "Peut-être une offre") }
        passer()
        assertEquals(Categorie.A_VERIFIER, e.trie(1).affichee)
        assertEquals(Categorie.DEMARCHAGE, e.trie(1).copy(score = 0.9).affichee)
    }

    @Test
    fun `tant que le dossier Envoyes est inconnu, rien ne part`() {
        e.connecter(); e.activerIa()
        e.lecture = { d ->
            val r = e.releve(e.mail(1, "a@exemple.com")).releve
            if (d.dossierEnvoyes == null) Lecture.Reussie(r.copy(liens = emptyMap(), dossiersPossibles = listOf("Boîte 2")))
            else Lecture.Reussie(r.copy(mails = emptyList()))
        }
        assertEquals(listOf("Boîte 2"), passer().dossiersPossibles)
        assertTrue(e.envoyes.isEmpty())
        e.reglages.dossierEnvoyes = "Boîte 2"
        passer()
        assertEquals(setOf("a@exemple.com"), e.demandes[1].sansLien)
        assertEquals(1, e.envoyes.size)
    }

    @Test
    fun `sans connexion, tout reste en l'etat`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        passer()
        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_MUET) }
        assertEquals(ResultatConnexion.SERVEUR_MUET, passer().connexion)
        assertEquals(1, e.stock.mails().size)
    }

    @Test
    fun `les mails partis de la boite quittent la liste, et une nouvelle numerotation efface tout`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        passer()
        e.lecture = { e.releve(disparus = setOf(1)) }
        passer()
        assertEquals(listOf(2L), e.stock.mails().map { it.uid })
        e.lecture = { e.releve(e.mail(9, "c@exemple.com"), validite = 2) }
        passer()
        assertEquals(listOf(9L), e.stock.mails().map { it.uid })
    }

    @Test
    fun `un mail juge puis range ailleurs n'est plus montre, mais son avis reste`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        passer()
        e.stock.modifier(1) { it.copy(avis = Avis.GARDER) }
        e.lecture = { e.releve(disparus = setOf(1)) }
        passer()
        assertEquals(setOf(1L, 2L), e.demandes[1].suivis)
        assertEquals(listOf(2L), e.modele().mails!!.map { it.uid })
        assertEquals(Avis.GARDER, e.trie(1).avis)
        passer()
        assertEquals(setOf(2L), e.demandes[2].suivis)
    }

    @Test
    fun `une autre boite repart de zero, le meme compte garde ses avis`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        passer()
        e.stock.modifier(1) { it.copy(avis = Avis.ECARTER) }
        e.connecter()
        e.trieur.verifierBoite()
        assertEquals(Avis.ECARTER, e.trie(1).avis)
        e.connecter("imap.exemple.net")
        e.trieur.verifierBoite()
        assertTrue(e.stock.mails().isEmpty())
        assertNull(e.reglages.uidValidite)
    }

    @Test
    fun `le contenu des mails est chiffre, et le texte est raccourci une fois trie`() {
        e.connecter(); e.activerIa()
        e.lecture = { e.releve(e.mail(1, "claire@exemple.com", "Confidentiel " + "x".repeat(1400))) }
        passer()
        assertEquals(1413, e.envoyes.single().texte.length)
        assertEquals(300, e.trie(1).texte.length)
        val ligne = e.base.acces().ligne(1)!!.contenu
        assertFalse("claire" in String(android.util.Base64.decode(ligne, 0), Charsets.ISO_8859_1))
        val fichiers = File(e.app.dataDir, "shared_prefs").listFiles().orEmpty().joinToString { it.readText() }
        assertFalse("claire" in fichiers || "cle-inventee" in fichiers || "Confidentiel" in fichiers)
    }

    @Test
    fun `des mails devenus illisibles sont releves de nouveau`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com")) }
        passer()
        e.base.acces().ecrire(listOf(LigneTri(1, 0, "abime")))
        passer()
        assertNull(e.demandes[1].uidValidite)
        assertEquals("a@exemple.com", e.trie(1).adresse)
    }

    @Test
    fun `mails et reponses ne s'ecrivent pas dans les messages techniques`() {
        e.connecter()
        e.lecture = { e.releve(e.mail(1, "claire@exemple.com")) }
        passer()
        assertEquals("MailTrie(…)", e.trie(1).toString())
        assertFalse("claire" in MailPourIa("claire", "o", "t", Lien.AUCUN).toString())
    }
}
