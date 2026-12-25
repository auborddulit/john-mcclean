package io.github.auborddulit.johnmcclean

import android.app.Application
import io.github.auborddulit.johnmcclean.passage.Frequence
import io.github.auborddulit.johnmcclean.passage.ReglagesPassages
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PassagesViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var relances = 0
    private var programmations = 0

    private fun modele() = PassagesViewModel(app, ReglagesPassages(app), { relances++ }, { programmations++ }, Dispatchers.Unconfined)

    @Test
    fun `au depart, tous les quarts d'heure, et la notification attend une reponse`() {
        val m = modele()
        assertEquals(Frequence.QUART_D_HEURE, m.frequence)
        assertNull(m.prevenir)
        assertEquals(LocalTime.of(18, 0), m.heure)
        assertEquals(DayOfWeek.entries.take(5).toSet(), m.jours)
    }

    @Test
    fun `chaque choix est garde, et previent Android`() {
        modele().run {
            choisirFrequence(Frequence.HEURE)
            choisirPrevenir(true)
            choisirHeure(LocalTime.of(7, 45))
            choisirJour(DayOfWeek.SATURDAY, true)
            choisirJour(DayOfWeek.MONDAY, false)
        }
        assertEquals(1, relances)
        assertEquals(4, programmations)
        val m = modele()
        assertEquals(Frequence.HEURE, m.frequence)
        assertEquals(true, m.prevenir)
        assertEquals(LocalTime.of(7, 45), m.heure)
        assertEquals(DayOfWeek.entries.toSet() - DayOfWeek.MONDAY - DayOfWeek.SUNDAY, m.jours)
    }

    @Test
    fun `une fois par jour, changer l'heure deplace aussi le passage`() {
        val m = modele()
        m.choisirFrequence(Frequence.JOUR)
        m.choisirHeure(LocalTime.of(9, 0))
        assertEquals(2, relances)
    }
}
