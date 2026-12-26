package io.github.auborddulit.johnmcclean.tri

import android.content.Context
import io.github.auborddulit.johnmcclean.R
import io.github.auborddulit.johnmcclean.mail.ADeplacer
import io.github.auborddulit.johnmcclean.mail.BilanRangement
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.ConnexionImap
import io.github.auborddulit.johnmcclean.mail.Demande
import io.github.auborddulit.johnmcclean.mail.Dossiers
import io.github.auborddulit.johnmcclean.mail.Issue
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.Ordre
import io.github.auborddulit.johnmcclean.mail.PanneRangement
import io.github.auborddulit.johnmcclean.mail.Releve
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.mail.TexteDuMail
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Où en est le passage, pour l'écran. */
sealed interface Etape {
    data object Lecture : Etape
    data class Tri(val fait: Int, val total: Int) : Etape
}

/** Ce qu'un passage laisse à dire. Tout est vide si tout s'est bien passé. */
data class Bilan(
    val connexion: ResultatConnexion? = null,
    val ia: PanneIa? = null,
    val rangement: PanneRangement? = null,
    val dossiersPossibles: List<String> = emptyList(),
) {
    /** Un échec qui fait espacer les passages. La limite du jour et un mail refusé tout seul n'en sont pas. */
    val enPanne get() = connexion != null || (ia != null && ia != PanneIa.LIMITE_DU_JOUR && ia != PanneIa.DEMANDE_REFUSEE)
}

/** Ce que donne « Annuler ». */
enum class Retour { REMIS, INTROUVABLE, SANS_CONNEXION, REFUSE }

/**
 * Un passage : relever les nouveaux mails, trier ceux qui ne le sont pas encore, puis, hors mode test, ranger
 * les démarchages. Ordre de décision : les listes, les expéditeurs connus, puis l'IA.
 */
class Trieur(
    private val contexte: Context,
    val stock: Stock,
    private val coffre: CoffreFort,
    private val reglages: ReglagesTri,
    private val relever: (Compte, Demande) -> Lecture = ConnexionImap()::relever,
    private val deplacer: (Compte, Ordre, (ADeplacer) -> Boolean, (ADeplacer, Issue) -> Unit) -> BilanRangement = ConnexionImap()::deplacer,
    private val lister: (Compte) -> Dossiers = ConnexionImap()::dossiers,
    private val classer: (String, Modele, String, MailPourIa) -> ReponseIa = ClientClaude()::classer,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    /** Si la boîte n'est plus la même, oublie les mails de l'ancienne. Les listes d'expéditeurs restent. */
    fun verifierBoite() {
        val boite = boite(coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte))
        if (boite != reglages.boite || stock.illisible()) {
            stock.toutVider()
            reglages.changerDeBoite(boite)
        }
    }

    private fun boite(compte: Compte?): Int = compte?.let { "${it.identifiant}|${it.serveur}".hashCode() } ?: 0

    /** [automatique] : personne n'attend devant l'écran. Un mail refusé par Claude n'est alors représenté qu'une fois par jour. */
    suspend fun passer(automatique: Boolean = false, etape: (Etape) -> Unit): Bilan = UN_SEUL.withLock {
        val debut = coffre.empreinte(CoffreFort.COMPTE)
        val compte = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte) ?: return@withLock Bilan()
        etape(Etape.Lecture)
        verifierBoite()
        val connus = stock.mails()
        val lecture = relever(
            compte,
            Demande(
                uidValidite = reglages.uidValidite, dernierUid = reglages.dernierUid,
                suivis = connus.filterNot { it.parti }.map { it.uid }.toSet(),
                sansLien = connus.filter { it.categorie == null && it.lien == null }.map { it.adresse }.toSet(),
                dossierEnvoyes = reglages.dossierEnvoyes,
            ),
        )
        // La boîte a pu changer pendant la lecture : ne rien écrire de l'ancienne.
        currentCoroutineContext().ensureActive()
        val bilan = when (lecture) {
            is Lecture.Ratee -> Bilan(connexion = lecture.raison)
            is Lecture.Reussie -> {
                ranger(lecture.releve)
                val changee = { boiteChangee(compte, debut) }
                val panne = if (changee()) null else trier(automatique, changee, etape)
                val rangement = if (changee()) BilanRangement() else rangerEnAttente(compte, debut)
                Bilan(rangement.connexion, panne, rangement.panne, lecture.releve.dossiersPossibles)
            }
        }
        reglages.noterBilan(bilan, maintenant())
        // Après avoir tout écrit : si le compte change plus tard, c'est l'écran Compte qui effacera.
        if (boiteChangee(compte, debut)) {
            stock.toutVider()
            reglages.changerDeBoite(boite(coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)))
            return@withLock Bilan()
        }
        TERMINES.tryEmit(Unit)
        bilan
    }

    /** Vrai si l'utilisateur a changé ou oublié son compte pendant un passage automatique, que rien n'arrête. */
    private fun boiteChangee(compte: Compte, debut: String?): Boolean {
        val actuelle = coffre.empreinte(CoffreFort.COMPTE)
        if (actuelle == debut) return false
        if (actuelle == null) return true
        val nouveau = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte) ?: return false // coffre muet : ne rien effacer
        return boite(nouveau) != boite(compte)
    }

    private fun ranger(r: Releve) {
        // Le serveur a renuméroté ses mails : les anciens numéros ne veulent plus rien dire.
        val anciens = if (reglages.uidValidite == r.uidValidite) emptyMap() else {
            stock.mails().filter { it.messageId.isNotEmpty() }.associateBy { it.messageId }.also { stock.vider() }
        }
        // Un mail en attente a pu être déplacé juste avant une coupure : c'est le rangement qui dira où il est.
        val (juges, autres) = stock.mails().filter { it.uid in r.disparus && !it.aRanger }.partition { it.avis != null }
        stock.effacer(autres.map { it.uid })
        juges.forEach { mail -> stock.modifier(mail.uid) { it.copy(parti = true) } }
        val connus = stock.mails().map { it.uid }.toSet()
        val deplaces = stock.deplacements().asReversed().filter { it.mail.messageId.isNotEmpty() }.associateBy { it.mail.messageId }
        val nouveaux = r.mails.filter { it.uid !in connus }.map { mail ->
            // Déplacé par l'app, et pourtant de retour : l'utilisateur l'a remis lui-même. On n'y touche plus.
            deplaces[mail.messageId]?.mail?.copy(uid = mail.uid, avis = Avis.GARDER)
                ?: anciens[mail.messageId]?.copy(uid = mail.uid, parti = false, aRanger = false)
                ?: MailTrie(mail.uid, mail.nom, mail.adresse, mail.objet, mail.recu, mail.texte, r.liens[mail.adresse], messageId = mail.messageId)
        }
        val ranges = stock.ecrire(nouveaux)
        if (!ranges) return // ils seront relevés de nouveau au prochain passage
        stock.mails().filter { it.categorie == null && it.lien == null }.forEach { m ->
            r.liens[m.adresse]?.let { lien -> stock.modifier(m.uid) { it.copy(lien = lien) } }
        }
        nouveaux.mapNotNull { deplaces[it.messageId] }.filterNot { it.remis }.forEach { stock.noterRetour(it.id, null, garderTrace = true) }
        stock.oublierDeplacementsAvant(maintenant() - TROIS_MOIS)
        stock.effacer(stock.mails().drop(GARDES_AU_PLUS).filter { it.avis == null && !it.aRanger }.map { it.uid })
        reglages.noterPassage(r.uidValidite, r.dernierUid, maintenant())
    }

    private suspend fun trier(automatique: Boolean, boiteChangee: () -> Boolean, etape: (Etape) -> Unit): PanneIa? {
        val listes = stock.listes()
        val restants = stock.mails().filter { it.groupe == Groupe.PAS_TRIE && !it.parti }.filterNot { mail ->
            val decision = sansIa(mail, listes)
            if (decision != null) stock.modifier(mail.uid) { if (it.categorie == null) aDeplacer(decision(it)) else it }
            decision != null
        }.filter { it.lien != null }
        val cle = coffre.lire(CoffreFort.CLE_API)
        if (cle == null || restants.isEmpty()) return null

        val systeme = Consignes.assembler(consignes(contexte, coffre), contexte.getString(R.string.langue_de_la_raison))
        var panne: PanneIa? = null
        restants.forEachIndexed { i, mail ->
            etape(Etape.Tri(i + 1, restants.size))
            currentCoroutineContext().ensureActive()
            // L'accord peut être retiré, ou le mail rangé par une liste, pendant le tri.
            if (!reglages.accord || boiteChangee()) return panne
            if (automatique && maintenant() - mail.refuseLe in 0 until UN_JOUR) {
                panne = PanneIa.DEMANDE_REFUSEE
                return@forEachIndexed
            }
            if (stock.listes().garder(mail.adresse) != null) return@forEachIndexed
            if (!reglages.compterUnAppel(Instant.ofEpochMilli(maintenant()).atZone(ZoneId.systemDefault()).toLocalDate())) {
                return PanneIa.LIMITE_DU_JOUR
            }
            val reponse = classer(cle, reglages.modele, systeme, pourIa(mail))
            currentCoroutineContext().ensureActive()
            when (reponse) {
                is ReponseIa.Classe -> decider(mail, reponse.categorie, reponse.score, reponse.raison)
                ReponseIa.Invalide -> decider(mail, Categorie.A_VERIFIER, 0.0, contexte.getString(R.string.raison_ia_invalide))
                is ReponseIa.Echec -> {
                    panne = reponse.panne
                    // Un seul mail refusé ne doit pas bloquer les suivants ; une vraie panne arrête tout.
                    if (reponse.panne != PanneIa.DEMANDE_REFUSEE) return panne
                    stock.modifier(mail.uid) { it.copy(refuseLe = maintenant()) }
                }
            }
        }
        return panne
    }

    private fun decider(mail: MailTrie, categorie: Categorie, score: Double, raison: String) = stock.modifier(mail.uid) {
        if (it.categorie != null || it.avis != null) it
        else it.copy(categorie = categorie, score = score, raison = raison, origine = Origine.IA).allege().let(::aDeplacer)
    }

    /** Hors mode test, un démarchage sûr part dans le dossier de rangement à la fin du passage. */
    fun aDeplacer(mail: MailTrie): MailTrie =
        if (!reglages.modeTest && mail.avis == null && mail.affichee(reglages.seuil) == Categorie.DEMARCHAGE) mail.copy(aRanger = true) else mail

    /** Range tout de suite les mails en attente, sans relever les nouveaux. */
    suspend fun rangerEnAttente(): BilanRangement = avecMaBoite(BilanRangement()) { compte, debut ->
        rangerEnAttente(compte, debut).also { if (it.connexion == null) reglages.noterRangement(it.panne) }
    }

    private suspend fun rangerEnAttente(compte: Compte, debut: String?): BilanRangement {
        val dossier = reglages.dossier?.chemin ?: return BilanRangement()
        val validite = reglages.uidValidite ?: return BilanRangement()
        val mails = stock.mails().filter { it.groupe == Groupe.EN_ATTENTE }.associateBy { ADeplacer(it.uid, it.messageId) }
        if (reglages.modeTest || mails.isEmpty()) return BilanRangement()
        val tache = currentCoroutineContext()[Job]
        return deplacer(
            compte, Ordre(RECEPTION, validite, dossier, mails.keys.toList()),
            // L'utilisateur a pu changer d'avis, ou remettre le mode test, depuis le mail précédent.
            { m -> tache?.isActive != false && !reglages.modeTest && !boiteChangee(compte, debut) && stock.mail(m.uid!!)?.groupe == Groupe.EN_ATTENTE },
        ) { m, issue ->
            when (issue) {
                is Issue.Arrive -> stock.noterDeplacement(m.uid!!, maintenant(), dossier, issue)
                Issue.Absent -> if (stock.mail(m.uid!!)?.avis == null) stock.effacer(listOf(m.uid)) else stock.modifier(m.uid) { it.copy(parti = true, aRanger = false) }
            }
        }
    }

    /**
     * Remet un mail déplacé dans la boîte de réception. [etat] dit ce qu'il devient dans la liste. Permis même en
     * mode test : chaque déplacement doit pouvoir s'annuler.
     */
    suspend fun remettre(id: Long, garderTrace: Boolean = true, etat: (MailTrie) -> MailTrie = { it.copy(avis = Avis.GARDER) }): Retour =
        avecMaBoite(Retour.INTROUVABLE) { compte, _ ->
            val d = stock.deplacement(id)?.takeUnless { it.remis } ?: return@avecMaBoite Retour.INTROUVABLE
            var issue: Issue? = null
            val bilan = deplacer(compte, Ordre(d.dossier, d.validite, RECEPTION, listOf(ADeplacer(d.uid, d.mail.messageId))), { true }) { _, i -> issue = i }
            when (val i = issue) {
                is Issue.Arrive -> {
                    // Sans son nouveau numéro, le prochain passage le reconnaîtra à son identifiant.
                    val uid = i.uid?.takeIf { i.validite == reglages.uidValidite }
                    stock.noterRetour(id, uid?.let { etat(d.mail).copy(uid = it, aRanger = false, parti = false) }, garderTrace || uid == null)
                    Retour.REMIS
                }
                Issue.Absent -> Retour.INTROUVABLE
                null -> if (bilan.connexion != null) Retour.SANS_CONNEXION else Retour.REFUSE
            }
        }

    /** Remet ces mails dans l'état donné, en les ramenant dans la boîte de réception s'ils ont été déplacés entre-temps. */
    suspend fun defaire(avant: List<MailTrie>): Retour {
        avant.forEach { m -> stock.modifier(m.uid) { m } }
        // Un rangement en cours a pu partir avec l'un d'eux : attendre qu'il finisse avant de regarder.
        UN_SEUL.withLock { }
        val deplaces = stock.deplacements().filterNot { it.remis }
        val retours = avant.mapNotNull { m ->
            deplaces.firstOrNull { it.mail.uid == m.uid && it.mail.recu == m.recu }?.let { d -> remettre(d.id, garderTrace = false) { m } }
        }
        return retours.firstOrNull { it != Retour.REMIS } ?: Retour.REMIS
    }

    /** L'utilisateur coupe le mode test. [ranger] : les démarchages qu'il a déjà vus, s'il veut les ranger aussi. */
    fun couperModeTest(ranger: List<MailTrie>) {
        reglages.modeTest = false
        ranger.forEach { mail -> stock.modifier(mail.uid) { if (it.avis == Avis.GARDER) it else it.copy(aRanger = true, annonce = true) } }
    }

    /** Plus rien ne part : ce qui attendait redevient une simple proposition. */
    fun remettreModeTest() {
        reglages.modeTest = true
        stock.mails().filter { it.aRanger }.forEach { mail -> stock.modifier(mail.uid) { it.copy(aRanger = false) } }
    }

    fun dossiers(): Dossiers? = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)?.let(lister)

    /** Attend la fin du passage en cours, vérifie que la boîte est toujours la même, puis travaille. */
    private suspend fun <T> avecMaBoite(sinon: T, travail: suspend (Compte, String?) -> T): T = UN_SEUL.withLock {
        val debut = coffre.empreinte(CoffreFort.COMPTE)
        val compte = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte) ?: return@withLock sinon
        verifierBoite()
        travail(compte, debut)
    }

    companion object {
        /** Un seul passage à la fois, dans toute l'app. */
        private val UN_SEUL = Mutex()
        private val TERMINES = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        /** Prévient l'écran ouvert qu'un passage, peut-être automatique, vient de finir. */
        val termines: SharedFlow<Unit> = TERMINES
        private const val RECEPTION = "INBOX"
        private const val TROIS_MOIS = 90 * 24 * 3_600_000L
        private const val UN_JOUR = 24 * 3_600_000L
        private const val GARDES_AU_PLUS = 500
        private const val EXTRAIT = 300

        /** Les consignes de l'utilisateur, ou la version neutre fournie. */
        fun consignes(contexte: Context, coffre: CoffreFort): String =
            coffre.lire(CoffreFort.CONSIGNES) ?: contexte.getString(R.string.consignes_depart)

        fun pourIa(m: MailTrie) = MailPourIa(
            expediteur = when {
                m.nom.isEmpty() || m.nom == m.adresse -> m.adresse
                m.adresse.isEmpty() -> m.nom
                else -> "${m.nom} (${m.adresse})"
            },
            objet = m.objet, texte = m.texte, lien = m.lien ?: Lien.AUCUN,
        )

        /** La décision des listes ou de l'historique d'envoi, ou null s'il faut demander à l'IA. */
        fun sansIa(mail: MailTrie, listes: Listes): ((MailTrie) -> MailTrie)? = when {
            listes.garder(mail.adresse) == true -> { m -> m.copy(categorie = Categorie.NORMAL, origine = Origine.TOUJOURS_GARDER).allege() }
            listes.garder(mail.adresse) == false -> { m -> m.copy(categorie = Categorie.DEMARCHAGE, origine = Origine.TOUJOURS_ECARTER).allege() }
            mail.lien == Lien.ECRIT -> { m -> m.copy(categorie = Categorie.NORMAL, origine = Origine.CONNU).allege() }
            else -> null
        }

        /** Une fois trié, l'app ne garde que les deux premières lignes du texte. */
        private fun MailTrie.allege() = copy(texte = TexteDuMail.couper(texte, EXTRAIT))
    }
}
