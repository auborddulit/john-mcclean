package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.TitreSection

/** La clé API, après avoir dit ce qui sort du téléphone. Maquette : 07-etape-4-b-*.png. */
@Composable
fun EcranCle(modele: IaViewModel, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val focus = LocalFocusManager.current
    val bandeau = remember { SnackbarHostState() }
    var visible by remember { mutableStateOf(false) }
    var confirmer by rememberSaveable { mutableStateOf(false) }
    val texteReussite = stringResource(R.string.cle_reussite)
    LaunchedEffect(modele.reussite) {
        if (modele.reussite) {
            visible = false
            bandeau.showSnackbar(texteReussite)
            modele.reussiteDite()
        }
    }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.cle_api), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                TitreSection(stringResource(R.string.cle_ce_qui_sort))
                Carte(espacement = 8.dp) {
                    Text(stringResource(R.string.cle_envoi), style = MaterialTheme.typography.bodyMedium, color = c.texte)
                    Text(stringResource(R.string.cle_envoi_liste), style = MaterialTheme.typography.bodyMedium, color = c.texte)
                    Aide(stringResource(R.string.cle_jamais))
                    Aide(stringResource(R.string.cle_sans))
                }
                Carte(Modifier.padding(top = 16.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneInterrupteur(stringResource(R.string.cle_accord), modele.accord, modele::choisirAccord)
                }
                Champ(
                    stringResource(R.string.cle_champ), modele.saisie, modele::saisir,
                    // Un clavier de mot de passe : il ne retient pas ce qui est tapé.
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    exemple = if (modele.clePresente) stringResource(R.string.cle_gardee) else null, actif = !modele.enCours,
                    fin = {
                        if (modele.saisie.isNotEmpty()) {
                            TextButton(onClick = { visible = !visible }) {
                                Text(stringResource(if (visible) R.string.compte_masquer else R.string.compte_afficher), color = c.accent)
                            }
                        }
                    },
                )
                val panne = modele.panne
                if (panne != null) {
                    val (titre, texte) = textes(panne)
                    Encadre(
                        stringResource(titre), stringResource(texte), stringResource(R.string.compte_rien_enregistre),
                        Modifier.padding(top = 20.dp),
                    )
                } else if (modele.enregistrementRate) {
                    Encadre(
                        stringResource(R.string.cle_pas_gardee), stringResource(R.string.cle_pas_gardee_texte), null,
                        Modifier.padding(top = 20.dp),
                    )
                }
                BoutonPrincipal(
                    stringResource(if (modele.enCours) R.string.cle_en_cours else R.string.compte_tester),
                    onClick = { focus.clearFocus(); modele.enregistrerEtTester() },
                    actif = modele.pretAEnregistrer, modifier = Modifier.padding(top = 20.dp),
                )
                AideCentree(stringResource(if (modele.accord) R.string.cle_chiffree else R.string.cle_accord_requis))
                if (modele.clePresente) {
                    TextButton(
                        onClick = { confirmer = true }, enabled = !modele.enCours,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 24.dp),
                    ) { Text(stringResource(R.string.cle_effacer), color = c.erreur) }
                }
            }
        }
    }
    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text(stringResource(R.string.cle_effacer_question)) },
            text = { Text(stringResource(R.string.cle_effacer_effet)) },
            confirmButton = {
                TextButton(onClick = { confirmer = false; modele.effacerCle() }) {
                    Text(stringResource(R.string.cle_effacer_oui), color = c.erreur)
                }
            },
            dismissButton = { TextButton(onClick = { confirmer = false }) { Text(stringResource(R.string.compte_oublier_non)) } },
        )
    }
}

/** Une explication centrée sous un bouton. */
@Composable
internal fun AideCentree(texte: String) {
    Text(
        texte, style = MaterialTheme.typography.bodySmall, color = Kit.couleurs.texteSecondaire, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}
