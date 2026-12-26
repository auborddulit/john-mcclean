package io.github.auborddulit.johnmcclean

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.Issue
import io.github.auborddulit.johnmcclean.tri.Base
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.Stock
import io.github.auborddulit.johnmcclean.tri.Trieur
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** L'historique et le mode test dans la vraie app, dont le coffre n'existe que sur un téléphone. Lancement à la main. */
@RunWith(AndroidJUnit4::class)
class RangementSurTelephoneTest {
    @get:Rule val regle = createEmptyComposeRule()

    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val coffre = CoffreFort(contexte)
    private val stock = Stock(Base.ouvrir(contexte).acces(), coffre)
    private fun texte(id: Int) = contexte.getString(id)

    @After
    fun effacer() { coffre.effacer(CoffreFort.COMPTE); stock.toutVider(); ReglagesTri(contexte).changerDeBoite(0) }

    @Test
    fun la_notification_ouvre_l_historique_et_le_mode_test_ne_se_coupe_pas_sans_dossier() {
        // Aucun serveur n'écoute sur ce port du téléphone.
        coffre.ecrire(CoffreFort.COMPTE, Compte("contact@exemple.fr", "contact", "127.0.0.1", 9, "x").versTexte())
        Trieur(contexte, stock, coffre, ReglagesTri(contexte)).verifierBoite()
        ReglagesTri(contexte).noterPassage(1, 1, System.currentTimeMillis()) // la boîte a déjà été lue
        stock.ecrire(listOf(MailTrie(1, "Agence", "pub@agence.example", "Offre", System.currentTimeMillis(), "")))
        stock.noterDeplacement(1, System.currentTimeMillis(), "Pub", Issue.Arrive(5, 1, "<1@agence.example>"))

        ActivityScenario.launch<MainActivity>(Intent(contexte, MainActivity::class.java).putExtra(MainActivity.HISTORIQUE, true)).use {
            regle.waitUntil(30_000) { regle.onAllNodesWithText("Agence").fetchSemanticsNodes().isNotEmpty() }
            regle.onNodeWithText(texte(R.string.date_aujourdhui)).assertIsDisplayed()

            regle.onNodeWithContentDescription(texte(io.github.auborddulit.kit.base.R.string.kit_reglages)).performClick()
            regle.onNodeWithText(texte(R.string.mode_test)).performScrollTo().performClick()
            regle.waitUntil(30_000) { regle.onAllNodesWithText(texte(R.string.liste_reessayer)).fetchSemanticsNodes().isNotEmpty() }
            regle.onNode(isToggleable()).assertIsOn()
            assertTrue(ReglagesTri(contexte).modeTest)
        }
    }
}
