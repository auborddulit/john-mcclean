package io.github.auborddulit.johnmcclean

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.EnTeteSecondaire

/** Les mails gardés ou écartés, pour corriger une erreur. Maquette : 07-etape-4-a-*.png. */
@Composable
fun EcranMails(modele: MailsViewModel, groupe: Groupe, onRetour: () -> Unit) {
    var options by remember { mutableStateOf<MailTrie?>(null) }
    val mails = modele.mails.orEmpty().filter { it.groupe == groupe }
    val gardes = groupe == Groupe.GARDE
    Scaffold(snackbarHost = { BandeauAnnuler(modele) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(if (gardes) R.string.gardes else R.string.ecartes), onRetour)
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    val aide = when {
                        mails.isEmpty() -> R.string.aucun_mail_ici
                        gardes -> R.string.gardes_aide
                        else -> R.string.ecartes_aide
                    }
                    Aide(stringResource(aide), Modifier.padding(horizontal = 10.dp))
                }
                items(mails, key = { it.uid }) { mail -> CarteMail(mail, modele.rangement.seuil, { modele.donnerAvis(mail, it) }) { options = mail } }
            }
        }
    }
    options?.let { mail -> OptionsDuMail(modele, mail) { options = null } }
}
