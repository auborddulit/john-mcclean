package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.johnmcclean.tri.Consignes
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import kotlinx.coroutines.launch

/** Les consignes de l'utilisateur, ajoutées au socle fixe. Maquette : 07-etape-4-b-*.png. */
@Composable
fun EcranConsignes(modele: IaViewModel, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val focus = LocalFocusManager.current
    val textes = LocalResources.current
    val bandeau = remember { SnackbarHostState() }
    val tache = rememberCoroutineScope()
    var texte by rememberSaveable { mutableStateOf(modele.consignes()) }
    val interaction = remember { MutableInteractionSource() }
    val actuel by interaction.collectIsFocusedAsState()
    val titre = stringResource(R.string.consignes)
    val depart = stringResource(R.string.consignes_depart)
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(titre, onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Aide(stringResource(R.string.consignes_aide), Modifier.padding(start = 10.dp, top = 8.dp, bottom = 12.dp))
                BasicTextField(
                    value = texte, onValueChange = { texte = it.take(Consignes.LONGUEUR_MAX) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.texte), cursorBrush = SolidColor(c.accent),
                    interactionSource = interaction,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp).clip(RoundedCornerShape(16.dp)).background(c.carte)
                        .border(2.dp, if (actuel) c.accent else Color.Transparent, RoundedCornerShape(16.dp)).padding(16.dp)
                        .semantics { contentDescription = titre },
                )
                Aide(
                    stringResource(R.string.consignes_longueur, texte.length, Consignes.LONGUEUR_MAX),
                    Modifier.align(Alignment.End).padding(end = 10.dp, top = 8.dp),
                )
                BoutonPrincipal(
                    stringResource(R.string.consignes_enregistrer),
                    onClick = {
                        focus.clearFocus()
                        val dit = if (modele.enregistrerConsignes(texte)) {
                            textes.getString(R.string.consignes_enregistrees, modele.version)
                        } else {
                            textes.getString(R.string.consignes_pas_gardees)
                        }
                        tache.launch { bandeau.showSnackbar(dit) }
                    },
                    actif = texte.isNotBlank(), modifier = Modifier.padding(top = 16.dp),
                )
                TextButton(
                    onClick = { texte = depart }, enabled = texte != depart,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                ) { Text(stringResource(R.string.consignes_revenir), color = if (texte != depart) c.accent else c.texteAttenue) }
                AideCentree(stringResource(R.string.consignes_note))
            }
        }
    }
}
