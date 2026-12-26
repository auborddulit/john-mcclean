package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.MessagingException
import jakarta.mail.Store
import jakarta.mail.StoreClosedException
import jakarta.mail.UIDFolder
import jakarta.mail.search.HeaderTerm
import org.eclipse.angus.mail.imap.AppendUID
import org.eclipse.angus.mail.imap.IMAPFolder
import org.eclipse.angus.mail.imap.IMAPStore

/** Un mail à déplacer. [messageId], écrit dans le mail, permet de le retrouver même si le serveur l'a renuméroté. */
data class ADeplacer(val uid: Long?, val messageId: String)

/** Des mails à déplacer d'un dossier à un autre. [validite] est la numérotation du dossier de départ. */
data class Ordre(val de: String, val validite: Long, val vers: String, val mails: List<ADeplacer>)

/** Ce qu'est devenu un mail. */
sealed interface Issue {
    /** Il est arrivé. [uid] est null si le serveur ne dit pas son nouveau numéro et qu'on ne l'a pas retrouvé. */
    data class Arrive(val uid: Long?, val validite: Long, val messageId: String) : Issue

    /** Il n'est ni au départ, ni à l'arrivée : l'utilisateur l'a rangé ou supprimé lui-même. */
    data object Absent : Issue
}

enum class PanneRangement { DOSSIER_INTROUVABLE, REFUSE }

/** Ce qu'un rangement laisse à dire. Les deux sont vides si tout s'est bien passé. */
data class BilanRangement(val panne: PanneRangement? = null, val connexion: ResultatConnexion? = null)

/** Un dossier de la boîte : son nom pour le serveur, et celui à montrer. */
data class Dossier(val chemin: String, val nom: String)

/** Les dossiers où ranger, ou la raison de l'échec. */
sealed interface Dossiers {
    data class Lus(val dossiers: List<Dossier>) : Dossiers
    data class Rates(val raison: ResultatConnexion) : Dossiers
}

/**
 * Déplace des mails, un par un. Un mail n'est jamais effacé sans qu'une copie vérifiée soit à l'arrivée,
 * et jamais avec un nettoyage général, qui emporterait les mails que d'autres ont marqués « supprimés ».
 */
internal class Rangement(private val boite: Store) {

    /** [continuer] est demandé avant chaque mail, et [fait] prévient aussitôt après, pour ne rien oublier si tout s'arrête. */
    fun deplacer(ordre: Ordre, continuer: (ADeplacer) -> Boolean, fait: (ADeplacer, Issue) -> Unit): PanneRangement? {
        val arrivee = boite.getFolder(ordre.vers) as IMAPFolder
        if (!arrivee.exists()) return PanneRangement.DOSSIER_INTROUVABLE
        val depart = boite.getFolder(ordre.de) as IMAPFolder
        if (!depart.exists()) {
            ordre.mails.filter(continuer).forEach { fait(it, dejaArrive(arrivee, it.messageId) ?: Issue.Absent) }
            return null
        }
        var panne: PanneRangement? = null
        siRefuse({ panne = PanneRangement.REFUSE }) {
            depart.open(Folder.READ_WRITE)
            val memes = depart.uidValidity == ordre.validite
            ordre.mails.forEach { mail ->
                if (!continuer(mail)) return@forEach
                // Un mail refusé reste en place et n'empêche pas de ranger les autres.
                siRefuse({ panne = PanneRangement.REFUSE }) {
                    val message = trouver(depart, mail, memes)
                    fait(mail, if (message == null) dejaArrive(arrivee, mail.messageId) ?: Issue.Absent else deplacer(depart, message, arrivee))
                }
            }
            // « false » : pas de nettoyage général en refermant (règle 2).
            depart.close(false)
        }
        return panne
    }

    /** Un refus du serveur donne [sinon] ; une connexion perdue arrête tout. */
    private fun <T> siRefuse(sinon: () -> T, travail: () -> T): T = try {
        travail()
    } catch (e: MessagingException) {
        if (e is FolderClosedException || e is StoreClosedException || !boite.isConnected) throw FolderClosedException(null, "connexion perdue", e)
        sinon()
    }

    private fun trouver(depart: IMAPFolder, mail: ADeplacer, memes: Boolean): Message? {
        val parNumero = if (memes && mail.uid != null) depart.getMessageByUID(mail.uid) else null
        if (parNumero != null) {
            depart.details(listOf(parNumero))
            // Le numéro suffit, mais si le mail a un identifiant, il doit être le même.
            if (parNumero.visible() && (mail.messageId.isEmpty() || parNumero.identifiant() == mail.messageId)) return parNumero
        }
        return if (memes && mail.uid != null) null else chercher(depart, mail.messageId)
    }

    private fun deplacer(depart: IMAPFolder, message: Message, arrivee: IMAPFolder): Issue {
        val serveur = boite as IMAPStore
        val donneLesNumeros = serveur.hasCapability("UIDPLUS")
        val identifiant = message.identifiant()
        val taille = message.size
        val suivant = arrivee.uidNext
        if (serveur.hasCapability("MOVE")) {
            val numero = if (donneLesNumeros) depart.moveUIDMessages(arrayOf(message), arrivee).premier()
            else { depart.moveMessages(arrayOf(message), arrivee); null }
            // Le mail est parti : ne pas retrouver son numéro n'est plus une erreur.
            return numero?.let { Issue.Arrive(it.uid, it.uidvalidity, identifiant) } ?: siRefuse({ null }) {
                arrivee.lire { nouveau(it, suivant, identifiant, taille)?.let { m -> Issue.Arrive(it.getUID(m), it.uidValidity, identifiant) } }
            } ?: Issue.Arrive(null, 0, identifiant)
        }
        val numero = if (donneLesNumeros) depart.copyUIDMessages(arrayOf(message), arrivee).premier()
        else { depart.copyMessages(arrayOf(message), arrivee); null }
        // Une copie laissée par une coupure ferait un doublon, sans gravité : on ne se fie qu'à celle qu'on vient de faire.
        val copie = arrivee.lire { a ->
            val m = if (numero != null) a.getMessageByUID(numero.uid)?.also { a.details(listOf(it)) }?.takeIf { it.correspond(identifiant, taille) }
            else nouveau(a, suivant, identifiant, taille)
            m?.let { Issue.Arrive(a.getUID(it), a.uidValidity, identifiant) }
        } ?: throw MessagingException("copie introuvable") // l'original reste en place
        message.setFlag(Flags.Flag.DELETED, true)
        // Sans UIDPLUS, l'original reste caché avec sa marque, comme avec d'autres messageries.
        if (donneLesNumeros) depart.expunge(arrayOf(message))
        return copie
    }

    private fun dejaArrive(arrivee: IMAPFolder, identifiant: String): Issue? =
        if (identifiant.isEmpty()) null
        else arrivee.lire { a -> chercher(a, identifiant)?.let { Issue.Arrive(a.getUID(it), a.uidValidity, identifiant) } }

    private fun Array<AppendUID?>?.premier() = this?.firstOrNull()

    /** Le mail qui vient d'arriver : son numéro n'est pas plus petit que [suivant]. */
    private fun nouveau(dossier: IMAPFolder, suivant: Long, identifiant: String, taille: Int): Message? {
        // Ni numéro annoncé, ni identifiant : un autre mail de même taille ferait illusion.
        if (suivant <= 0 && identifiant.isEmpty()) return null
        val arrives = dossier.getMessagesByUID(maxOf(1, suivant), UIDFolder.LASTUID).filterNotNull().filter { !it.isExpunged && dossier.getUID(it) >= suivant }
        dossier.details(arrives)
        return arrives.lastOrNull { it.correspond(identifiant, taille) }
    }

    /** Le serveur cherche un morceau de texte ; on vérifie ensuite. */
    private fun chercher(dossier: IMAPFolder, identifiant: String): Message? {
        if (identifiant.isEmpty() || identifiant.any { it !in ' '..'~' }) return null
        val trouves = dossier.search(HeaderTerm(IDENTIFIANT, identifiant)).toList()
        dossier.details(trouves)
        return trouves.lastOrNull { it.visible() && it.identifiant() == identifiant }
    }

    private fun Folder.details(messages: List<Message>) {
        if (messages.isEmpty()) return
        fetch(
            messages.toTypedArray(),
            FetchProfile().apply { add(IDENTIFIANT); add(FetchProfile.Item.SIZE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID) },
        )
    }

    private fun Message.visible() = !isExpunged && !isSet(Flags.Flag.DELETED)
    private fun Message.correspond(identifiant: String, taille: Int) = visible() && size == taille && identifiant() == identifiant
    private fun Message.identifiant() = EnTetes.identifiant(getHeader(IDENTIFIANT)?.firstOrNull())

    private fun <T> IMAPFolder.lire(travail: (IMAPFolder) -> T): T {
        open(Folder.READ_ONLY)
        return try { travail(this) } finally { if (isOpen) close(false) }
    }

    companion object {
        const val IDENTIFIANT = "Message-ID"

        /** Les dossiers où ranger des mails : ni la réception, ni ceux qui ont déjà un rôle ou se vident tout seuls. */
        fun dossiers(boite: Store): List<Dossier> {
            val tous = boite.defaultFolder.list("*").toList()
            val exclus = tous.filter { d ->
                val roles = (d as? IMAPFolder)?.attributes.orEmpty().map { it.lowercase() }
                roles.any { it in ROLES } || d.name.lowercase() in NOMS
            }.map { it.fullName }
            return tous.filter { d ->
                d.type and Folder.HOLDS_MESSAGES != 0 && !d.fullName.equals("INBOX", ignoreCase = true) &&
                    exclus.none { d.fullName == it || d.fullName.startsWith(it + d.separator) }
            }.map { d -> Dossier(d.fullName, nomLisible(d.fullName, d.separator)) }.sortedBy { it.nom.lowercase() }
        }

        /** Certains serveurs rangent tout sous la réception : « INBOX.Pub.2025 » se lit « Pub/2025 ». */
        private fun nomLisible(chemin: String, separateur: Char) =
            (if (chemin.startsWith("INBOX$separateur", ignoreCase = true)) chemin.drop(6) else chemin).replace(separateur, '/')

        private val ROLES = setOf("\\trash", "\\junk", "\\sent", "\\drafts", "\\all", "\\flagged")
        private val NOMS = Envoyes.NOMS + setOf(
            "trash", "deleted", "deleted items", "deleted messages", "bin", "corbeille", "éléments supprimés", "messages supprimés",
            "junk", "junk e-mail", "junk email", "spam", "bulk mail", "indésirables", "courrier indésirable", "pourriel",
            "drafts", "draft", "brouillons", "outbox", "boîte d'envoi",
        )
    }
}
