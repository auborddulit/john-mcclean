package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.johnmcclean.mail.PanneRangement
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Etape
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * L'accueil : sans boîte, il propose d'en ajouter une ; sinon, les mails à trier et l'historique.
 * Maquettes : 04, 07-etape-4-a-*.png, 08-etape-5-*.png et 09-etape-6-a-*.png.
 */
@Composable
fun EcranAccueil(
    modele: MailsViewModel, connecte: Boolean, iaActive: Boolean, passages: PassagesViewModel, onPrevenir: (Boolean) -> Unit,
    historique: Boolean, onHistorique: (Boolean) -> Unit, onReglages: () -> Unit, onCompte: () -> Unit, onGroupe: (Groupe) -> Unit,
) {
    val mails = modele.mails
    val bilan = modele.bilan
    val defilement = rememberLazyListState()
    val tache = rememberCoroutineScope()
    var options by remember { mutableStateOf<MailTrie?>(null) }
    // Une panne s'affiche en haut de la liste : on y remonte, sinon elle passerait inaperçue.
    LaunchedEffect(bilan) {
        if (bilan.connexion != null || bilan.ia != null || bilan.rangement != null || bilan.dossiersPossibles.isNotEmpty()) defilement.scrollToItem(0)
    }
    Scaffold(
        snackbarHost = { BandeauAnnuler(modele) },
        floatingActionButton = {
            if (connecte && mails != null && !historique) {
                val analyser = stringResource(R.string.analyser)
                BoutonFlottant(
                    analyser,
                    onClick = { modele.analyser(); tache.launch { defilement.animateScrollToItem(0) } },
                    // Le bouton du kit n'a pas de nom pour le lecteur d'écran.
                    modifier = Modifier.semantics { contentDescription = analyser },
                    icone = KitIcones.Chercher,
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
            if (connecte && mails != null) {
                val aTrier = mails.count { it.groupe == Groupe.A_TRIER }
                Selecteur(
                    listOf(
                        false to if (aTrier == 0) stringResource(R.string.onglet_a_trier) else stringResource(R.string.section_a_trier, aTrier),
                        true to stringResource(R.string.onglet_historique),
                    ),
                    historique, onHistorique, Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                )
            }
            when {
                !connecte -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_vide_titre), stringResource(R.string.accueil_vide_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_ajouter), onCompte, Modifier.padding(top = 16.dp))
                }
                mails == null && bilan.connexion == null -> AuCentre {
                    CircularProgressIndicator(Modifier.size(40.dp), color = Kit.couleurs.accent, trackColor = Kit.couleurs.separateur)
                    Text(
                        stringResource(R.string.liste_en_cours), style = MaterialTheme.typography.bodyMedium,
                        color = Kit.couleurs.texteSecondaire, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                historique && mails != null -> Historique(modele)
                else -> Liste(modele, mails, iaActive, passages, onPrevenir, defilement, onCompte, onGroupe) { options = it }
            }
        }
    }
    options?.let { mail -> OptionsDuMail(modele, mail) { options = null } }
}

@Composable
private fun Liste(
    modele: MailsViewModel, mails: List<MailTrie>?, iaActive: Boolean, passages: PassagesViewModel, onPrevenir: (Boolean) -> Unit,
    defilement: LazyListState,
    onCompte: () -> Unit, onGroupe: (Groupe) -> Unit, onOptions: (MailTrie) -> Unit,
) {
    val groupes = remember(mails) { mails.orEmpty().groupBy { it.groupe } }
    val aTrier = groupes[Groupe.A_TRIER].orEmpty()
    val pasTries = groupes[Groupe.PAS_TRIE].orEmpty()
    val bilan = modele.bilan
    // La marge du bas laisse passer la dernière ligne au-dessus du bouton flottant.
    LazyColumn(
        Modifier.fillMaxSize(), defilement,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (modele.rangement.modeTest) item { ModeTest() }
        bilan.connexion?.let { raison ->
            item {
                Encadre(raison.enProbleme(), stringResource(R.string.liste_intact)) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = modele::analyser, enabled = modele.etape == null, contentPadding = PaddingValues()) {
                            Text(
                                stringResource(if (modele.etape != null) R.string.liste_en_cours else R.string.liste_reessayer),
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
        bilan.rangement?.let { panne -> item { RangementImpossible(modele, panne) } }
        if (bilan.dossiersPossibles.isNotEmpty()) item { DossierEnvoyes(modele, bilan.dossiersPossibles) }
        if (bilan.ia != null && pasTries.isNotEmpty()) {
            item {
                val (titre, conseil) = textes(bilan.ia)
                Encadre(
                    stringResource(titre),
                    pluralStringResource(R.plurals.ia_pas_tries, pasTries.size, pasTries.size) + " " + stringResource(conseil),
                    stringResource(R.string.ia_reessaiera),
                )
            }
        }
        if (mails == null) return@LazyColumn
        if (passages.prevenir == null) item { QuestionNotification(passages, onPrevenir) }
        modele.etape?.let { etape ->
            item {
                Aide(
                    when (etape) {
                        Etape.Lecture -> stringResource(R.string.liste_en_cours)
                        is Etape.Tri -> stringResource(R.string.tri_en_cours, etape.fait, etape.total)
                    },
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (mails.isEmpty()) {
            item { Vide(R.string.liste_vide_titre, R.string.liste_vide_texte) }
            return@LazyColumn
        }
        if (aTrier.isNotEmpty()) {
            // Hors mode test, il ne reste d'habitude que des mails à vérifier.
            val seulementAVerifier = !modele.rangement.modeTest && aTrier.all { it.affichee(modele.rangement.seuil) == Categorie.A_VERIFIER }
            section(if (seulementAVerifier) R.string.pastille_a_verifier else R.string.onglet_a_trier, aTrier, modele, onOptions)
        }
        if (aTrier.isEmpty() && pasTries.isEmpty()) item { Vide(R.string.rien_a_trier_titre, R.string.rien_a_trier_texte) }
        if (pasTries.isNotEmpty()) {
            section(R.string.section_pas_tries, pasTries, modele, onOptions, if (iaActive) null else R.string.pas_tries_sans_cle)
        }
        item {
            Carte(Modifier.padding(top = 4.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                LigneReglage(
                    stringResource(R.string.gardes), valeur = groupes[Groupe.GARDE].orEmpty().size.toString(),
                    onClick = { onGroupe(Groupe.GARDE) },
                )
                // Hors mode test, les mails écartés sont dans l'historique ; il ne reste que ceux d'avant.
                val ecartes = groupes[Groupe.ECARTE].orEmpty().size
                if (modele.rangement.modeTest || ecartes > 0) {
                    Separateur()
                    LigneReglage(stringResource(R.string.ecartes), valeur = ecartes.toString(), onClick = { onGroupe(Groupe.ECARTE) })
                }
            }
        }
        item { Aide(analyseLe(modele.dernierPassage), Modifier.padding(start = 10.dp, top = 8.dp)) }
    }
}

private fun LazyListScope.section(
    titre: Int, mails: List<MailTrie>, modele: MailsViewModel, onOptions: (MailTrie) -> Unit, aide: Int? = null,
) {
    item {
        Column {
            TitreSection(stringResource(titre, mails.size), Modifier.padding(bottom = if (aide == null) 0.dp else 4.dp))
            if (aide != null) Aide(stringResource(aide), Modifier.padding(horizontal = 10.dp))
        }
    }
    items(mails, key = { it.uid }) { mail -> CarteMail(mail, modele.rangement.seuil, { modele.donnerAvis(mail, it) }) { onOptions(mail) } }
}

@Composable
private fun ModeTest() {
    val c = Kit.couleurs
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accentDoux).padding(16.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ic_info), null, Modifier.size(22.dp), tint = c.texteAccentDoux)
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(stringResource(R.string.mode_test), style = MaterialTheme.typography.titleMedium, color = c.texteAccentDoux)
            Text(stringResource(R.string.mode_test_texte), style = MaterialTheme.typography.bodyMedium, color = c.texteAccentDoux)
        }
    }
}

/** Le dossier de rangement a disparu, ou le serveur refuse d'y mettre des mails. */
@Composable
private fun RangementImpossible(modele: MailsViewModel, panne: PanneRangement) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    val (titre, conseil) = textes(panne)
    Encadre(stringResource(titre), stringResource(conseil, modele.rangement.dossier?.nom.orEmpty()), stringResource(R.string.pb_rangement_intact)) {
        TextButton(onClick = { ouvert = true }, contentPadding = PaddingValues()) {
            Text(stringResource(R.string.envoyes_choisir), color = Kit.couleurs.accent)
        }
    }
    if (ouvert) PanneauDossier(modele, { ouvert = false })
}

/** Si le serveur ne dit pas où sont les mails envoyés, l'utilisateur montre le dossier. */
@Composable
private fun DossierEnvoyes(modele: MailsViewModel, dossiers: List<String>) {
    var ouvert by rememberSaveable { mutableStateOf(false) }
    Encadre(stringResource(R.string.envoyes_titre), stringResource(R.string.envoyes_texte), null) {
        TextButton(onClick = { ouvert = true }, contentPadding = PaddingValues()) {
            Text(stringResource(R.string.envoyes_choisir), color = Kit.couleurs.accent)
        }
    }
    if (ouvert) {
        Panneau(
            stringResource(R.string.envoyes_choisir), null,
            dossiers.map { Choix(it) { modele.choisirEnvoyes(it) } } +
                Choix(stringResource(R.string.envoyes_aucun), stringResource(R.string.envoyes_aucun_aide)) { modele.choisirEnvoyes("") },
            null,
        ) { ouvert = false }
    }
}

@Composable
private fun analyseLe(quand: Long): String {
    val date = dateCourte(LocalContext.current, quand)
    val aujourdhui = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).toLocalDate() == LocalDate.now()
    return stringResource(if (aujourdhui) R.string.analyse_a else R.string.analyse_le, date)
}

@Composable
fun Vide(titre: Int, texte: Int) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        TitreEtTexte(stringResource(titre), stringResource(texte))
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
