package io.github.auborddulit.johnmcclean

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.passage.Passage
import io.github.auborddulit.johnmcclean.passage.Passages
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Les passages automatiques avec le vrai planificateur d'Android. Lancement à la main, comme SurTelephoneTest. */
@RunWith(AndroidJUnit4::class)
class PassagesSurTelephoneTest {
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val travaux = WorkManager.getInstance(contexte)
    private val coffre = CoffreFort(contexte)

    @After
    fun effacer() { travaux.cancelAllWork().result.get(); coffre.effacer(CoffreFort.COMPTE); ReglagesTri(contexte).changerDeBoite(0) }

    private fun attendre(message: String, condition: () -> Boolean) {
        val fin = System.currentTimeMillis() + 60_000
        while (!condition()) { assertTrue(message, System.currentTimeMillis() < fin); Thread.sleep(200) }
    }

    @Test
    fun le_passage_est_confie_a_android_puis_retire() {
        Passages(contexte).assurer(true)
        fun prevus() = travaux.getWorkInfosForUniqueWork("passage").get().count { it.state == WorkInfo.State.ENQUEUED }
        attendre("jamais prévu") { prevus() == 1 }
        Passages(contexte).assurer(false)
        attendre("jamais retiré") { prevus() == 0 }
    }

    @Test
    fun un_passage_sans_serveur_note_la_panne_et_sera_retente() {
        // Aucun serveur n'écoute sur ce port du téléphone.
        coffre.ecrire(CoffreFort.COMPTE, Compte("contact@exemple.fr", "contact", "127.0.0.1", 9, "x").versTexte())
        val travail = OneTimeWorkRequestBuilder<Passage>().build()
        travaux.enqueue(travail)
        attendre("jamais retenté") { travaux.getWorkInfoById(travail.id).get()!!.runAttemptCount == 1 && ReglagesTri(contexte).enPanneDepuis != 0L }
        assertEquals(ResultatConnexion.SERVEUR_MUET, ReglagesTri(contexte).bilan.connexion)
    }
}
