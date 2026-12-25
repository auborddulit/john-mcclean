package io.github.auborddulit.johnmcclean

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Mail
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.kit.KitTheme
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp")
class EcranAccueilTest {
    @get:Rule val regle = createAndroidComposeRule<ComponentActivity>()

    private val app = RuntimeEnvironment.getApplication()
    private val coffre = CoffreFort(app) { SecretKeySpec(ByteArray(32), "AES") }
    private var comptes = 0
    private var reponse: Lecture = Lecture.Reussie(
        List(20) { Mail(20L - it, "Client $it", "client$it@exemple.com", "Mail $it", System.currentTimeMillis(), "Bonjour $it") },
    )

    @Before
    fun ouvrir() {
        coffre.ecrire(CoffreFort.COMPTE, Compte("contact@exemple.fr", "contact", "imap.exemple.fr", 993, "x").versTexte())
        val modele = MailsViewModel(app, coffre, { reponse }, Dispatchers.Unconfined, System::currentTimeMillis)
        modele.ouverture()
        regle.setContent { KitTheme { EcranAccueil(modele, connecte = true, onReglages = {}, onCompte = { comptes++ }) } }
    }

    @Test
    fun `une panne se voit, meme liste defilee, et la liste gardee reste la`() {
        regle.onNodeWithText("Tes 20 derniers mails · lecture seule").assertIsDisplayed()
        regle.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        regle.onNodeWithText("Bonjour 19").assertIsDisplayed()

        reponse = Lecture.Ratee(ResultatConnexion.SERVEUR_INTROUVABLE)
        regle.onNodeWithContentDescription("Actualiser").performClick()
        regle.onNodeWithText("Serveur introuvable").assertIsDisplayed()
        regle.onNodeWithText("Dernière lecture", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Client 0").assertIsDisplayed()

        regle.onNodeWithText("Voir le compte").performClick()
        assertEquals(1, comptes)
        reponse = Lecture.Reussie(emptyList())
        regle.onNodeWithText("Réessayer").performClick()
        regle.onNodeWithText("Aucun mail").assertIsDisplayed()
        regle.onNodeWithText("Serveur introuvable").assertDoesNotExist()
    }
}
