package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur

/** « Toujours garder » ou « Toujours écarter ». Maquette : 07-etape-4-b-*.png. */
@Composable
fun EcranListe(modele: MailsViewModel, garder: Boolean, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val expediteurs = modele.listes.expediteurs.filter { it.garder == garder }
    var ajout by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        snackbarHost = { BandeauAnnuler(modele) },
        floatingActionButton = {
            val ajouter = stringResource(R.string.liste_ajouter)
            BoutonFlottant(ajouter, { ajout = true }, Modifier.semantics { contentDescription = ajouter })
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(if (garder) R.string.toujours_garder else R.string.toujours_ecarter), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Aide(
                    stringResource(if (garder) R.string.toujours_garder_aide else R.string.toujours_ecarter_aide),
                    Modifier.padding(start = 10.dp, top = 8.dp, bottom = 12.dp),
                )
                if (expediteurs.isEmpty()) {
                    Aide(stringResource(R.string.liste_personne), Modifier.padding(start = 10.dp))
                } else {
                    Carte(Modifier.padding(bottom = 96.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        expediteurs.forEachIndexed { i, e ->
                            if (i > 0) Separateur()
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                                    Text(e.valeur, style = MaterialTheme.typography.bodyLarge, color = c.texte)
                                    Aide(stringResource(if ('@' in e.valeur) R.string.liste_adresse else R.string.liste_domaine))
                                }
                                IconButton(onClick = { modele.retirer(e) }) {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_retirer), stringResource(R.string.liste_retirer, e.valeur),
                                        tint = c.texteSecondaire,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (ajout) Ajout(modele, garder) { ajout = false }
}

@Composable
private fun Ajout(modele: MailsViewModel, garder: Boolean, onFermer: () -> Unit) {
    val c = Kit.couleurs
    var saisie by rememberSaveable { mutableStateOf("") }
    var erreur by rememberSaveable { mutableStateOf<ErreurAjout?>(null) }
    AlertDialog(
        onDismissRequest = onFermer, containerColor = c.fond,
        title = { Text(stringResource(if (garder) R.string.toujours_garder else R.string.toujours_ecarter)) },
        text = {
            Column {
                Champ(
                    stringResource(R.string.ajout_champ), saisie, { saisie = it; erreur = null },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    aide = stringResource(R.string.ajout_aide),
                )
                erreur?.let {
                    Text(
                        stringResource(if (it == ErreurAjout.ILLISIBLE) R.string.ajout_illisible else R.string.ajout_partage),
                        style = MaterialTheme.typography.bodyMedium, color = c.erreur,
                        modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { erreur = modele.ajouter(saisie, garder); if (erreur == null) onFermer() }) {
                Text(stringResource(R.string.liste_ajouter), color = c.accent)
            }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text(stringResource(R.string.compte_oublier_non), color = c.accent) } },
    )
}
