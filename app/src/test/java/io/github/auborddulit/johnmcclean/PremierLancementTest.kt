package io.github.auborddulit.johnmcclean

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Les gestes de base sur le téléphone, rejoués à chaque fabrication. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
class PremierLancementTest {
    @get:Rule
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
        regle.onNodeWithText("Sombre").performClick()
        regle.onNodeWithContentDescription("Prune").performClick()

        val preferences = Preferences(regle.activity)
        assertEquals(ModeTheme.SOMBRE, preferences.theme)
        assertEquals(Accent.PRUNE, preferences.accent)

        regle.activityRule.scenario.recreate()
        regle.onNodeWithText("Sombre").assertIsSelected()
        regle.onNodeWithContentDescription("Prune").assertIsSelected()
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
        regle.onNodeWithText("Elle se connecte seulement à ta boîte mail", substring = true).assertExists()
    }

    @Test
    fun `l'app ne demande que l'acces a internet`() {
        val paquet = regle.activity.packageName
        val permissions = regle.activity.packageManager
            .getPackageInfo(paquet, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .filterNot { it.startsWith(paquet) }
        assertEquals(listOf(Manifest.permission.INTERNET), permissions)
    }
}
