package io.github.auborddulit.johnmcclean

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Les gestes à faire sur le téléphone à l'étape 1, rejoués à chaque fabrication. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
class PremierLancementTest {
    @get:Rule
    val regle = createAndroidComposeRule<MainActivity>()

    @Test
    fun `l'accueil vide s'affiche en francais`() {
        regle.onNodeWithContentDescription("John McClean").assertIsDisplayed()
        regle.onNodeWithText("Rien à trier pour l'instant").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-w412dp-h915dp-xxhdpi")
    fun `l'accueil vide s'affiche en anglais`() {
        regle.onNodeWithText("Nothing to sort yet").assertIsDisplayed()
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
        regle.onNodeWithText("Rien à trier pour l'instant").assertIsDisplayed()

        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Apparence").assertIsDisplayed()
        regle.runOnUiThread { regle.activity.onBackPressedDispatcher.onBackPressed() }
        regle.onNodeWithText("Rien à trier pour l'instant").assertIsDisplayed()
    }

    @Test
    fun `l'app n'a pas acces a internet a cette etape`() {
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            regle.activity.checkSelfPermission(Manifest.permission.INTERNET),
        )
    }
}
