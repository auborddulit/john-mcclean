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
import io.github.auborddulit.johnmcclean.mail.PanneRangement
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit

/** Ce qui s'est passé, quoi faire, puis ce qui reste intact. Lu tout de suite par le lecteur d'écran. */
@Composable
fun Encadre(titre: String, texte: String, intact: String?, modifier: Modifier = Modifier, boutons: @Composable ColumnScope.() -> Unit = {}) {
    val c = Kit.couleurs
    Carte(
        modifier.border(1.dp, c.erreur, RoundedCornerShape(16.dp)).semantics { liveRegion = LiveRegionMode.Polite },
        espacement = 4.dp,
    ) {
        Text(titre, style = MaterialTheme.typography.titleMedium, color = c.erreur)
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = c.texte)
        if (intact != null) Aide(intact)
        boutons()
    }
}

@Composable
fun Encadre(probleme: Probleme, intact: String, modifier: Modifier = Modifier, boutons: @Composable ColumnScope.() -> Unit = {}) {
    val (titre, texte) = textes(probleme)
    Encadre(stringResource(titre), stringResource(texte), intact, modifier, boutons)
}

/** Le titre d'une panne de l'IA, et quoi faire. */
fun textes(p: PanneIa): Pair<Int, Int> = when (p) {
    PanneIa.CLE_REFUSEE -> R.string.ia_cle_refusee to R.string.ia_cle_refusee_texte
    PanneIa.CREDIT_EPUISE -> R.string.ia_credit to R.string.ia_credit_texte
    PanneIa.PLAFOND_CLAUDE -> R.string.ia_plafond to R.string.ia_plafond_texte
    PanneIa.MODELE_INDISPONIBLE -> R.string.ia_modele to R.string.ia_modele_texte
    PanneIa.DEBORDEE -> R.string.ia_debordee to R.string.ia_debordee_texte
    PanneIa.SANS_RESEAU -> R.string.ia_reseau to R.string.ia_reseau_texte
    PanneIa.DEMANDE_REFUSEE -> R.string.ia_demande to R.string.ia_demande_texte
    PanneIa.LIMITE_DU_JOUR -> R.string.ia_limite to R.string.ia_limite_texte
}

/** Le titre d'un rangement impossible, et quoi faire. */
fun textes(p: PanneRangement): Pair<Int, Int> = when (p) {
    PanneRangement.DOSSIER_INTROUVABLE -> R.string.pb_dossier to R.string.pb_dossier_texte
    PanneRangement.REFUSE -> R.string.pb_rangement to R.string.pb_rangement_texte
}

/** Le titre d'un problème de connexion, et quoi faire. */
fun textes(p: Probleme): Pair<Int, Int> = when (p) {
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
