package io.github.auborddulit.johnmcclean

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Un champ de texte dans une fenêtre bloque l'outil de test de l'ordinateur : ce geste s'essaie ici. */
@RunWith(AndroidJUnit4::class)
class AjoutSurTelephoneTest {
    @get:Rule val regle = createAndroidComposeRule<MainActivity>()

    private fun texte(id: Int, vararg valeurs: Any) = regle.activity.getString(id, *valeurs)

    @Test
    fun ajouter_puis_retirer_une_adresse_et_refuser_un_domaine_partage() {
        regle.onNodeWithContentDescription(texte(io.github.auborddulit.kit.base.R.string.kit_reglages)).performClick()
        regle.onNodeWithText(texte(R.string.toujours_ecarter)).performScrollTo().performClick()
        regle.onNodeWithContentDescription(texte(R.string.liste_ajouter)).performClick()
        val champ = regle.onNodeWithContentDescription(texte(R.string.ajout_champ))
        champ.performTextInput("gmail.com")
        regle.onAllNodesWithText(texte(R.string.liste_ajouter)).onLast().performClick()
        regle.onNodeWithText(texte(R.string.ajout_partage)).assertIsDisplayed()

        champ.performTextReplacement("essai@gmail.com")
        regle.onAllNodesWithText(texte(R.string.liste_ajouter)).onLast().performClick()
        regle.waitUntil(10_000) { regle.onAllNodesWithText("essai", substring = true).fetchSemanticsNodes().isNotEmpty() }
        regle.onNodeWithText(texte(R.string.bandeau_toujours_ecarter)).assertIsDisplayed()
        regle.onNodeWithText(texte(R.string.bandeau_annuler)).performClick()
        regle.waitUntil(10_000) { regle.onAllNodesWithText(texte(R.string.liste_personne)).fetchSemanticsNodes().isNotEmpty() }
    }
}
