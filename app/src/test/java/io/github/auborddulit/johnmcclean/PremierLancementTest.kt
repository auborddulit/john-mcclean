package io.github.auborddulit.johnmcclean

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Les gestes de base sur le téléphone, rejoués à chaque fabrication. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
class PremierLancementTest {
    /** Robolectric ne démarre pas tout seul le planificateur d'Android. */
    @get:Rule(order = 0)
    val planificateur = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(RuntimeEnvironment.getApplication())
    }

    @get:Rule(order = 1)
    val regle = createAndroidComposeRule<MainActivity>()

    @Test
    fun `l'accueil vide s'affiche en francais`() {
        regle.onNodeWithContentDescription("John McClean").assertIsDisplayed()
        regle.onNodeWithText("Aucune boîte mail").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w412dp-h915dp-xxhdpi")
    fun `l'accueil vide s'affiche en anglais`() {
        regle.onNodeWithText("No mailbox yet").assertIsDisplayed()
    }

    @Test
    fun `le theme et la couleur choisis restent apres une fermeture`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Sombre").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Grenat").performScrollTo().performClick()

        val preferences = Preferences(regle.activity)
        assertEquals(ModeTheme.SOMBRE, preferences.theme)
        assertEquals(Accent.GRENAT, preferences.accent)

        regle.activityRule.scenario.recreate()
        regle.onNodeWithText("Sombre").assertIsSelected()
        regle.onNodeWithContentDescription("Grenat").assertIsSelected()
    }

    @Test
    fun `la fleche et le retour du telephone ramenent a l'accueil`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucune boîte mail").assertIsDisplayed()

        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Apparence").assertIsDisplayed()
        regle.runOnUiThread { regle.activity.onBackPressedDispatcher.onBackPressed() }
        regle.onNodeWithText("Aucune boîte mail").assertIsDisplayed()
    }

    @Test
    fun `ajouter une boite ouvre l'ecran Compte, et le retour ramene a l'accueil`() {
        regle.onNodeWithText("Ajouter ma boîte mail").performClick()
        regle.onNodeWithContentDescription("Adresse mail").performTextInput("contact@exemple.fr")
        regle.onNodeWithText("imap.exemple.fr").assertIsDisplayed()
        regle.onNodeWithText("Enregistrer et tester").performClick()
        regle.onNodeWithText("Écris le mot de passe de ta boîte mail.").assertExists()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucune boîte mail").assertIsDisplayed()
    }

    @Test
    fun `A propos dit ce qui sort du telephone`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("À propos").performScrollTo().performClick()
        regle.onNodeWithText("Elle se connecte à ta boîte mail", substring = true).assertExists()
        regle.onNodeWithText("elle envoie aussi à Claude (société Anthropic)", substring = true).assertExists()
    }

    @Test
    fun `la cle demande l'accord avant de s'enregistrer`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Clé API Claude").performClick()
        regle.onNodeWithText("Pour chaque mail d'un inconnu", substring = true).assertIsDisplayed()
        regle.onNodeWithContentDescription("Clé API").performTextInput("cle-inventee")
        regle.onNodeWithText("Enregistrer et tester").assertIsNotEnabled()
        regle.onNodeWithText("J'accepte cet envoi").performClick()
        regle.onNodeWithText("Enregistrer et tester").assertIsEnabled()
    }

    @Test
    fun `le modele se choisit dans le panneau du bas`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Haiku 5.5").performClick()
        regle.onNodeWithText("Sonnet 5.6").performClick()
        regle.onNodeWithText("Haiku 5.5").assertDoesNotExist()
        regle.onNodeWithText("Sonnet 5.6").assertIsDisplayed()
    }

    @Test
    fun `la frequence et la notification du jour se reglent`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("15 min").performScrollTo().assertIsSelected()
        regle.onNodeWithText("1 h").performClick().assertIsSelected()
        regle.onNodeWithText("Notification du jour").performScrollTo().performClick()
        regle.onNodeWithText("Heure").assertDoesNotExist()
        regle.onNodeWithText("Me prévenir").performClick()
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), shadowOf(regle.activity).lastRequestedPermission?.requestedPermissions?.toList())
        assertEquals(2, regle.onAllNodesWithText("18:00").fetchSemanticsNodes().size) // la ligne et le panneau
        regle.onNodeWithContentDescription("samedi").assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun `l'app ne demande que le strict necessaire`() {
        val paquet = regle.activity.packageName
        val permissions = regle.activity.packageManager
            .getPackageInfo(paquet, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .filterNot { it.startsWith(paquet) }
        // Les deux dernières viennent de WorkManager : savoir s'il y a du réseau, et finir un passage téléphone en veille.
        assertEquals(
            setOf(
                Manifest.permission.INTERNET, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.RECEIVE_BOOT_COMPLETED,
                Manifest.permission.ACCESS_NETWORK_STATE, Manifest.permission.WAKE_LOCK,
            ),
            permissions.toSet(),
        )
    }
}
