package io.github.auborddulit.johnmcclean.tri

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import io.github.auborddulit.johnmcclean.MailsViewModel
import io.github.auborddulit.johnmcclean.mail.ADeplacer
import io.github.auborddulit.johnmcclean.mail.BilanRangement
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.Demande
import io.github.auborddulit.johnmcclean.mail.Dossier
import io.github.auborddulit.johnmcclean.mail.Dossiers
import io.github.auborddulit.johnmcclean.mail.Issue
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.Mail
import io.github.auborddulit.johnmcclean.mail.Ordre
import io.github.auborddulit.johnmcclean.mail.Releve
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import org.robolectric.RuntimeEnvironment

/** Une fausse boîte et une fausse IA, pour essayer le tri. Toutes les données sont inventées. */
class Essais {
    val app: Application = RuntimeEnvironment.getApplication()
    val coffre = CoffreFort(app) { SecretKeySpec(ByteArray(32), "AES") }
    val reglages = ReglagesTri(app)
    val base = Room.inMemoryDatabaseBuilder(app, Base::class.java).allowMainThreadQueries().build()
    val stock = Stock(base.acces(), coffre)

    var heure = System.currentTimeMillis()
    val demandes = mutableListOf<Demande>()
    val envoyes = mutableListOf<MailPourIa>()
    val systemes = mutableListOf<String>()
    var pendantIa: () -> Unit = {}
    var lecture: (Demande) -> Lecture = { releve() }
    val ordres = mutableListOf<Ordre>()
    var numero = 500L
    var pendantRangement: () -> Unit = {}
    /** Ce que devient chaque mail déplacé, ou null si le serveur n'a pas répondu. */
    var issue: (ADeplacer) -> Issue? = { Issue.Arrive(numero++, 1, it.messageId) }
    var bilanRangement = BilanRangement()
    var dossiers: Dossiers = Dossiers.Lus(listOf(PUB))
    var ia: (MailPourIa) -> ReponseIa = { DEMARCHAGE }

    val trieur = Trieur(
        app, stock, coffre, reglages, { _, d -> demandes += d; lecture(d) },
        { _, ordre, continuer, fait -> ordres += ordre; pendantRangement(); ordre.mails.filter(continuer).forEach { m -> issue(m)?.let { fait(m, it) } }; bilanRangement }, { dossiers },
        { _, _, systeme, mail -> envoyes += mail; systemes += systeme; pendantIa(); ia(mail) }, { heure },
    )

    private val ecrans = ViewModelStore()

    /** Le modèle de l'accueil, branché sur cette fausse boîte. */
    fun modele() = MailsViewModel(app, stock, reglages, trieur, Dispatchers.Unconfined, { heure })
        .also { ecrans.put("${System.identityHashCode(it)}", it) }

    /** À la fin de chaque essai : un écran resté ouvert écouterait encore les passages de l'essai suivant. */
    fun fermer() { ecrans.clear(); base.close() }

    fun connecter(serveur: String = "imap.exemple.fr") =
        coffre.ecrire(CoffreFort.COMPTE, Compte("contact@exemple.fr", "contact", serveur, 993, "x").versTexte())

    fun activerIa() { coffre.ecrire(CoffreFort.CLE_API, "cle-inventee"); reglages.accord = true }

    fun releve(vararg mails: Mail, liens: Map<String, Lien> = emptyMap(), disparus: Set<Long> = emptySet(), validite: Long = 1) =
        Lecture.Reussie(
            Releve(validite, mails.maxOfOrNull { it.uid } ?: reglages.dernierUid, mails.toList(), disparus,
                mails.associate { it.adresse to (liens[it.adresse] ?: Lien.AUCUN) }),
        )

    fun mail(uid: Long, adresse: String, texte: String = "Bonjour") =
        Mail(uid, adresse.substringBefore('@'), adresse, "Mail $uid", heure, texte, "<$uid@essai.example>")

    /** L'utilisateur a choisi son dossier et coupé le mode test. */
    fun couperModeTest() { reglages.choisirDossier(PUB); reglages.modeTest = false }

    fun trie(uid: Long) = stock.mails().single { it.uid == uid }

    companion object {
        val PUB = Dossier("INBOX.Pub", "Pub")
        val DEMARCHAGE = ReponseIa.Classe(Categorie.DEMARCHAGE, 0.95, "Offre commerciale non demandée")
    }
}
