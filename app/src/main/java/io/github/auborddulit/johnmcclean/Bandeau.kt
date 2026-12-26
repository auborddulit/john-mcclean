package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Kit

/** Le bandeau du bas, aux couleurs inversées du thème. */
@Composable
fun Bandeau(etat: SnackbarHostState) {
    val c = Kit.couleurs
    SnackbarHost(etat) {
        Snackbar(
            it, shape = RoundedCornerShape(14.dp), containerColor = c.texte, contentColor = c.fond,
            // La couleur d'accent manquerait de contraste sur ce fond inversé, dans certains thèmes.
            actionColor = c.fond,
        )
    }
}

/** Dit ce qui vient de changer et propose « Annuler », ou une suite. */
@Composable
fun BandeauAnnuler(modele: MailsViewModel) {
    val etat = remember { SnackbarHostState() }
    val annonce = modele.annulation
    val texte = annonce?.let { stringResource(it.message, it.nom) }
    val bouton = annonce?.bouton?.let { stringResource(it) }
    LaunchedEffect(annonce) {
        if (annonce != null && texte != null) {
            if (etat.showSnackbar(texte, bouton, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) annonce.defaire()
            modele.bandeauVu(annonce)
        }
    }
    Bandeau(etat)
}
