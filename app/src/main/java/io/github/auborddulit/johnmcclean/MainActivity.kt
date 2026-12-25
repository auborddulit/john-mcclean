package io.github.auborddulit.johnmcclean

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.auborddulit.kit.KitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        setContent { AppJohnMcClean(preferences) }
    }
}

private enum class Ecran { ACCUEIL, REGLAGES }

@Composable
private fun AppJohnMcClean(preferences: Preferences) {
    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    var ecran by rememberSaveable { mutableStateOf(Ecran.ACCUEIL) }

    KitTheme(mode = theme, accent = accent) {
        when (ecran) {
            Ecran.ACCUEIL -> EcranAccueil(onReglages = { ecran = Ecran.REGLAGES })
            Ecran.REGLAGES -> {
                // Le retour du téléphone fait la même chose que la flèche.
                BackHandler { ecran = Ecran.ACCUEIL }
                EcranReglages(
                    theme = theme,
                    onTheme = { theme = it; preferences.theme = it },
                    accent = accent,
                    onAccent = { accent = it; preferences.accent = it },
                    onRetour = { ecran = Ecran.ACCUEIL },
                )
            }
        }
    }
}
