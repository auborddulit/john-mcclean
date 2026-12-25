package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.johnmcclean.mail.ListeMails
import io.github.auborddulit.johnmcclean.mail.Mail
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.TitreSection
import kotlinx.coroutines.launch

/** L'accueil : sans boîte, il propose d'en ajouter une ; sinon, les derniers mails. Maquettes : 04 et 05-etape-3-*.png. */
@Composable
fun EcranAccueil(modele: MailsViewModel, connecte: Boolean, onReglages: () -> Unit, onCompte: () -> Unit) {
    val liste = modele.liste
    val defilement = rememberLazyListState()
    val tache = rememberCoroutineScope()
    // Une panne s'affiche en haut de la liste : on y remonte, sinon elle passerait inaperçue.
    LaunchedEffect(modele.probleme) { if (modele.probleme != null) defilement.scrollToItem(0) }
    Scaffold(
        floatingActionButton = {
            if (connecte && liste != null) {
                val actualiser = stringResource(R.string.liste_actualiser)
                BoutonFlottant(
                    actualiser,
                    onClick = { modele.actualiser(); tache.launch { defilement.animateScrollToItem(0) } },
                    // Le bouton du kit n'a pas de nom pour le lecteur d'écran.
                    modifier = Modifier.semantics { contentDescription = actualiser },
                    icone = ImageVector.vectorResource(R.drawable.ic_actualiser),
                )
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.nom_debut),
                finNom = stringResource(R.string.nom_fin),
                onReglages = onReglages,
            )
            when {
                !connecte -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_vide_titre), stringResource(R.string.accueil_vide_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_ajouter), onCompte, Modifier.padding(top = 16.dp))
                }
                liste == null && modele.probleme == null -> AuCentre {
                    CircularProgressIndicator(Modifier.size(40.dp), color = Kit.couleurs.accent, trackColor = Kit.couleurs.separateur)
                    Text(
                        stringResource(R.string.liste_en_cours), style = MaterialTheme.typography.bodyMedium,
                        color = Kit.couleurs.texteSecondaire, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                else -> Liste(modele, liste, defilement, onCompte)
            }
        }
    }
}

@Composable
private fun Liste(modele: MailsViewModel, liste: ListeMails?, defilement: LazyListState, onCompte: () -> Unit) {
    // La marge du bas laisse passer le dernier mail au-dessus du bouton flottant.
    LazyColumn(
        Modifier.fillMaxSize(), defilement,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        modele.probleme?.let { probleme ->
            item {
                Encadre(probleme, stringResource(R.string.liste_intact), Modifier.padding(top = 12.dp)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = modele::actualiser, enabled = !modele.enCours, contentPadding = PaddingValues()) {
                            Text(
                                stringResource(if (modele.enCours) R.string.liste_en_cours else R.string.liste_reessayer),
                                color = Kit.couleurs.accent,
                            )
                        }
                        TextButton(onClick = onCompte, contentPadding = PaddingValues()) {
                            Text(stringResource(R.string.liste_voir_compte), color = Kit.couleurs.accent)
                        }
                    }
                }
            }
        }
        if (liste != null) {
            item { TitreSection(titre(modele, liste)) }
            if (liste.mails.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 64.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        TitreEtTexte(stringResource(R.string.liste_vide_titre), stringResource(R.string.liste_vide_texte))
                    }
                }
            }
            items(liste.mails) { CarteMail(it) }
        }
    }
}

@Composable
private fun titre(modele: MailsViewModel, liste: ListeMails): String = when {
    modele.enCours -> stringResource(R.string.liste_en_cours)
    modele.probleme != null -> stringResource(R.string.liste_ancienne, dateCourte(LocalContext.current, liste.lue))
    liste.mails.size == 20 -> stringResource(R.string.liste_vingt)
    else -> stringResource(R.string.liste_derniers)
}

@Composable
private fun CarteMail(mail: Mail) {
    val c = Kit.couleurs
    // Lu d'un seul bloc par le lecteur d'écran.
    Carte(Modifier.semantics(mergeDescendants = true) {}, espacement = 4.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(
                mail.nom.ifEmpty { stringResource(R.string.mail_sans_expediteur) },
                style = MaterialTheme.typography.titleMedium, color = c.texte,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(dateCourte(LocalContext.current, mail.recu), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire)
        }
        Text(
            mail.objet.ifEmpty { stringResource(R.string.mail_sans_objet) },
            style = MaterialTheme.typography.bodyMedium, color = c.texte, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (mail.extrait.isNotEmpty()) {
            Text(
                mail.extrait, style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, color = c.texteSecondaire,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ColumnScope.AuCentre(contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).align(Alignment.CenterHorizontally)
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally, content = contenu,
    )
}

@Composable
private fun TitreEtTexte(titre: String, texte: String) {
    Text(
        titre, style = MaterialTheme.typography.titleMedium, fontSize = 18.sp,
        color = Kit.couleurs.texte, textAlign = TextAlign.Center,
    )
    Text(
        texte, style = MaterialTheme.typography.bodyMedium, lineHeight = 22.sp,
        color = Kit.couleurs.texteSecondaire, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 230.dp),
    )
}
