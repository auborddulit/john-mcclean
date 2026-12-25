package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitCouleurs
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Separateur
import kotlinx.coroutines.launch

/** Une ligne du panneau. [choisi] est null pour une simple action, vrai ou faux dans une liste de choix. */
class Choix(val titre: String, val sousTitre: String? = null, val choisi: Boolean? = null, val onClick: () -> Unit)

/** Le fond d'un panneau ou d'une fenêtre : en sombre, le gris des cartes, pour le détacher de l'écran noir. */
val KitCouleurs.fondFenetre: Color get() = if (sombre) carte else fond

/** Le panneau qui monte du bas (guide du kit), avec un contenu libre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Feuille(
    titre: String, sousTitre: String?, onFermer: () -> Unit, contenu: @Composable ColumnScope.(refermer: (ensuite: () -> Unit) -> Unit) -> Unit,
) {
    val c = Kit.couleurs
    val etat = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tache = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onFermer, sheetState = etat,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = c.fondFenetre, contentColor = c.texte,
        dragHandle = { BottomSheetDefaults.DragHandle(color = c.texteAttenue) },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 16.dp)) {
            Text(
                titre, style = MaterialTheme.typography.titleMedium, color = c.texte,
                modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
            )
            if (sousTitre != null) Aide(sousTitre, Modifier.padding(horizontal = 16.dp).padding(top = 2.dp))
            contenu { ensuite -> tache.launch { etat.hide() }.invokeOnCompletion { onFermer(); ensuite() } }
        }
    }
}

/** Une liste de choix. Toucher une ligne referme le panneau, puis fait l'action. */
@Composable
fun Panneau(titre: String, sousTitre: String?, choix: List<Choix>, note: String?, onFermer: () -> Unit) {
    val c = Kit.couleurs
    Feuille(titre, sousTitre, onFermer) { refermer ->
        Column(Modifier.padding(top = 8.dp)) {
            choix.forEachIndexed { i, ligne ->
                if (i > 0) Separateur()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .clickable(role = if (ligne.choisi == null) Role.Button else Role.RadioButton) { refermer(ligne.onClick) }
                        .semantics { if (ligne.choisi != null) selected = ligne.choisi }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ligne.titre, style = MaterialTheme.typography.bodyLarge, color = c.texte)
                        if (ligne.sousTitre != null) Aide(ligne.sousTitre)
                    }
                    if (ligne.choisi == true) Icon(KitIcones.Fait, null, Modifier.padding(start = 12.dp).size(22.dp), tint = c.accent)
                }
            }
        }
        if (note != null) Aide(note, Modifier.padding(horizontal = 16.dp).padding(top = 12.dp))
    }
}
