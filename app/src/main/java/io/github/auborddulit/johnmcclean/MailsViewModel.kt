package io.github.auborddulit.johnmcclean

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Domaines
import io.github.auborddulit.johnmcclean.mail.Dossier
import io.github.auborddulit.johnmcclean.mail.Dossiers
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Base
import io.github.auborddulit.johnmcclean.tri.Bilan
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Deplacement
import io.github.auborddulit.johnmcclean.tri.Etape
import io.github.auborddulit.johnmcclean.tri.Expediteur
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.Listes
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.Retour
import io.github.auborddulit.johnmcclean.tri.Stock
import io.github.auborddulit.johnmcclean.tri.Trieur
import kotlin.math.abs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce que le bandeau du bas annonce, et son bouton : « Annuler », un autre, ou aucun. */
class Annulation(val message: Int, val nom: String = "", val bouton: Int? = R.string.bandeau_annuler, val defaire: () -> Unit = {})

/** Où vont les démarchages, et à quelles conditions. */
data class EtatRangement(val modeTest: Boolean, val dossier: Dossier?, val seuil: Int)

enum class ErreurAjout { ILLISIBLE, DOMAINE_PARTAGE }

/** Les mails triés, l'historique et les listes d'expéditeurs. En mode test, rien n'est modifié dans la boîte. */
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

    var rangement by mutableStateOf(lireRangement())
        private set
    /** Ce que l'app a déplacé, du plus récent au plus ancien. */
    var deplacements: List<Deplacement> by mutableStateOf(emptyList())
        private set
    /** Les déplacements en train d'être annulés. */
    var retours: Set<Long> by mutableStateOf(emptySet())
        private set
    /** Les dossiers proposés, ou null pendant la lecture. */
    var dossiers: Dossiers? by mutableStateOf(null)
        private set

    /** Les démarchages repérés en mode test, que l'utilisateur peut faire ranger en le coupant. */
    val dejaReperes: List<MailTrie>
        get() = mails.orEmpty().filter {
            it.groupe == Groupe.ECARTE || (it.groupe == Groupe.A_TRIER && it.affichee(rangement.seuil) == Categorie.DEMARCHAGE)
        }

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
        dossiers = null
        deplacements = emptyList()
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

    /** Hors mode test, « Écarter » range aussi le mail. */
    fun donnerAvis(mail: MailTrie, avis: Avis) {
        val ranger = avis == Avis.ECARTER && !rangement.modeTest
        changer(if (ranger) R.string.bandeau_range else R.string.bandeau_avis, setOf(mail.uid)) {
            stock.modifier(mail.uid) { it.copy(avis = avis, aRanger = ranger) }
        }
    }

    /** Remet dans la boîte de réception un mail déplacé, et propose de toujours garder son expéditeur. */
    fun annulerDeplacement(d: Deplacement) {
        if (d.id in retours) return
        retours = retours + d.id
        viewModelScope.launch {
            val retour = withContext(fond) { trieur.remettre(d.id).also { recharger() } }
            retours = retours - d.id
            annulation = if (retour == Retour.REMIS) garderAussi(R.string.bandeau_remis, d.mail) else echec(retour, d.dossier)
        }
    }

    /** Le mail attendait d'être déplacé : il restera dans la boîte de réception. */
    fun laisser(mail: MailTrie) {
        viewModelScope.launch {
            val retour = withContext(fond) { trieur.defaire(listOf(mail.copy(avis = Avis.GARDER, aRanger = false))).also { recharger() } }
            annulation = if (retour == Retour.REMIS) garderAussi(R.string.bandeau_laisse, mail) else echec(retour)
        }
    }

    private fun garderAussi(message: Int, mail: MailTrie): Annulation {
        val adresse = Domaines.normaliser(mail.adresse)?.takeIf { '@' in it && listes.garder(it) != true }
        return Annulation(message, bouton = if (adresse == null) null else R.string.toujours_garder) { adresse?.let { lister(it, garder = true) } }
    }

    private fun echec(retour: Retour, dossier: String? = rangement.dossier?.chemin): Annulation {
        val nom = rangement.dossier?.takeIf { it.chemin == dossier }?.nom ?: dossier.orEmpty()
        val message = when (retour) {
            Retour.SANS_CONNEXION -> R.string.bandeau_retour_connexion
            Retour.INTROUVABLE -> R.string.bandeau_retour_introuvable
            else -> R.string.bandeau_retour_refuse
        }
        return Annulation(message, nom, bouton = null)
    }

    fun chargerDossiers() {
        dossiers = null
        viewModelScope.launch { dossiers = withContext(fond) { trieur.dossiers() } }
    }

    /** Les mails qui attendaient un dossier partent aussitôt. */
    fun choisirDossier(dossier: Dossier) = regler { reglages.choisirDossier(dossier) }

    fun couperModeTest(rangerDeja: Boolean) {
        val deja = if (rangerDeja) dejaReperes else emptyList()
        regler { trieur.couperModeTest(deja) }
    }

    fun remettreModeTest() = regler(trieur::remettreModeTest)

    fun choisirSeuil(seuil: Int) = regler { reglages.seuil = seuil }

    private fun regler(changement: () -> Unit) {
        viewModelScope.launch(fond) {
            changement()
            recharger()
            if (etape == null) bilan = reglages.bilan
            ranger()
        }
    }

    /** Déplace ce qui attend. Un échec reste en attente pour le prochain passage. */
    private suspend fun ranger() {
        if (stock.mails().none { it.groupe == Groupe.EN_ATTENTE }) return
        trieur.rangerEnAttente()
        recharger()
        if (etape == null) bilan = reglages.bilan
    }

    /** Ajoute une adresse ou un domaine à une liste, et l'applique aux mails déjà là. [depuis] : le mail touché. */
    fun lister(valeur: String, garder: Boolean, depuis: MailTrie? = null) {
        val ranger = !garder && !rangement.modeTest
        val touches = mails.orEmpty().filter { it.adresse.lowercase().let { a -> a == valeur || a.endsWith("@$valeur") } }
            // Pour de vrai, un mail déjà gardé ne part pas dans le dossier : c'est peut-être une facture.
            .filter { !ranger || it.uid == depuis?.uid || it.groupe != Groupe.GARDE }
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
                            it.copy(avis = if (garder) Avis.GARDER else Avis.ECARTER, aRanger = ranger)
                        it.categorie == null -> Trieur.sansIa(it, nouvelles)?.invoke(it)?.let(trieur::aDeplacer) ?: it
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
                // Pendant un passage, il faudrait l'attendre : le bandeau le dit, et le rangement suivra.
                if (etape == null) ranger() else viewModelScope.launch(fond) { ranger() }
                val attend = message == R.string.bandeau_range && uids.any { stock.mail(it) != null }
                Annulation(if (attend) R.string.bandeau_sera_range else message, rangement.dossier?.nom.orEmpty()) {
                    viewModelScope.launch(fond) {
                        (stock.listes().expediteurs - listesAvant.toSet()).forEach { stock.retirer(it.valeur) }
                        listesAvant.forEach(stock::ajouter)
                        val retour = trieur.defaire(avant)
                        recharger()
                        if (retour != Retour.REMIS) annulation = echec(retour)
                    }
                }
            }
            annulation = annonce
        }
    }

    private fun recharger() = synchronized(verrou) {
        mails = stock.mails().filterNot { it.parti }.takeIf { reglages.uidValidite != null }
        listes = stock.listes()
        deplacements = stock.deplacements()
        rangement = lireRangement()
        dernierPassage = reglages.dernierPassage
    }

    private fun lireRangement() = EtatRangement(reglages.modeTest, reglages.dossier, reglages.seuil)

    private companion object {
        const val UNE_MINUTE = 60_000L
    }
}
