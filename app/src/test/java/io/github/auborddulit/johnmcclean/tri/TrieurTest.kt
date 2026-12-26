package io.github.auborddulit.johnmcclean.tri

import io.github.auborddulit.johnmcclean.mail.BilanRangement
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Issue
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.PanneRangement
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
        assertEquals(Categorie.A_VERIFIER, e.trie(1).affichee(90))
        assertEquals(Categorie.DEMARCHAGE, e.trie(1).copy(score = 0.9).affichee(90))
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

    private val adresses = listOf("pub@agence.example", "doute@agence.example", "vrai@exemple.com")

    /** Un démarchage sûr, un moins sûr, et un vrai mail. */
    private fun recevoir() {
        e.connecter(); e.activerIa()
        e.trieur.verifierBoite() // la boîte est déjà connue : sinon, tout repart en mode test
        e.ia = {
            when {
                "doute" in it.expediteur -> ReponseIa.Classe(Categorie.DEMARCHAGE, 0.89, "Peut-être")
                "vrai" in it.expediteur -> ReponseIa.Classe(Categorie.NORMAL, 0.99, "Client")
                else -> Essais.DEMARCHAGE
            }
        }
        e.lecture = { e.releve(*adresses.mapIndexed { i, a -> e.mail(i + 1L, a) }.toTypedArray()) }
    }

    @Test
    fun `en mode test, aucun mail n'est deplace`() {
        assertTrue(e.reglages.modeTest)
        recevoir()
        e.reglages.choisirDossier(Essais.PUB)
        passer()
        assertTrue(e.ordres.isEmpty())
        assertEquals(Groupe.A_TRIER, e.trie(1).groupe)
    }

    @Test
    fun `hors mode test, seul un demarchage sur est range, avec sa trace`() {
        recevoir()
        e.stock.ajouter(Expediteur("ecarte.example", garder = false))
        val avant = e.lecture
        e.lecture = { d -> (avant(d) as Lecture.Reussie).let { l -> Lecture.Reussie(l.releve.copy(mails = l.releve.mails + e.mail(4, "x@ecarte.example"))) } }
        e.couperModeTest()
        assertEquals(Bilan(), passer())
        val ordre = e.ordres.single()
        assertEquals(listOf("INBOX", "INBOX.Pub"), listOf(ordre.de, ordre.vers))
        assertEquals(setOf(1L, 4L), ordre.mails.map { it.uid }.toSet())
        assertEquals(setOf(2L, 3L), e.stock.mails().map { it.uid }.toSet())
        assertEquals(setOf("pub@agence.example", "x@ecarte.example"), e.stock.deplacements().map { it.mail.adresse }.toSet())
        assertTrue(e.stock.deplacements().all { it.uid!! >= 500 && !it.remis && !it.annonce && it.dossier == "INBOX.Pub" })
        // Rien de plus au passage suivant.
        e.lecture = { e.releve() }
        passer()
        assertEquals(1, e.ordres.size)
    }

    @Test
    fun `le seuil choisi s'applique, jamais aux mails de l'IA en dessous`() {
        recevoir()
        e.couperModeTest()
        e.reglages.seuil = 85
        passer()
        assertEquals(setOf(1L, 2L), e.ordres.single().mails.map { it.uid }.toSet())
        e.reglages.seuil = 12
        assertEquals(70, e.reglages.seuil)
    }

    @Test
    fun `sans reponse du serveur, le mail attend et part au passage suivant, une seule fois`() {
        recevoir()
        e.couperModeTest()
        e.issue = { null }
        e.bilanRangement = BilanRangement(connexion = ResultatConnexion.SERVEUR_MUET)
        assertEquals(ResultatConnexion.SERVEUR_MUET, passer().connexion)
        assertEquals(Groupe.EN_ATTENTE, e.trie(1).groupe)

        // Il était parti juste avant la coupure : il a quitté la boîte, mais sa trace n'est pas perdue.
        e.lecture = { e.releve(disparus = setOf(1)) }
        e.issue = { Issue.Arrive(77, 1, it.messageId) }
        e.bilanRangement = BilanRangement()
        assertEquals(Bilan(), passer())
        assertEquals(77L, e.stock.deplacements().single().uid)
        assertTrue(e.stock.mails().none { it.uid == 1L })
    }

    @Test
    fun `un dossier disparu se dit, et le mail attend`() {
        recevoir()
        e.couperModeTest()
        e.issue = { null }
        e.bilanRangement = BilanRangement(PanneRangement.DOSSIER_INTROUVABLE)
        assertEquals(PanneRangement.DOSSIER_INTROUVABLE, passer().rangement)
        assertEquals(PanneRangement.DOSSIER_INTROUVABLE, e.reglages.bilan.rangement)
        assertEquals(Groupe.EN_ATTENTE, e.trie(1).groupe)
    }

    @Test
    fun `remettre le mode test, garder ou changer de boite arrete le rangement en route`() {
        listOf<() -> Unit>(
            { e.trieur.remettreModeTest() },
            { e.stock.modifier(1) { it.copy(avis = Avis.GARDER) } },
            { e.connecter("autre.exemple.fr") },
        ).forEach { geste ->
            e.stock.toutVider()
            recevoir()
            e.couperModeTest()
            e.pendantRangement = geste
            val ordres = e.ordres.size
            passer()
            assertEquals(ordres + 1, e.ordres.size)
            assertEquals(emptyList<Deplacement>(), e.stock.deplacements())
        }
    }

    @Test
    fun `un mail remis reste dans la boite pour de bon`() {
        recevoir()
        e.couperModeTest()
        passer()
        val d = e.stock.deplacements().single()
        assertEquals(Retour.REMIS, runBlocking { e.trieur.remettre(d.id) })
        val retour = e.ordres.last()
        assertEquals(listOf("INBOX.Pub", "INBOX"), listOf(retour.de, retour.vers))
        assertEquals(d.uid, retour.mails.single().uid)
        assertTrue(e.stock.deplacements().single().remis)
        val revenu = e.stock.mails().single { it.adresse == "pub@agence.example" }
        assertEquals(Groupe.GARDE, revenu.groupe)
        // Le passage suivant le relève sous son nouveau numéro : il est déjà connu.
        e.lecture = { e.releve(e.mail(revenu.uid, "pub@agence.example")) }
        val appels = e.envoyes.size
        passer()
        assertEquals(2 to appels, e.ordres.size to e.envoyes.size)
        // Une deuxième demande ne fait rien.
        assertEquals(Retour.INTROUVABLE, runBlocking { e.trieur.remettre(d.id) })
    }

    @Test
    fun `un mail remis sans numero, ou depuis la messagerie, est reconnu et garde`() {
        recevoir()
        e.couperModeTest()
        passer()
        val d = e.stock.deplacements().single()
        val appels = e.envoyes.size
        e.lecture = { e.releve(e.mail(9, "pub@agence.example").copy(messageId = "<1@essai.example>")) }
        passer()
        assertEquals(Avis.GARDER, e.trie(9).avis)
        assertTrue(e.stock.deplacement(d.id)!!.remis)
        assertEquals(1 to appels, e.ordres.size to e.envoyes.size)
    }

    @Test
    fun `un retour impossible laisse la trace et dit pourquoi`() {
        recevoir()
        e.couperModeTest()
        passer()
        val id = e.stock.deplacements().single().id
        fun remettre(issue: Issue?, bilan: BilanRangement): Retour {
            e.issue = { issue }; e.bilanRangement = bilan
            return runBlocking { e.trieur.remettre(id) }
        }
        assertEquals(Retour.SANS_CONNEXION, remettre(null, BilanRangement(connexion = ResultatConnexion.SERVEUR_MUET)))
        assertEquals(Retour.REFUSE, remettre(null, BilanRangement(PanneRangement.REFUSE)))
        assertEquals(Retour.INTROUVABLE, remettre(Issue.Absent, BilanRangement()))
        assertFalse(e.stock.deplacements().single().remis)
        assertEquals(Retour.REMIS, remettre(Issue.Arrive(8, 1, ""), BilanRangement()))
    }

    @Test
    fun `l'historique s'efface apres trois mois, et avec la boite`() {
        recevoir()
        e.couperModeTest()
        passer()
        e.lecture = { e.releve() }
        e.heure += 89L * 24 * 3_600_000
        passer()
        assertEquals(1, e.stock.deplacements().size)
        e.heure += 2L * 24 * 3_600_000
        passer()
        assertEquals(0, e.stock.deplacements().size)

        e.lecture = { e.releve(e.mail(20, "pub@agence.example")) }
        passer()
        assertEquals(1, e.stock.deplacements().size)
        e.connecter("autre.exemple.fr")
        e.trieur.verifierBoite()
        assertEquals(0, e.stock.deplacements().size)
        // La nouvelle boîte recommence en mode test.
        assertTrue(e.reglages.modeTest)
        assertNull(e.reglages.dossier)
    }

    @Test
    fun `une boite renumerotee garde l'historique et les avis`() {
        recevoir()
        e.couperModeTest()
        passer()
        e.stock.modifier(2) { it.copy(avis = Avis.GARDER) }
        val appels = e.envoyes.size
        e.lecture = { e.releve(e.mail(1, "doute@agence.example").copy(messageId = "<2@essai.example>"), validite = 2) }
        passer()
        assertEquals(Avis.GARDER, e.trie(1).avis)
        assertEquals(1 to appels, e.stock.deplacements().size to e.envoyes.size)
    }

    @Test
    fun `l'historique est illisible dans le telephone et dans les messages techniques`() {
        recevoir()
        e.couperModeTest()
        passer()
        val ligne = e.base.acces().deplacements().single().contenu
        assertFalse("pub@" in ligne || "pub@" in String(android.util.Base64.decode(ligne, 0), Charsets.ISO_8859_1))
        assertEquals("Deplacement(…)", e.stock.deplacements().single().toString())
    }

    /** La base de la version 0.1.15, déjà sur le téléphone. */
    @Test
    fun `la mise a jour garde le tri et les listes`() {
        val nom = "ancienne"
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(e.app.getDatabasePath(nom).apply { parentFile!!.mkdirs() }, null).use { b ->
            b.execSQL("CREATE TABLE IF NOT EXISTS `tri` (`uid` INTEGER NOT NULL, `recu` INTEGER NOT NULL, `contenu` TEXT NOT NULL, PRIMARY KEY(`uid`))")
            b.execSQL("CREATE TABLE IF NOT EXISTS `liste` (`valeur` TEXT NOT NULL, `garder` INTEGER NOT NULL, PRIMARY KEY(`valeur`))")
            b.execSQL("INSERT INTO tri VALUES (1, 2, 'x')")
            b.execSQL("INSERT INTO liste VALUES ('agence.example', 0)")
            b.version = 1
        }
        val base = androidx.room.Room.databaseBuilder(e.app, Base::class.java, nom).addMigrations(Base.VERS_2).allowMainThreadQueries().build()
        assertEquals(listOf(LigneTri(1, 2, "x")), base.acces().lignes())
        assertEquals(listOf(Expediteur("agence.example", false)), base.acces().expediteurs())
        assertNull(base.acces().dernierDeplacement())
        base.close()
    }
}
