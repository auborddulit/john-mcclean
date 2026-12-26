package io.github.auborddulit.johnmcclean

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.johnmcclean.passage.Passages
import io.github.auborddulit.johnmcclean.passage.Rappel
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.kit.KitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        if (savedInstanceState == null) versHistorique = intent.getBooleanExtra(HISTORIQUE, false)
        setContent { AppJohnMcClean(preferences, versHistorique, { versHistorique = false }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        versHistorique = intent.getBooleanExtra(HISTORIQUE, false)
    }

    /** Vrai quand la notification du jour demande à voir l'historique. */
    private var versHistorique by mutableStateOf(false)

    companion object {
        const val HISTORIQUE = "historique"
    }
}

private enum class Ecran {
    ACCUEIL, GARDES, ECARTES, REGLAGES, COMPTE, CLE, CONSIGNES, TOUJOURS_GARDER, TOUJOURS_ECARTER, A_PROPOS,
}

@Composable
private fun AppJohnMcClean(
    preferences: Preferences, versHistorique: Boolean, onHistoriqueVu: () -> Unit,
    modele: CompteViewModel = viewModel(), mails: MailsViewModel = viewModel(), ia: IaViewModel = viewModel(),
    passages: PassagesViewModel = viewModel(),
) {
    val contexte = LocalContext.current
    val automatiques = remember { Passages(contexte.applicationContext) }
    SideEffect {
        mails.surReprise = automatiques::relancer
        modele.surChangement = {
            mails.boiteChangee()
            if (modele.adresse != null) automatiques.relancer()
        }
        ia.surActivation = mails::analyser
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        mails.ouverture()
        passages.actualiser()
        Rappel.retirer(contexte)
    }
    val connecte = modele.adresse != null
    LaunchedEffect(connecte) { automatiques.assurer(connecte) }
    val autorisation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { passages.actualiser() }
    fun prevenir(oui: Boolean) {
        passages.choisirPrevenir(oui)
        if (oui && Build.VERSION.SDK_INT >= 33 && passages.demanderAutorisation()) autorisation.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    // Les écrans ouverts, du premier au dernier : le retour enlève le dernier.
    var pile by rememberSaveable { mutableStateOf(listOf(Ecran.ACCUEIL)) }
    var historique by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(versHistorique) {
        if (versHistorique) { pile = listOf(Ecran.ACCUEIL); historique = true; onHistoriqueVu() }
    }
    fun aller(ecran: Ecran) { pile = pile + ecran }
    fun retour() { if (pile.size > 1) pile = pile.dropLast(1) }
    fun compte() { modele.ouvrir(); aller(Ecran.COMPTE) }

    KitTheme(mode = theme, accent = accent) {
        // Le retour du téléphone fait la même chose que la flèche.
        BackHandler(enabled = pile.size > 1) { retour() }
        when (pile.last()) {
            Ecran.ACCUEIL -> EcranAccueil(
                modele = mails, connecte = connecte, iaActive = ia.active,
                passages = passages, onPrevenir = ::prevenir,
                historique = historique, onHistorique = { historique = it },
                onReglages = { aller(Ecran.REGLAGES) }, onCompte = ::compte,
                onGroupe = { aller(if (it == Groupe.GARDE) Ecran.GARDES else Ecran.ECARTES) },
            )
            Ecran.GARDES -> EcranMails(mails, Groupe.GARDE, ::retour)
            Ecran.ECARTES -> EcranMails(mails, Groupe.ECARTE, ::retour)
            Ecran.REGLAGES -> EcranReglages(
                adresse = modele.adresse,
                onCompte = ::compte,
                ia = ia,
                mails = mails,
                passages = passages, onPrevenir = ::prevenir,
                onCle = { ia.ouvrirCle(); aller(Ecran.CLE) },
                onConsignes = { aller(Ecran.CONSIGNES) },
                onListe = { garder -> aller(if (garder) Ecran.TOUJOURS_GARDER else Ecran.TOUJOURS_ECARTER) },
                onAPropos = { aller(Ecran.A_PROPOS) },
                theme = theme,
                onTheme = { theme = it; preferences.theme = it },
                accent = accent,
                onAccent = { accent = it; preferences.accent = it },
                onRetour = ::retour,
            )
            Ecran.COMPTE -> EcranCompte(modele, onRetour = ::retour)
            Ecran.CLE -> EcranCle(ia, ::retour)
            Ecran.CONSIGNES -> EcranConsignes(ia, ::retour)
            Ecran.TOUJOURS_GARDER -> EcranListe(mails, garder = true, ::retour)
            Ecran.TOUJOURS_ECARTER -> EcranListe(mails, garder = false, ::retour)
            Ecran.A_PROPOS -> EcranAPropos(onRetour = ::retour)
        }
    }
}
