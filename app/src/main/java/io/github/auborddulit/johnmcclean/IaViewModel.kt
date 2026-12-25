package io.github.auborddulit.johnmcclean

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.tri.ClientClaude
import io.github.auborddulit.johnmcclean.tri.Consignes
import io.github.auborddulit.johnmcclean.tri.MailPourIa
import io.github.auborddulit.johnmcclean.tri.Modele
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.ReponseIa
import io.github.auborddulit.johnmcclean.tri.Trieur
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Les réglages de l'IA : la clé, l'accord, le modèle, la limite et les consignes. */
class IaViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val reglages: ReglagesTri,
    private val classer: (String, Modele, String, MailPourIa) -> ReponseIa,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) :
        this(application, CoffreFort(application), ReglagesTri(application), ClientClaude()::classer, Dispatchers.IO)

    /** Prévient que l'IA peut maintenant trier. */
    var surActivation: () -> Unit = {}

    var clePresente by mutableStateOf(coffre.lire(CoffreFort.CLE_API) != null)
        private set
    var accord by mutableStateOf(reglages.accord)
        private set
    var modele by mutableStateOf(reglages.modele)
        private set
    var limite by mutableStateOf(reglages.limiteParJour)
        private set
    var version by mutableStateOf(reglages.versionConsignes)
        private set

    /** La clé en train d'être tapée. Jamais celle qui est enregistrée. */
    var saisie by mutableStateOf("")
        private set
    var enCours by mutableStateOf(false)
        private set
    var panne: PanneIa? by mutableStateOf(null)
        private set
    var enregistrementRate by mutableStateOf(false)
        private set
    /** Vrai juste après un succès, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
        private set

    val active get() = clePresente && accord
    val pretAEnregistrer get() = accord && !enCours && (saisie.isNotBlank() || clePresente)

    fun ouvrirCle() {
        if (enCours) return
        saisie = ""
        panne = null
        enregistrementRate = false
        reussite = false
    }

    fun saisir(cle: String) {
        saisie = cle
        panne = null
        enregistrementRate = false
    }

    /** Retirer l'accord arrête tout de suite les envois, même pendant un tri. */
    fun choisirAccord(oui: Boolean) {
        accord = oui
        reglages.accord = oui
        if (active) surActivation()
    }

    /** Essaie la clé avec un mail inventé, et ne la garde que si Claude répond. */
    fun enregistrerEtTester() {
        if (!pretAEnregistrer) return
        enCours = true
        panne = null
        enregistrementRate = false
        val tapee = saisie.trim()
        viewModelScope.launch {
            val app = getApplication<Application>()
            val garde = withContext(fond) {
                val cle = tapee.ifEmpty { coffre.lire(CoffreFort.CLE_API).orEmpty() }
                val systeme = Consignes.assembler(app.getString(R.string.consignes_depart), app.getString(R.string.langue_de_la_raison))
                val reponse = classer(cle, reglages.modele, systeme, MAIL_INVENTE)
                if (reponse is ReponseIa.Echec) { panne = reponse.panne; false } else coffre.ecrire(CoffreFort.CLE_API, cle)
            }
            enregistrementRate = !garde && panne == null
            enCours = false
            if (garde) {
                saisie = ""
                clePresente = true
                reussite = true
                if (active) surActivation()
            }
        }
    }

    fun reussiteDite() { reussite = false }

    fun effacerCle() {
        if (enCours) return
        coffre.effacer(CoffreFort.CLE_API)
        clePresente = false
        ouvrirCle()
    }

    fun choisirModele(nouveau: Modele) { modele = nouveau; reglages.modele = nouveau }

    fun choisirLimite(nouvelle: Int) { limite = nouvelle; reglages.limiteParJour = nouvelle }

    fun consignes(): String = Trieur.consignes(getApplication(), coffre)

    /** Vrai si les consignes sont bien gardées. Un vrai changement donne une nouvelle version. */
    fun enregistrerConsignes(texte: String): Boolean {
        val propre = texte.trim().take(Consignes.LONGUEUR_MAX)
        if (propre == consignes()) return true
        if (!coffre.ecrire(CoffreFort.CONSIGNES, propre)) return false
        version += 1
        reglages.versionConsignes = version
        return true
    }

    private companion object {
        val MAIL_INVENTE = MailPourIa("Agence (contact@agence.example)", "Votre site", "Bonjour, je vous propose un nouveau site.", Lien.AUCUN)
    }
}
