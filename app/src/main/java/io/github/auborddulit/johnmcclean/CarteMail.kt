package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.johnmcclean.mail.Domaines
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.johnmcclean.tri.Origine
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Pastille

/** Un mail : qui, quoi, pourquoi il est rangé là, et les boutons pour corriger. */
@Composable
fun CarteMail(mail: MailTrie, seuil: Int, onAvis: (Avis) -> Unit, onOptions: () -> Unit) {
    val c = Kit.couleurs
    val nom = mail.nom.ifEmpty { stringResource(R.string.mail_sans_expediteur) }
    val aTrier = mail.groupe == Groupe.A_TRIER
    Carte(espacement = 4.dp) {
        // Le texte est lu d'un seul bloc par le lecteur d'écran ; les boutons restent à part.
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(
                    nom, style = MaterialTheme.typography.titleMedium, color = c.texte,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                when {
                    !aTrier -> Text(
                        dateCourte(LocalContext.current, mail.recu),
                        style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    )
                    mail.affichee(seuil) == Categorie.DEMARCHAGE -> Pastille(stringResource(R.string.pastille_demarchage))
                    else -> PastilleContour(stringResource(R.string.pastille_a_verifier))
                }
            }
            Text(
                mail.objet.ifEmpty { stringResource(R.string.mail_sans_objet) },
                style = MaterialTheme.typography.bodyMedium, color = c.texte, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val dessous = if (mail.groupe == Groupe.PAS_TRIE) mail.texte else raison(mail)
            if (dessous.isNotEmpty()) {
                Text(
                    dessous, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, color = c.texteSecondaire,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (mail.groupe != Groupe.PAS_TRIE) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (mail.groupe != Groupe.GARDE) {
                    BoutonContour(stringResource(R.string.garder), nom, Modifier.weight(1f)) { onAvis(Avis.GARDER) }
                }
                if (mail.groupe != Groupe.ECARTE) {
                    BoutonContour(stringResource(R.string.ecarter), nom, Modifier.weight(1f)) { onAvis(Avis.ECARTER) }
                }
                IconButton(onClick = onOptions) {
                    Icon(KitIcones.PlusDOptions, stringResource(R.string.options_de, nom), tint = c.texteSecondaire)
                }
            }
        }
    }
}

@Composable
fun raison(mail: MailTrie): String = when (mail.origine) {
    Origine.CONNU -> stringResource(R.string.raison_connu)
    Origine.TOUJOURS_GARDER -> stringResource(R.string.raison_toujours_garder)
    Origine.TOUJOURS_ECARTER -> stringResource(R.string.raison_toujours_ecarter)
    Origine.IA, null -> mail.raison
}

@Composable
private fun PastilleContour(texte: String) {
    val c = Kit.couleurs
    Text(
        texte, style = MaterialTheme.typography.labelMedium, color = c.texte,
        modifier = Modifier.border(1.dp, c.texteAttenue, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun BoutonContour(texte: String, nom: String?, modifier: Modifier, actif: Boolean = true, onClick: () -> Unit) {
    val c = Kit.couleurs
    OutlinedButton(
        onClick = onClick, enabled = actif,
        // Dix boutons « Garder » de suite ne diraient rien au lecteur d'écran : il ajoute l'expéditeur.
        modifier = modifier.heightIn(min = 48.dp).semantics { if (nom != null) contentDescription = "$texte, $nom" },
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, c.texteAttenue),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent), contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text(texte, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Les listes d'expéditeurs, depuis le bouton ⋮ d'un mail. */
@Composable
fun OptionsDuMail(modele: MailsViewModel, mail: MailTrie, onFermer: () -> Unit) {
    val adresse = Domaines.normaliser(mail.adresse)?.takeIf { '@' in it }
    val domaine = adresse?.substringAfterLast('@')?.takeUnless(Domaines::partage)
    val choix = buildList {
        if (adresse != null) {
            add(Choix(stringResource(R.string.toujours_garder_adresse)) { modele.lister(adresse, garder = true, depuis = mail) })
            add(Choix(stringResource(R.string.toujours_ecarter_adresse)) { modele.lister(adresse, garder = false, depuis = mail) })
        }
        if (domaine != null) {
            add(
                Choix(stringResource(R.string.toujours_ecarter_domaine, domaine), stringResource(R.string.toujours_ecarter_domaine_aide)) {
                    modele.lister(domaine, garder = false, depuis = mail)
                },
            )
        }
    }
    Panneau(
        mail.nom.ifEmpty { stringResource(R.string.mail_sans_expediteur) }, mail.adresse.takeIf { it.isNotEmpty() && it != mail.nom }, choix,
        stringResource(if (choix.isEmpty()) R.string.options_sans_adresse else R.string.options_note), onFermer,
    )
}
