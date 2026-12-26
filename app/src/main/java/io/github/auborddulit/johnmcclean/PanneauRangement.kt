package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.johnmcclean.mail.Dossiers
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.Separateur
import kotlin.math.roundToInt

/** Où ranger les démarchages. [ensuite] suit le choix. Maquette : 09-etape-6-b-*.png, écran 7. */
@Composable
fun PanneauDossier(modele: MailsViewModel, onFermer: () -> Unit, ensuite: () -> Unit = {}) {
    val c = Kit.couleurs
    LaunchedEffect(Unit) { modele.chargerDossiers() }
    Feuille(stringResource(R.string.dossier_rangement), stringResource(R.string.dossier_aide), onFermer) { refermer ->
        when (val lus = modele.dossiers) {
            null -> Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), color = c.accent, trackColor = c.separateur)
                Text(stringResource(R.string.dossier_lecture), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
            }
            is Dossiers.Rates -> Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) {
                val (titre, conseil) = textes(lus.raison.enProbleme())
                Text(stringResource(titre), style = MaterialTheme.typography.titleMedium, color = c.erreur)
                Text(stringResource(conseil), style = MaterialTheme.typography.bodyMedium, color = c.texte)
                TextButton(onClick = modele::chargerDossiers, contentPadding = PaddingValues()) {
                    Text(stringResource(R.string.liste_reessayer), color = c.accent)
                }
            }
            is Dossiers.Lus -> {
                Column(Modifier.padding(top = 8.dp)) {
                    lus.dossiers.forEachIndexed { i, dossier ->
                        if (i > 0) Separateur()
                        val choix = Choix(dossier.nom, choisi = dossier.chemin == modele.rangement.dossier?.chemin) { modele.choisirDossier(dossier); ensuite() }
                        LigneDeChoix(choix) { refermer(choix.onClick) }
                    }
                }
                if (lus.dossiers.isEmpty()) {
                    Text(
                        stringResource(R.string.dossier_aucun), style = MaterialTheme.typography.bodyLarge, color = c.texte,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Aide(stringResource(R.string.dossier_note), Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
                TextButton(onClick = modele::chargerDossiers, Modifier.padding(horizontal = 16.dp), contentPadding = PaddingValues()) {
                    Text(stringResource(R.string.dossier_relire), color = c.accent)
                }
            }
        }
    }
}

/** Ce qui va changer, avant de laisser l'app déplacer des mails. Maquette : 09-etape-6-b-*.png, écran 8. */
@Composable
fun PanneauModeTest(modele: MailsViewModel, onFermer: () -> Unit) {
    val c = Kit.couleurs
    val deja = modele.dejaReperes.size
    var ranger by rememberSaveable { mutableStateOf(false) }
    val nom = modele.rangement.dossier?.nom.orEmpty()
    Feuille(stringResource(R.string.couper_question), stringResource(R.string.couper_effet, nom), onFermer) { refermer ->
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
            listOf(
                stringResource(R.string.couper_seuil, modele.rangement.seuil), stringResource(R.string.couper_rien),
                stringResource(R.string.couper_annuler),
            ).forEach { ligne ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 8.dp).size(5.dp).background(c.accent, CircleShape))
                    Text(ligne, style = MaterialTheme.typography.bodyMedium, color = c.texte)
                }
            }
        }
        if (deja > 0) {
            Separateur()
            LigneInterrupteur(
                pluralStringResource(R.plurals.couper_deja, deja, deja), ranger, { ranger = it },
                sousTitre = pluralStringResource(R.plurals.couper_deja_sinon, deja),
            )
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
            BoutonPrincipal(stringResource(R.string.couper_oui), { refermer { modele.couperModeTest(ranger) } })
            BoutonSecondaire(stringResource(R.string.couper_non), { refermer {} })
        }
    }
}

/** La certitude demandée à l'IA. Maquette : 09-etape-6-b-*.png, écran 9. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanneauCertitude(modele: MailsViewModel, onFermer: () -> Unit) {
    val c = Kit.couleurs
    val bornes = ReglagesTri.SEUILS
    // Un cran par pour cent, pour que le lecteur d'écran avance aussi d'un en un.
    val etat = rememberSliderState(modele.rangement.seuil.toFloat(), bornes.count() - 2, bornes.first.toFloat()..bornes.last.toFloat())
    val seuil = etat.value.roundToInt()
    val titre = stringResource(R.string.certitude)
    val valeur = stringResource(R.string.pour_cent, seuil)
    Feuille(titre, stringResource(R.string.certitude_aide), onFermer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valeur, style = MaterialTheme.typography.headlineLarge, fontSize = 44.sp, lineHeight = 52.sp, color = c.texte)
            val mot = when {
                seuil < ReglagesTri.SEUIL_CONSEILLE -> R.string.certitude_moins
                seuil < 95 -> R.string.certitude_prudent
                else -> R.string.certitude_tres
            }
            Text(stringResource(mot), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
            val couleurs = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separateur)
            Slider(
                etat, onValueChange = { etat.value = it }, onValueChangeFinished = { modele.choisirSeuil(etat.value.roundToInt()) },
                modifier = Modifier.padding(top = 8.dp).semantics { contentDescription = titre; stateDescription = valeur },
                thumb = { Box(Modifier.size(24.dp).background(c.accent, CircleShape)) },
                track = {
                    SliderDefaults.Track(
                        it, Modifier.height(6.dp), colors = couleurs, drawStopIndicator = null, drawTick = { _, _ -> },
                        thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp,
                    )
                },
            )
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                Aide(stringResource(R.string.pour_cent, bornes.first) + "\n" + stringResource(R.string.certitude_bas), Modifier.weight(1f))
                Text(
                    stringResource(R.string.pour_cent, bornes.last) + "\n" + stringResource(R.string.certitude_haut),
                    style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire, textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                )
            }
            val conseille = ReglagesTri.SEUIL_CONSEILLE
            TextButton(
                onClick = { etat.value = conseille.toFloat(); modele.choisirSeuil(conseille) }, enabled = seuil != conseille, modifier = Modifier.padding(vertical = 4.dp),
            ) { Text(stringResource(R.string.certitude_revenir, conseille), color = if (seuil != conseille) c.accent else c.texteSecondaire) }
        }
        Aide(stringResource(R.string.certitude_note), Modifier.padding(horizontal = 16.dp))
    }
}
