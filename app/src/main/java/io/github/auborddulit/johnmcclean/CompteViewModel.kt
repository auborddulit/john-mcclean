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
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.mail.Securite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce qui est écrit dans l'écran Compte. Le mot de passe enregistré n'y revient jamais. */
data class Formulaire(
    val adresse: String = "",
    val motDePasse: String = "",
    val serveur: String = "",
    val serveurChoisi: Boolean = false,
    val identifiant: String = "",
    val securite: Securite = Securite.TLS,
    val port: String = Securite.TLS.port.toString(),
)

/** Ce que l'écran Compte doit dire sous les champs. */
enum class Probleme {
    ADRESSE, MOT_DE_PASSE, MOT_DE_PASSE_A_RETAPER, SERVEUR, PORT,
    IDENTIFIANTS_REFUSES, SERVEUR_INTROUVABLE, SERVEUR_MUET, CERTIFICAT_REFUSE, CHIFFREMENT_IMPOSSIBLE,
    ENREGISTREMENT, AUTRE,
}

/** L'échec d'une connexion, tel que l'écran doit le dire. */
fun ResultatConnexion.enProbleme(): Probleme = when (this) {
    ResultatConnexion.IDENTIFIANTS_REFUSES -> Probleme.IDENTIFIANTS_REFUSES
    ResultatConnexion.SERVEUR_INTROUVABLE -> Probleme.SERVEUR_INTROUVABLE
    ResultatConnexion.SERVEUR_MUET -> Probleme.SERVEUR_MUET
    ResultatConnexion.CERTIFICAT_REFUSE -> Probleme.CERTIFICAT_REFUSE
    ResultatConnexion.CHIFFREMENT_IMPOSSIBLE -> Probleme.CHIFFREMENT_IMPOSSIBLE
    ResultatConnexion.REUSSIE, ResultatConnexion.AUTRE_ERREUR -> Probleme.AUTRE
}

class CompteViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val tester: (Compte) -> ResultatConnexion,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) :
        this(application, CoffreFort(application), ConnexionImap()::tester, Dispatchers.IO)

    private var enregistre: Compte? by mutableStateOf(coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte))

    /** Prévient que la boîte a été enregistrée ou oubliée : la liste des mails n'est plus la bonne. */
    var surChangement: () -> Unit = {}

    /** L'adresse de la boîte enregistrée, ou null s'il n'y en a pas. */
    val adresse: String? get() = enregistre?.adresse

    var formulaire by mutableStateOf(depuisEnregistre())
        private set
    var enCours by mutableStateOf(false)
        private set
    var probleme: Probleme? by mutableStateOf(null)
        private set
    /** Vrai juste après un essai réussi, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
        private set

    /** À l'ouverture de l'écran : on repart de ce qui est enregistré. */
    fun ouvrir() {
        if (enCours) return
        formulaire = depuisEnregistre()
        probleme = null
        reussite = false
    }

    fun modifier(nouveau: Formulaire) {
        if (enCours) return
        // Tant que le serveur n'est pas choisi à la main, il suit l'adresse.
        formulaire = when {
            nouveau.serveur != formulaire.serveur -> nouveau.copy(serveurChoisi = nouveau.serveur.isNotBlank())
            nouveau.serveurChoisi -> nouveau
            else -> nouveau.copy(serveur = Compte.serveurPropose(nouveau.adresse))
        }
        probleme = null
    }

    /** Le port suit la sécurité, sauf s'il a été choisi à la main. */
    fun choisirSecurite(securite: Securite) {
        val habituel = Securite.entries.any { it.port.toString() == formulaire.port.trim() }
        modifier(formulaire.copy(securite = securite, port = if (habituel) securite.port.toString() else formulaire.port))
    }

    fun reussiteDite() { reussite = false }

    fun enregistrerEtTester() {
        if (enCours) return
        val compte = verifier() ?: return
        enCours = true
        probleme = null
        viewModelScope.launch {
            val resultat = withContext(fond) { tester(compte) }
            if (resultat == ResultatConnexion.REUSSIE) {
                val garde = withContext(fond) {
                    coffre.effacer(CoffreFort.MAILS) // les mails de l'ancienne boîte
                    coffre.ecrire(CoffreFort.COMPTE, compte.versTexte())
                }
                if (garde) {
                    enregistre = compte
                    formulaire = depuisEnregistre()
                    reussite = true
                    surChangement()
                } else {
                    probleme = Probleme.ENREGISTREMENT
                }
            } else {
                probleme = resultat.enProbleme()
            }
            enCours = false
        }
    }

    fun oublier() {
        if (enCours) return
        coffre.effacer(CoffreFort.COMPTE)
        coffre.effacer(CoffreFort.MAILS)
        enregistre = null
        formulaire = Formulaire()
        probleme = null
        surChangement()
    }

    /** Le compte à essayer, ou null (et [probleme] rempli) si un champ ne va pas. */
    private fun verifier(): Compte? {
        val f = formulaire
        val adresse = f.adresse.trim()
        val serveur = f.serveur.trim()
        val identifiant = f.identifiant.trim().ifEmpty { adresse }
        val port = f.port.trim().toIntOrNull()?.takeIf { it in 1..65535 }
        val ancien = enregistre
        // L'ancien mot de passe ne part jamais vers un autre serveur ou pour un autre compte.
        val memeBoite = ancien != null && ancien.serveur == serveur && ancien.port == port &&
            ancien.identifiant == identifiant && ancien.securite == f.securite
        val motDePasse = f.motDePasse.ifEmpty { if (memeBoite) ancien.motDePasse else "" }
        probleme = when {
            !ADRESSE.matches(adresse) -> Probleme.ADRESSE
            motDePasse.isEmpty() -> if (ancien != null) Probleme.MOT_DE_PASSE_A_RETAPER else Probleme.MOT_DE_PASSE
            !SERVEUR.matches(serveur) -> Probleme.SERVEUR
            port == null -> Probleme.PORT
            else -> null
        }
        return if (probleme == null) Compte(adresse, identifiant, serveur, port!!, motDePasse, f.securite) else null
    }

    private fun depuisEnregistre(): Formulaire = enregistre?.let {
        Formulaire(
            adresse = it.adresse, serveur = it.serveur, serveurChoisi = true,
            identifiant = if (it.identifiant == it.adresse) "" else it.identifiant,
            securite = it.securite, port = it.port.toString(),
        )
    } ?: Formulaire()

    private companion object {
        val ADRESSE = Regex("""[^\s@]+@[^\s@]+\.[^\s@.]+""")
        val SERVEUR = Regex("""[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?""")
    }
}
