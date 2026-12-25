package io.github.auborddulit.johnmcclean

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.passage.ReglagesPassages
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Essais
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.johnmcclean.tri.ReponseIa
import io.github.auborddulit.kit.KitTheme
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp")
class EcranAccueilTest {
    @get:Rule val regle = createAndroidComposeRule<ComponentActivity>()

    private val e = Essais().apply { connecter() }
    private var comptes = 0
    private var programmations = 0
    private val passages by lazy { PassagesViewModel(e.app, ReglagesPassages(e.app), {}, { programmations++ }, Dispatchers.Unconfined) }
    private var ouvert: Groupe? = null

    @After fun fermer() = e.fermer()

    private fun ouvrir(iaActive: Boolean = true): MailsViewModel {
        val modele = e.modele()
        modele.ouverture()
        regle.setContent {
            KitTheme { EcranAccueil(modele, connecte = true, iaActive, passages, passages::choisirPrevenir, onReglages = {}, onCompte = { comptes++ }, onGroupe = { ouvert = it }) }
        }
        return modele
    }

    private fun aller(texte: String) = regle.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(texte))

    @Test
    fun `une panne de connexion se voit, meme liste defilee, et le tri garde reste la`() {
        e.lecture = { e.releve(*Array(20) { i -> e.mail(i + 1L, "client$i@exemple.com") }) }
        ouvrir(iaActive = false)
        regle.onNodeWithText("Mode test").assertIsDisplayed()
        regle.onNodeWithText("Pas encore triés · 20").assertIsDisplayed()
        regle.onNodeWithText("ajoute ta clé API Claude", substring = true).assertIsDisplayed()
        aller("Gardés")

        e.lecture = { Lecture.Ratee(ResultatConnexion.SERVEUR_INTROUVABLE) }
        regle.onNodeWithContentDescription("Analyser").performClick()
        regle.onNodeWithText("Serveur introuvable").assertIsDisplayed()
        regle.onNodeWithText("client19").assertIsDisplayed()
        regle.onNodeWithText("Voir le compte").performClick()
        assertEquals(1, comptes)

        e.lecture = { e.releve(disparus = (1L..20L).toSet()) }
        regle.onNodeWithText("Réessayer").performClick()
        regle.onNodeWithText("Aucun mail").assertIsDisplayed()
        regle.onNodeWithText("Serveur introuvable").assertDoesNotExist()
    }

    @Test
    fun `la question de la notification ne se pose qu'une fois`() {
        ouvrir()
        regle.onNodeWithText("Vers 18:00 en semaine", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Oui").performClick()
        regle.onNodeWithText("Une notification par jour ?").assertDoesNotExist()
        assertEquals(true, ReglagesPassages(e.app).prevenir)
        assertEquals(1, programmations)
    }

    @Test
    fun `garder, annuler, puis ecarter toute l'entreprise depuis le menu`() {
        e.activerIa()
        e.lecture = { e.releve(e.mail(1, "julie@agence.example"), e.mail(2, "claire@gmail.com")) }
        e.ia = { if ("claire" in it.expediteur) ReponseIa.Classe(Categorie.A_VERIFIER, 0.6, "Demande peu claire") else Essais.DEMARCHAGE }
        val modele = ouvrir()
        regle.onNodeWithText("À trier · 2").assertIsDisplayed()
        regle.onNodeWithText("À vérifier").assertIsDisplayed()
        regle.onNodeWithText("Offre commerciale non demandée").assertIsDisplayed()

        regle.onNodeWithContentDescription("Garder, claire").performClick()
        regle.onNodeWithText("À trier · 1").assertIsDisplayed()
        regle.onNodeWithText("Annuler").performClick()
        regle.onNodeWithText("À trier · 2").assertIsDisplayed()

        // Un domaine partagé n'est jamais proposé en entier.
        regle.onNodeWithContentDescription("Options pour claire").performClick()
        regle.onNodeWithText("Toujours écarter cette adresse").assertIsDisplayed()
        regle.onNodeWithText("Toujours écarter tout", substring = true).assertDoesNotExist()
        regle.onNodeWithText("Toujours garder cette adresse").performClick()
        regle.onNodeWithText("Ajouté à « Toujours garder »".replace("« ", "«\u00A0").replace(" »", "\u00A0»")).assertIsDisplayed()

        regle.onNodeWithContentDescription("Options pour julie").performClick()
        regle.onNodeWithText("Toujours écarter tout agence.example").performClick()
        regle.onNodeWithText("Rien à trier").assertIsDisplayed()
        assertEquals(mapOf("agence.example" to false, "claire@gmail.com" to true), modele.listes.expediteurs.associate { it.valeur to it.garder })
        regle.onNodeWithText("Écartés").performClick()
        assertEquals(Groupe.ECARTE, ouvert)
    }

    @Test
    fun `une panne de l'IA dit quoi faire`() {
        e.activerIa()
        e.lecture = { e.releve(e.mail(1, "a@exemple.com"), e.mail(2, "b@exemple.com")) }
        e.ia = { ReponseIa.Echec(PanneIa.CREDIT_EPUISE) }
        ouvrir()
        regle.onNodeWithText("Crédit épuisé").assertIsDisplayed()
        regle.onNodeWithText("L'IA n'a pas pu trier 2 mails. Ils n'ont pas bougé. Recharge ton crédit sur le site de Claude.").assertIsDisplayed()
        regle.onNodeWithText("Pas encore triés · 2").assertIsDisplayed()
    }

    @Test
    fun `sans dossier Envoyes, l'app demande lequel c'est`() {
        e.lecture = { d ->
            val r = e.releve(e.mail(1, "a@exemple.com")).releve
            Lecture.Reussie(if (d.dossierEnvoyes == null) r.copy(liens = emptyMap(), dossiersPossibles = listOf("Mes courriers")) else r)
        }
        ouvrir()
        regle.onNodeWithText("Choisir le dossier").performClick()
        regle.onNodeWithText("Mes courriers").performClick()
        regle.waitForIdle()
        assertEquals("Mes courriers", e.reglages.dossierEnvoyes)
        regle.onNodeWithText("Choisir le dossier").assertDoesNotExist()
    }
}
