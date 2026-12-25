package io.github.auborddulit.johnmcclean

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Domaines
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Base
import io.github.auborddulit.johnmcclean.tri.Bilan
import io.github.auborddulit.johnmcclean.tri.Etape
import io.github.auborddulit.johnmcclean.tri.Expediteur
import io.github.auborddulit.johnmcclean.tri.Listes
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.Stock
import io.github.auborddulit.johnmcclean.tri.Trieur
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce que le bandeau du bas annonce, et comment le défaire. */
class Annulation(val message: Int, val defaire: () -> Unit)

enum class ErreurAjout { ILLISIBLE, DOMAINE_PARTAGE }

/** Les mails triés et les listes d'expéditeurs. Mode test : rien n'est modifié dans la boîte. */
class MailsViewModel(
    application: Application,
    private val stock: Stock,
    private val reglages: ReglagesTri,
    private val trieur: Trieur,
    private val fond: CoroutineDispatcher,
    private val maintenant: () -> Long,
) : AndroidViewModel(application) {

    private constructor(application: Application, stock: Stock, coffre: CoffreFort, reglages: ReglagesTri) :
        this(application, stock, reglages, Trieur(application, stock, coffre, reglages), Dispatchers.IO, System::currentTimeMillis)

    private constructor(application: Application, coffre: CoffreFort) :
        this(application, Stock(Base.ouvrir(application).acces(), coffre), coffre, ReglagesTri(application))

    /** Celui qu'Android utilise ; les autres servent aux essais. */
    constructor(application: Application) : this(application, CoffreFort(application))

    /** Du plus récent au plus ancien, ou null tant que rien n'a été relevé. */
    var mails: List<MailTrie>? by mutableStateOf(null)
        private set
    var listes by mutableStateOf(Listes(emptyList()))
        private set
    var dernierPassage by mutableStateOf(reglages.dernierPassage)
        private set
    /** Rempli pendant un passage. */
    var etape: Etape? by mutableStateOf(null)
        private set
    var bilan by mutableStateOf(reglages.bilan)
        private set
    var annulation: Annulation? by mutableStateOf(null)
        private set

    private var passage: Job? = null
    private val verrou = Any()

    /** Prévient qu'un passage a réussi après une panne : les passages automatiques peuvent reprendre leur rythme. */
    var surReprise: () -> Unit = {}

    init {
        viewModelScope.launch(fond) { recharger() }
        // Un passage automatique a pu finir pendant que l'écran est ouvert.
        viewModelScope.launch(fond) {
            Trieur.termines.collect { if (etape == null) { recharger(); bilan = reglages.bilan } }
        }
    }

    /** L'app passe au premier plan. Tourner le téléphone ne relance pas un passage tout récent. */
    fun ouverture() {
        if (abs(maintenant() - reglages.dernierPassage) >= UNE_MINUTE) analyser()
    }

    fun analyser() {
        if (etape != null) return
        etape = Etape.Lecture
        passage = viewModelScope.launch { passer() }
    }

    /** La boîte a changé ou a été oubliée : on efface d'abord ses mails, à l'écran et sur le téléphone. */
    fun boiteChangee() {
        val ancien = passage
        mails = null
        bilan = Bilan()
        annulation = null
        etape = Etape.Lecture
        passage = viewModelScope.launch {
            // Un passage dans l'ancienne boîte ne doit rien réécrire après l'effacement.
            ancien?.cancelAndJoin()
            withContext(fond) { trieur.verifierBoite(); recharger() }
            passer()
        }
    }

    private suspend fun passer() {
        val enPanne = reglages.enPanneDepuis != 0L
        val nouveau = withContext(fond) {
            trieur.passer { etape = it; recharger() }.also { recharger() }
        }
        bilan = nouveau
        etape = null
        if (enPanne && !nouveau.enPanne) surReprise()
    }

    fun donnerAvis(mail: MailTrie, avis: Avis) = changer(R.string.bandeau_avis, setOf(mail.uid)) {
        stock.modifier(mail.uid) { it.copy(avis = avis) }
    }

    /** Ajoute une adresse ou un domaine à une liste, et l'applique aux mails déjà là. [depuis] : le mail touché. */
    fun lister(valeur: String, garder: Boolean, depuis: MailTrie? = null) {
        val touches = mails.orEmpty().filter { it.adresse.lowercase().let { a -> a == valeur || a.endsWith("@$valeur") } }
        // Écarter toute l'entreprise depuis un mail l'emporte sur l'ancien choix pour cette seule adresse.
        val contraire = depuis?.adresse?.lowercase()?.takeIf { it != valeur && listes.garder(it) == !garder }
        val message = if (garder) R.string.bandeau_toujours_garder else R.string.bandeau_toujours_ecarter
        changer(message, touches.map { it.uid }.toSet()) {
            contraire?.let(stock::retirer)
            stock.ajouter(Expediteur(valeur, garder))
            val nouvelles = stock.listes()
            touches.filter { nouvelles.garder(it.adresse) == garder }.forEach { mail ->
                stock.modifier(mail.uid) {
                    when {
                        // Un mail déjà trié garde la réponse de l'IA : l'avis suffit à le ranger.
                        it.categorie != null && (it.avis == null || it.uid == depuis?.uid) ->
                            it.copy(avis = if (garder) Avis.GARDER else Avis.ECARTER)
                        it.categorie == null -> Trieur.sansIa(it, nouvelles)?.invoke(it) ?: it
                        else -> it
                    }
                }
            }
        }
    }

    /** Ajoute ce que l'utilisateur a tapé, ou dit pourquoi c'est impossible. */
    fun ajouter(saisie: String, garder: Boolean): ErreurAjout? {
        val valeur = Domaines.normaliser(saisie) ?: return ErreurAjout.ILLISIBLE
        if ('@' !in valeur && Domaines.partage(valeur)) return ErreurAjout.DOMAINE_PARTAGE
        lister(valeur, garder)
        return null
    }

    fun retirer(expediteur: Expediteur) = changer(
        if ('@' in expediteur.valeur) R.string.bandeau_adresse_retiree else R.string.bandeau_domaine_retire, emptySet(),
    ) { stock.retirer(expediteur.valeur) }

    fun choisirEnvoyes(dossier: String) {
        reglages.dossierEnvoyes = dossier
        bilan = bilan.copy(dossiersPossibles = emptyList())
        analyser()
    }

    fun bandeauVu(annonce: Annulation) { if (annulation === annonce) annulation = null }

    /** Fait un changement, et retient l'état d'avant pour pouvoir le défaire. */
    private fun changer(message: Int, uids: Set<Long>, changement: () -> Unit) {
        viewModelScope.launch {
            val annonce = withContext(fond) {
                val avant = stock.mails().filter { it.uid in uids }
                val listesAvant = stock.listes().expediteurs
                changement()
                recharger()
                Annulation(message) {
                    viewModelScope.launch(fond) {
                        avant.forEach { m -> stock.modifier(m.uid) { m } }
                        (stock.listes().expediteurs - listesAvant.toSet()).forEach { stock.retirer(it.valeur) }
                        listesAvant.forEach(stock::ajouter)
                        recharger()
                    }
                }
            }
            annulation = annonce
        }
    }

    private fun recharger() = synchronized(verrou) {
        mails = stock.mails().filterNot { it.parti }.takeIf { reglages.uidValidite != null }
        listes = stock.listes()
        dernierPassage = reglages.dernierPassage
    }

    private companion object {
        const val UNE_MINUTE = 60_000L
    }
}
