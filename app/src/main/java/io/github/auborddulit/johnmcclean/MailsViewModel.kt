package io.github.auborddulit.johnmcclean

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.ConnexionImap
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.ListeMails
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Les derniers mails de la boîte : la liste gardée s'affiche aussitôt, puis l'app la relit. */
class MailsViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val lire: (Compte) -> Lecture,
    private val fond: CoroutineDispatcher,
    private val maintenant: () -> Long,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) :
        this(application, CoffreFort(application), { ConnexionImap().lireDerniers(it) }, Dispatchers.IO, System::currentTimeMillis)

    /** La dernière liste lue, ou null si rien n'a encore été lu. */
    var liste: ListeMails? by mutableStateOf(coffre.lire(CoffreFort.MAILS)?.let(ListeMails::depuisTexte))
        private set
    var enCours by mutableStateOf(false)
        private set
    var probleme: Probleme? by mutableStateOf(null)
        private set

    private var lecture: Job? = null

    /** L'app passe au premier plan. Tourner le téléphone ne relance pas une lecture toute récente. */
    fun ouverture() {
        val recente = liste?.let { abs(maintenant() - it.lue) < UNE_MINUTE } == true
        if (!recente) actualiser()
    }

    fun actualiser() {
        if (enCours) return
        enCours = true
        lecture = viewModelScope.launch { relire() }
    }

    /** La boîte a changé ou a été oubliée : on efface d'abord la liste, à l'écran et sur le téléphone. */
    fun boiteChangee() {
        val ancienne = lecture
        liste = null
        probleme = null
        enCours = true
        lecture = viewModelScope.launch {
            // Une lecture de l'ancienne boîte ne doit rien réécrire après l'effacement.
            ancienne?.cancelAndJoin()
            withContext(fond) { coffre.effacer(CoffreFort.MAILS) }
            relire()
        }
    }

    private suspend fun relire() {
        val compte = withContext(fond) { coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte) }
        when (val resultat = compte?.let { withContext(fond) { lire(it) } }) {
            null -> probleme = null
            is Lecture.Ratee -> probleme = resultat.raison.enProbleme()
            is Lecture.Reussie -> {
                val nouvelle = ListeMails(resultat.mails, maintenant())
                liste = nouvelle
                probleme = null
                withContext(fond) { coffre.ecrire(CoffreFort.MAILS, nouvelle.versTexte()) }
            }
        }
        enCours = false
    }

    private companion object {
        const val UNE_MINUTE = 60_000L
    }
}
