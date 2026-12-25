package io.github.auborddulit.johnmcclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.kit.KitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        setContent { AppJohnMcClean(preferences) }
    }
}

private enum class Ecran { ACCUEIL, REGLAGES, COMPTE, A_PROPOS }

@Composable
private fun AppJohnMcClean(preferences: Preferences, modele: CompteViewModel = viewModel(), mails: MailsViewModel = viewModel()) {
    SideEffect { modele.surChangement = mails::boiteChangee }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { mails.ouverture() }

    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    // Les écrans ouverts, du premier au dernier : le retour enlève le dernier.
    var pile by rememberSaveable { mutableStateOf(listOf(Ecran.ACCUEIL)) }
    fun aller(ecran: Ecran) { pile = pile + ecran }
    fun retour() { if (pile.size > 1) pile = pile.dropLast(1) }
    fun compte() { modele.ouvrir(); aller(Ecran.COMPTE) }

    KitTheme(mode = theme, accent = accent) {
        // Le retour du téléphone fait la même chose que la flèche.
        BackHandler(enabled = pile.size > 1) { retour() }
        when (pile.last()) {
            Ecran.ACCUEIL -> EcranAccueil(
                modele = mails, connecte = modele.adresse != null, onReglages = { aller(Ecran.REGLAGES) }, onCompte = ::compte,
            )
            Ecran.REGLAGES -> EcranReglages(
                adresse = modele.adresse,
                onCompte = ::compte,
                onAPropos = { aller(Ecran.A_PROPOS) },
                theme = theme,
                onTheme = { theme = it; preferences.theme = it },
                accent = accent,
                onAccent = { accent = it; preferences.accent = it },
                onRetour = ::retour,
            )
            Ecran.COMPTE -> EcranCompte(modele, onRetour = ::retour)
            Ecran.A_PROPOS -> EcranAPropos(onRetour = ::retour)
        }
    }
}
