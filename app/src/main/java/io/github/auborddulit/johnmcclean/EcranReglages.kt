package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages, dans l'ordre du guide du kit (§ 7). Chaque réglage arrive avec la fonction qu'il commande. */
@Composable
fun EcranReglages(
    adresse: String?,
    onCompte: () -> Unit,
    onAPropos: () -> Unit,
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
                TitreSection(stringResource(R.string.section_boite))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(
                        stringResource(R.string.compte), adresse ?: stringResource(R.string.compte_a_ajouter), onClick = onCompte,
                    )
                }
                SectionApparence(theme, onTheme, accent, onAccent)
                TitreSection(stringResource(KitR.string.kit_section_l_appli))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneReglage(stringResource(KitR.string.kit_a_propos), onClick = onAPropos)
                }
                PiedDeVersion(stringResource(R.string.pied_de_version, BuildConfig.VERSION_NAME))
            }
        }
    }
}
