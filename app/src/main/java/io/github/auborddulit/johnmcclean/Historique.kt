package io.github.auborddulit.johnmcclean

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.johnmcclean.tri.Avis
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.TitreSection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** Chaque mail déplacé, avec « Annuler ». Maquette : 09-etape-6-a-*.png, écrans 3 et 4. */
@Composable
fun Historique(modele: MailsViewModel) {
    val attente = modele.mails.orEmpty().filter { it.groupe == Groupe.EN_ATTENTE }
    val jours = remember(modele.deplacements) {
        modele.deplacements.groupBy { Instant.ofEpochMilli(it.quand).atZone(ZoneId.systemDefault()).toLocalDate() }.toList()
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (attente.isEmpty() && jours.isEmpty()) {
            item {
                Vide(
                    R.string.historique_vide_titre,
                    if (modele.rangement.modeTest) R.string.historique_vide_test else R.string.historique_vide_texte,
                )
            }
        }
        if (attente.isNotEmpty()) item { TitreSection(stringResource(R.string.historique_attente)) }
        items(attente, key = { "attente-${it.uid}" }) { mail ->
            CarteDeplacement(mail, null, stringResource(R.string.historique_attente_texte), actif = true) { modele.laisser(mail) }
        }
        jours.forEach { (jour, deplacements) ->
            item { TitreSection(titreDuJour(jour, deplacements.first().quand)) }
            items(deplacements, key = { it.id }) { d ->
                CarteDeplacement(
                    d.mail, d.quand,
                    when {
                        d.remis -> stringResource(R.string.historique_remis)
                        d.mail.avis == Avis.ECARTER -> stringResource(R.string.raison_par_toi)
                        else -> raison(d.mail)
                    },
                    actif = d.id !in modele.retours,
                    onAnnuler = if (d.remis) null else ({ modele.annulerDeplacement(d) }),
                )
            }
        }
    }
}

@Composable
private fun titreDuJour(jour: LocalDate, quand: Long): String = when (jour) {
    LocalDate.now() -> stringResource(R.string.date_aujourdhui)
    LocalDate.now().minusDays(1) -> stringResource(R.string.date_hier_titre)
    else -> dateCourte(LocalContext.current, quand)
}

@Composable
private fun CarteDeplacement(mail: MailTrie, quand: Long?, dessous: String, actif: Boolean, onAnnuler: (() -> Unit)?) {
    val c = Kit.couleurs
    val nom = mail.nom.ifEmpty { stringResource(R.string.mail_sans_expediteur) }
    Carte(espacement = 4.dp) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(
                    nom, style = MaterialTheme.typography.titleMedium, color = c.texte,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (quand != null) {
                    Text(
                        DateFormat.getTimeFormat(LocalContext.current).format(Date(quand)),
                        style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    )
                }
            }
            Text(
                mail.objet.ifEmpty { stringResource(R.string.mail_sans_objet) },
                style = MaterialTheme.typography.bodyMedium, color = c.texte, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (dessous.isNotEmpty()) {
                Text(
                    dessous, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, color = c.texteSecondaire,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onAnnuler != null) {
            BoutonContour(
                stringResource(if (actif) R.string.bandeau_annuler else R.string.historique_retour), nom,
                Modifier.fillMaxWidth().padding(top = 4.dp), actif, onAnnuler,
            )
        }
    }
}
