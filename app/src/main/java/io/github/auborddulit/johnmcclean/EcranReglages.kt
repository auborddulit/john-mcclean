package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages de l'étape 1 : l'apparence seulement. Un changement s'applique tout de suite. */
@Composable
fun EcranReglages(
    theme: ModeTheme,
    onTheme: (ModeTheme) -> Unit,
    accent: Accent,
    onAccent: (Accent) -> Unit,
    onRetour: () -> Unit,
) {
    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                SectionApparence(theme, onTheme, accent, onAccent)
                PiedDeVersion(stringResource(R.string.pied_de_version, BuildConfig.VERSION_NAME))
            }
        }
    }
}
