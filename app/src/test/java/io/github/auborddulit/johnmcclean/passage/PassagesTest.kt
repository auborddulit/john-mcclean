package io.github.auborddulit.johnmcclean.passage

import android.app.Application
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.tri.Bilan
import io.github.auborddulit.johnmcclean.tri.PanneIa
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PassagesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val reglages = ReglagesPassages(app)
    private val passages = Passages(app, reglages)

    @Before fun preparer() =
        WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())

    private fun prevus() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("passage").get().filter { !it.state.isFinished }

    @Test
    fun `un seul travail, tous les quarts d'heure, avec du reseau`() {
        passages.assurer(true)
        val premier = prevus().single()
        assertEquals(WorkInfo.State.ENQUEUED, premier.state)
        assertEquals(NetworkType.CONNECTED, premier.constraints.requiredNetworkType)
        assertEquals(15 * 60_000L, premier.periodicityInfo!!.repeatIntervalMillis)
        passages.assurer(true)
        assertEquals(premier.id, prevus().single().id)
        passages.assurer(false)
        assertTrue(prevus().isEmpty())
    }

    @Test
    fun `changer la frequence remplace le travail`() {
        passages.assurer(true)
        val ancien = prevus().single().id
        reglages.frequence = Frequence.HEURE
        passages.relancer()
        val nouveau = prevus().single()
        assertNotEquals(ancien, nouveau.id)
        assertEquals(3_600_000L, nouveau.periodicityInfo!!.repeatIntervalMillis)
    }

    @Test
    fun `une fois par jour, le passage precede la notification d'une demi-heure`() {
        reglages.frequence = Frequence.JOUR
        fun delai(heure: Int) = passages.demande(ZonedDateTime.of(2026, 12, 25, heure, 0, 0, 0, ZoneId.of("Europe/Paris"))).workSpec.initialDelay
        assertEquals(TimeUnit.MINUTES.toMillis(7 * 60 + 30), delai(10))
        assertEquals(TimeUnit.MINUTES.toMillis(23 * 60 + 30), delai(18))
    }

    @Test
    fun `apres un echec, attendre de plus en plus longtemps`() {
        val travail = passages.demande().workSpec
        assertEquals(BackoffPolicy.EXPONENTIAL, travail.backoffPolicy)
        assertEquals(15 * 60_000L, travail.backoffDelayDuration)
        assertEquals(Result.retry(), Passage.suite(Bilan(connexion = ResultatConnexion.SERVEUR_MUET)))
        assertEquals(Result.retry(), Passage.suite(Bilan(ia = PanneIa.CREDIT_EPUISE)))
        assertEquals(Result.success(), Passage.suite(Bilan(ia = PanneIa.LIMITE_DU_JOUR)))
        assertEquals(Result.success(), Passage.suite(Bilan()))
    }
}
