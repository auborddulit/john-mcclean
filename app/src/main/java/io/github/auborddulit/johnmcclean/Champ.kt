package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Kit

/**
 * Un champ à remplir, selon la maquette : titre gris au-dessus, fond de carte arrondi.
 * Le kit n'en fournit pas encore ; celui-ci n'utilise que ses couleurs.
 */
@Composable
fun Champ(
    titre: String,
    valeur: String,
    onValeur: (String) -> Unit,
    modifier: Modifier = Modifier,
    clavier: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    remplissage: ContentType? = null,
    exemple: String? = null,
    aide: String? = null,
    actif: Boolean = true,
    fin: @Composable () -> Unit = {},
) {
    val c = Kit.couleurs
    val interaction = remember { MutableInteractionSource() }
    val actuel by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        Text(
            titre, style = MaterialTheme.typography.labelMedium, color = c.texteSecondaire,
            modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(16.dp)).background(c.carte)
                .border(2.dp, if (actuel) c.accent else Color.Transparent, RoundedCornerShape(16.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = valeur, onValueChange = onValeur, enabled = actif, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.texte),
                cursorBrush = SolidColor(c.accent), keyboardOptions = clavier,
                visualTransformation = transformation, interactionSource = interaction,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = titre
                    if (remplissage != null) contentType = remplissage
                },
                decorationBox = { champ ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                        if (valeur.isEmpty() && exemple != null) {
                            Text(exemple, style = MaterialTheme.typography.bodyLarge, color = c.texteSecondaire, maxLines = 1)
                        }
                        champ()
                    }
                },
            )
            fin()
        }
        if (aide != null) Aide(aide, Modifier.padding(start = 10.dp, top = 8.dp))
    }
}
