package io.github.auborddulit.johnmcclean

import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneInterrupteur
import io.github.auborddulit.kit.Separateur
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Date

/** La question posée une seule fois sur l'accueil. Maquette : 08-etape-5-*.png, écran 1. */
@Composable
fun QuestionNotification(modele: PassagesViewModel, onPrevenir: (Boolean) -> Unit) {
    val c = Kit.couleurs
    Carte(espacement = 4.dp) {
        Text(stringResource(R.string.notif_question), style = MaterialTheme.typography.titleMedium, color = c.texte)
        Text(
            stringResource(R.string.notif_question_texte, heureCourte(modele.heure)),
            style = MaterialTheme.typography.bodyMedium, color = c.texte,
        )
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
            BoutonContour(stringResource(R.string.notif_non), null, Modifier.weight(1f)) { onPrevenir(false) }
            Button(
                onClick = { onPrevenir(true) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.surAccent),
            ) { Text(stringResource(R.string.notif_oui), style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** Ce que la ligne des réglages affiche. */
@Composable
fun etatNotification(modele: PassagesViewModel): String = when {
    modele.prevenir != true || modele.jours.isEmpty() -> stringResource(R.string.notif_jamais)
    modele.bloquee -> stringResource(R.string.notif_bloquee)
    else -> heureCourte(modele.heure)
}

/** Le panneau « Notification du jour ». Maquette : 08-etape-5-*.png, écrans 4 et 5. */
@Composable
fun PanneauNotification(modele: PassagesViewModel, onPrevenir: (Boolean) -> Unit, onFermer: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    var horloge by rememberSaveable { mutableStateOf(false) }
    val actif = modele.prevenir == true
    Feuille(stringResource(R.string.notif_jour), stringResource(R.string.notif_jour_aide), onFermer) {
        LigneInterrupteur(stringResource(R.string.notif_me_prevenir), actif, onPrevenir, Modifier.padding(top = 8.dp))
        if (!actif) return@Feuille
        if (modele.bloquee) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.notif_bloquee_texte), style = MaterialTheme.typography.bodyMedium, color = c.erreur)
                TextButton(
                    onClick = {
                        contexte.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexte.packageName),
                        )
                    },
                    contentPadding = PaddingValues(),
                ) { Text(stringResource(R.string.notif_reglages_android), color = c.accent) }
            }
        }
        Separateur()
        LigneValeur(stringResource(R.string.notif_heure), heureCourte(modele.heure), onClick = { horloge = true })
        Separateur()
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.notif_jours), style = MaterialTheme.typography.bodyLarge, color = c.texte)
            Jours(modele)
            Aide(stringResource(if (modele.jours.isEmpty()) R.string.notif_aucun_jour else R.string.notif_jours_aide))
        }
    }
    if (horloge) Horloge(modele.heure, { horloge = false }) { modele.choisirHeure(it); horloge = false }
}

@Composable
private fun Jours(modele: PassagesViewModel) {
    val c = Kit.couleurs
    val langue = LocalConfiguration.current.locales[0]
    val premier = WeekFields.of(langue).firstDayOfWeek
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        (0L..6L).map(premier::plus).forEach { jour ->
            val choisi = jour in modele.jours
            val nom = jour.getDisplayName(TextStyle.FULL_STANDALONE, langue)
            Box(
                Modifier.weight(1f).widthIn(max = 48.dp).aspectRatio(1f).clip(CircleShape)
                    .background(if (choisi) c.accent else Color.Transparent)
                    .then(if (choisi) Modifier else Modifier.border(1.dp, c.texteAttenue, CircleShape))
                    .toggleable(choisi, role = Role.Checkbox) { modele.choisirJour(jour, it) }
                    .semantics { contentDescription = nom },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    jour.getDisplayName(TextStyle.NARROW_STANDALONE, langue), style = MaterialTheme.typography.labelLarge,
                    color = if (choisi) c.surAccent else c.texte, modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Horloge(depart: LocalTime, onFermer: () -> Unit, onChoix: (LocalTime) -> Unit) {
    val c = Kit.couleurs
    val creux = if (c.sombre) c.fond else c.carte
    val etat = rememberTimePickerState(depart.hour, depart.minute, DateFormat.is24HourFormat(LocalContext.current))
    // Sans cela, Material teinte la fenêtre en gris au lieu de garder le fond du kit.
    CompositionLocalProvider(LocalTonalElevationEnabled provides false) {
        TimePickerDialog(
            onDismissRequest = onFermer, containerColor = c.fondFenetre,
            title = {
                Text(
                    stringResource(R.string.notif_heure_titre), style = MaterialTheme.typography.titleSmall, color = c.texteSecondaire,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = { onChoix(LocalTime.of(etat.hour, etat.minute)) }) { Text(stringResource(R.string.ok), color = c.accent) }
            },
            dismissButton = { TextButton(onClick = onFermer) { Text(stringResource(R.string.compte_oublier_non), color = c.accent) } },
        ) {
            TimePicker(
                etat,
                colors = TimePickerDefaults.colors(
                    clockDialColor = creux, selectorColor = c.accent,
                    clockDialSelectedContentColor = c.surAccent, clockDialContentColor = c.texte,
                    timeSelectorSelectedContainerColor = c.accentDoux, timeSelectorSelectedContentColor = c.texteAccentDoux,
                    timeSelectorContainerColor = creux, timeSelectorContentColor = c.texte,
                    periodSelectorSelectedContainerColor = c.accentDoux, periodSelectorSelectedContentColor = c.texteAccentDoux,
                    periodSelectorContentColor = c.texte, periodSelectorBorderColor = c.texteAttenue,
                ),
            )
        }
    }
}

/** « 18:00 », ou « 6:00 PM » selon le téléphone. */
@Composable
private fun heureCourte(heure: LocalTime): String =
    DateFormat.getTimeFormat(LocalContext.current).format(Date.from(LocalDate.now().atTime(heure).atZone(ZoneId.systemDefault()).toInstant()))
