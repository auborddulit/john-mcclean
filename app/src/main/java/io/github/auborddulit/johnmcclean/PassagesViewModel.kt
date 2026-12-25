package io.github.auborddulit.johnmcclean

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.johnmcclean.passage.Frequence
import io.github.auborddulit.johnmcclean.passage.Passages
import io.github.auborddulit.johnmcclean.passage.Rappel
import io.github.auborddulit.johnmcclean.passage.ReglagesPassages
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Les réglages des passages automatiques et de la notification du jour. */
class PassagesViewModel(
    application: Application,
    private val reglages: ReglagesPassages,
    private val relancer: () -> Unit,
    private val programmer: () -> Unit,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(
        application, ReglagesPassages(application), Passages(application)::relancer, { Rappel(application).programmer() }, Dispatchers.IO,
    )

    var frequence by mutableStateOf(reglages.frequence)
        private set
    /** Null tant que l'utilisateur n'a pas répondu à la question de l'accueil. */
    var prevenir by mutableStateOf(reglages.prevenir)
        private set
    var heure by mutableStateOf(reglages.heure)
        private set
    var jours by mutableStateOf(reglages.jours)
        private set
    /** Vrai si Android empêche la notification de s'afficher. */
    var bloquee by mutableStateOf(Rappel.bloquee(application))
        private set

    /** L'app revient au premier plan : l'autorisation a pu changer dans les réglages d'Android. */
    fun actualiser() { bloquee = Rappel.bloquee(getApplication()) }

    /** Android va poser la question : ne pas crier « bloquée » derrière sa fenêtre. Faux si c'est inutile. */
    fun demanderAutorisation(): Boolean = bloquee.also { bloquee = false }

    fun choisirFrequence(nouvelle: Frequence) {
        if (nouvelle == frequence) return
        frequence = nouvelle
        reglages.frequence = nouvelle
        relancer()
    }

    fun choisirPrevenir(oui: Boolean) { prevenir = oui; reglages.prevenir = oui; reprogrammer() }

    fun choisirHeure(nouvelle: LocalTime) { heure = nouvelle; reglages.heure = nouvelle; reprogrammer() }

    fun choisirJour(jour: DayOfWeek, oui: Boolean) {
        jours = if (oui) jours + jour else jours - jour
        reglages.jours = jours
        reprogrammer()
    }

    private fun reprogrammer() {
        viewModelScope.launch(fond) { programmer() }
        // Une fois par jour, le passage se cale un peu avant la notification.
        if (frequence == Frequence.JOUR) relancer()
    }
}
