package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit

/** L'accueil : sans boîte, il propose d'en ajouter une. Maquette : maquettes/04-etape-2-*.png. */
@Composable
fun EcranAccueil(connecte: Boolean, onReglages: () -> Unit, onAjouter: () -> Unit) {
    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.nom_debut),
                finNom = stringResource(R.string.nom_fin),
                onReglages = onReglages,
            )
            Column(
                Modifier.weight(1f).align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(if (connecte) R.string.accueil_connecte_titre else R.string.accueil_vide_titre),
                    style = MaterialTheme.typography.titleMedium, fontSize = 18.sp,
                    color = Kit.couleurs.texte, textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(if (connecte) R.string.accueil_connecte_texte else R.string.accueil_vide_texte),
                    style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp,
                    color = Kit.couleurs.texteSecondaire, textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 230.dp),
                )
                if (!connecte) {
                    BoutonPrincipal(
                        stringResource(R.string.accueil_ajouter), onAjouter, Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}
