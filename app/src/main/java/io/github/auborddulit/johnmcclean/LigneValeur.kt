package io.github.auborddulit.johnmcclean

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import io.github.auborddulit.kit.LigneReglage

/**
 * Une ligne du kit avec sa valeur à droite, ou dessous si la place manque (longue adresse,
 * grande taille de texte) : le titre reste toujours lisible.
 */
@Composable
fun LigneValeur(titre: String, valeur: String, onClick: () -> Unit) {
    val dessous = (titre.length + valeur.length) * LocalDensity.current.fontScale > 34
    LigneReglage(titre, sousTitre = valeur.takeIf { dessous }, valeur = valeur.takeUnless { dessous }, onClick = onClick)
}
