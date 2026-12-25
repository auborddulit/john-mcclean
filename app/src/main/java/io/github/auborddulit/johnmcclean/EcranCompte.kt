package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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

/** Le compte de la boîte mail. Maquettes : maquettes/04-etape-2-*.png. */
@Composable
fun EcranCompte(modele: CompteViewModel, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val f = modele.formulaire
    val focus = LocalFocusManager.current
    val bandeau = remember { SnackbarHostState() }
    var visible by remember { mutableStateOf(false) }
    var avances by rememberSaveable { mutableStateOf(false) }
    var confirmer by rememberSaveable { mutableStateOf(false) }
    val defilement = rememberScrollState()

    val texteReussite = stringResource(R.string.compte_reussite)
    LaunchedEffect(modele.reussite) {
        if (modele.reussite) {
            visible = false
            bandeau.showSnackbar(texteReussite)
            modele.reussiteDite()
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(bandeau) {
                Snackbar(it, shape = RoundedCornerShape(14.dp), containerColor = c.texte, contentColor = c.fond)
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(R.string.compte), onRetour)
            Column(Modifier.weight(1f).verticalScroll(defilement).padding(horizontal = 16.dp)) {
                Champ(
                    stringResource(R.string.compte_adresse), f.adresse, { modele.modifier(f.copy(adresse = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    remplissage = ContentType.EmailAddress + ContentType.Username, actif = !modele.enCours,
                )
                Champ(
                    stringResource(R.string.compte_mot_de_passe), f.motDePasse, { modele.modifier(f.copy(motDePasse = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    transformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    remplissage = ContentType.Password, actif = !modele.enCours,
                    exemple = if (modele.adresse != null) stringResource(R.string.compte_mot_de_passe_garde) else null,
                    fin = {
                        if (f.motDePasse.isNotEmpty()) {
                            TextButton(onClick = { visible = !visible }) {
                                Text(stringResource(if (visible) R.string.compte_masquer else R.string.compte_afficher), color = c.accent)
                            }
                        }
                    },
                )
                Champ(
                    stringResource(R.string.compte_serveur), f.serveur, { modele.modifier(f.copy(serveur = it)) },
                    clavier = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    aide = if (f.serveurChoisi) null else stringResource(R.string.compte_serveur_aide), actif = !modele.enCours,
                )
                if (avances) {
                    Champ(
                        stringResource(R.string.compte_identifiant), f.identifiant, { modele.modifier(f.copy(identifiant = it)) },
                        clavier = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                        aide = stringResource(R.string.compte_identifiant_aide), actif = !modele.enCours,
                    )
                    Champ(
                        stringResource(R.string.compte_port), f.port, { modele.modifier(f.copy(port = it)) },
                        clavier = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        aide = stringResource(R.string.compte_port_aide), actif = !modele.enCours,
                    )
                } else {
                    Carte(Modifier.padding(top = 16.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                        LigneValeur(
                            stringResource(R.string.compte_avances),
                            stringResource(R.string.compte_port_valeur, f.port), onClick = { avances = true },
                        )
                    }
                }
                modele.probleme?.let { Encadre(it) }
                BoutonPrincipal(
                    stringResource(if (modele.enCours) R.string.compte_en_cours else R.string.compte_tester),
                    onClick = { focus.clearFocus(); modele.enregistrerEtTester() },
                    actif = !modele.enCours, modifier = Modifier.padding(top = 20.dp),
                )
                Text(
                    stringResource(R.string.compte_chiffre), style = MaterialTheme.typography.bodySmall,
                    color = c.texteSecondaire, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (modele.adresse != null) {
                    TextButton(
                        onClick = { confirmer = true }, enabled = !modele.enCours,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                    ) { Text(stringResource(R.string.compte_oublier), color = c.erreur) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmer) {
        AlertDialog(
            onDismissRequest = { confirmer = false },
            title = { Text(stringResource(R.string.compte_oublier_question)) },
            text = { Text(stringResource(R.string.compte_oublier_effet)) },
            confirmButton = {
                TextButton(onClick = { confirmer = false; modele.oublier() }) {
                    Text(stringResource(R.string.compte_oublier_oui), color = c.erreur)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmer = false }) { Text(stringResource(R.string.compte_oublier_non)) }
            },
        )
    }
}

/** Ce qui s'est passé, puis quoi faire. Lu tout de suite par le lecteur d'écran. */
@Composable
private fun Encadre(probleme: Probleme) {
    val c = Kit.couleurs
    val (titre, texte) = textes(probleme)
    Carte(
        Modifier.padding(top = 20.dp).border(1.dp, c.erreur, RoundedCornerShape(16.dp))
            .semantics { liveRegion = LiveRegionMode.Polite },
        espacement = 4.dp,
    ) {
        Text(stringResource(titre), style = MaterialTheme.typography.titleMedium, color = c.erreur)
        Text(stringResource(texte), style = MaterialTheme.typography.bodyMedium, color = c.texte)
        Aide(stringResource(R.string.compte_rien_enregistre))
    }
}

private fun textes(p: Probleme): Pair<Int, Int> = when (p) {
    Probleme.ADRESSE -> R.string.pb_champ to R.string.pb_adresse
    Probleme.MOT_DE_PASSE -> R.string.pb_champ to R.string.pb_mot_de_passe
    Probleme.MOT_DE_PASSE_A_RETAPER -> R.string.pb_champ to R.string.pb_mot_de_passe_retaper
    Probleme.SERVEUR -> R.string.pb_champ to R.string.pb_serveur
    Probleme.PORT -> R.string.pb_champ to R.string.pb_port
    Probleme.IDENTIFIANTS_REFUSES -> R.string.pb_refusee to R.string.pb_refusee_texte
    Probleme.SERVEUR_INTROUVABLE -> R.string.pb_introuvable to R.string.pb_introuvable_texte
    Probleme.SERVEUR_MUET -> R.string.pb_muet to R.string.pb_muet_texte
    Probleme.CERTIFICAT_REFUSE -> R.string.pb_certificat to R.string.pb_certificat_texte
    Probleme.CHIFFREMENT_IMPOSSIBLE -> R.string.pb_chiffrement to R.string.pb_chiffrement_texte
    Probleme.ENREGISTREMENT -> R.string.pb_enregistrement to R.string.pb_enregistrement_texte
    Probleme.AUTRE -> R.string.pb_autre to R.string.pb_autre_texte
}
