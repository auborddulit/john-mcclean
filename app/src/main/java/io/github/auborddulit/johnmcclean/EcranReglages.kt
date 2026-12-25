package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.johnmcclean.passage.Frequence
import io.github.auborddulit.johnmcclean.tri.Listes
import io.github.auborddulit.johnmcclean.tri.Modele
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.ModeTheme
import io.github.auborddulit.kit.PiedDeVersion
import io.github.auborddulit.kit.SectionApparence
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

/** Les réglages, dans l'ordre du guide du kit (§ 7). Chaque réglage arrive avec la fonction qu'il commande. */
@Composable
fun EcranReglages(
    adresse: String?,
    onCompte: () -> Unit,
    ia: IaViewModel,
    listes: Listes,
    passages: PassagesViewModel,
    onPrevenir: (Boolean) -> Unit,
    onCle: () -> Unit,
    onConsignes: () -> Unit,
    onListe: (garder: Boolean) -> Unit,
    onAPropos: () -> Unit,
    theme: ModeTheme,
    onTheme: (ModeTheme) -> Unit,
    accent: Accent,
    onAccent: (Accent) -> Unit,
    onRetour: () -> Unit,
) {
    var panneau by rememberSaveable { mutableStateOf<Panneaux?>(null) }
    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(KitR.string.kit_reglages), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                TitreSection(stringResource(R.string.section_boite))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(
                        stringResource(R.string.compte), adresse ?: stringResource(R.string.compte_a_ajouter), onClick = onCompte,
                    )
                }
                TitreSection(stringResource(R.string.section_ia))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    val etatCle = when {
                        !ia.clePresente -> R.string.compte_a_ajouter
                        !ia.accord -> R.string.cle_sans_accord
                        else -> R.string.cle_enregistree
                    }
                    LigneValeur(stringResource(R.string.cle_api), stringResource(etatCle), onClick = onCle)
                    Separateur()
                    LigneValeur(stringResource(R.string.modele), ia.modele.nom, onClick = { panneau = Panneaux.MODELE })
                    Separateur()
                    LigneValeur(stringResource(R.string.consignes), stringResource(R.string.consignes_version, ia.version), onClick = onConsignes)
                    Separateur()
                    LigneValeur(
                        stringResource(R.string.limite), stringResource(R.string.limite_mails, ia.limite),
                        onClick = { panneau = Panneaux.LIMITE },
                    )
                    Separateur()
                    Aide(stringResource(R.string.ia_note), Modifier.padding(16.dp))
                }
                TitreSection(stringResource(R.string.section_tri))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.frequence), style = MaterialTheme.typography.bodyLarge, color = Kit.couleurs.texte)
                        Selecteur(
                            listOf(
                                Frequence.QUART_D_HEURE to stringResource(R.string.frequence_quart),
                                Frequence.HEURE to stringResource(R.string.frequence_heure),
                                Frequence.JOUR to stringResource(R.string.frequence_jour),
                            ),
                            passages.frequence, passages::choisirFrequence,
                        )
                        Aide(stringResource(R.string.frequence_aide))
                    }
                    Separateur()
                    LigneValeur(stringResource(R.string.notif_jour), etatNotification(passages), onClick = { panneau = Panneaux.NOTIFICATION })
                    Separateur()
                    val (gardes, ecartes) = listes.expediteurs.partition { it.garder }
                    LigneValeur(stringResource(R.string.toujours_garder), gardes.size.toString(), onClick = { onListe(true) })
                    Separateur()
                    LigneValeur(stringResource(R.string.toujours_ecarter), ecartes.size.toString(), onClick = { onListe(false) })
                }
                SectionApparence(theme, onTheme, accent, onAccent)
                TitreSection(stringResource(KitR.string.kit_section_l_appli))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneReglage(stringResource(KitR.string.kit_a_propos), onClick = onAPropos)
                }
                PiedDeVersion(stringResource(R.string.pied_de_version, BuildConfig.VERSION_NAME))
            }
        }
    }
    when (panneau) {
        Panneaux.MODELE -> Panneau(
            stringResource(R.string.modele), null,
            Modele.entries.map { m ->
                val prix = when (m) {
                    Modele.HAIKU -> R.string.modele_haiku
                    Modele.SONNET -> R.string.modele_sonnet
                    Modele.OPUS -> R.string.modele_opus
                }
                Choix(m.nom, stringResource(prix), m == ia.modele) { ia.choisirModele(m) }
            },
            null,
        ) { panneau = null }
        Panneaux.LIMITE -> Panneau(
            stringResource(R.string.limite), stringResource(R.string.limite_aide),
            listOf(20, 50, 100, 200).map { n -> Choix(stringResource(R.string.limite_mails, n), null, n == ia.limite) { ia.choisirLimite(n) } },
            null,
        ) { panneau = null }
        Panneaux.NOTIFICATION -> PanneauNotification(passages, onPrevenir) { panneau = null }
        null -> Unit
    }
}

private enum class Panneaux { MODELE, LIMITE, NOTIFICATION }
