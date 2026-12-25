package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit

/** Ce qui s'est passé, quoi faire, puis ce qui reste intact. Lu tout de suite par le lecteur d'écran. */
@Composable
fun Encadre(probleme: Probleme, intact: String, modifier: Modifier = Modifier, boutons: @Composable ColumnScope.() -> Unit = {}) {
    val c = Kit.couleurs
    val (titre, texte) = textes(probleme)
    Carte(
        modifier.border(1.dp, c.erreur, RoundedCornerShape(16.dp)).semantics { liveRegion = LiveRegionMode.Polite },
        espacement = 4.dp,
    ) {
        Text(stringResource(titre), style = MaterialTheme.typography.titleMedium, color = c.erreur)
        Text(stringResource(texte), style = MaterialTheme.typography.bodyMedium, color = c.texte)
        Aide(intact)
        boutons()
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
