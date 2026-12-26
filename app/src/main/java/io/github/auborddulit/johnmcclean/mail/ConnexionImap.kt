package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.AuthenticationFailedException
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.MessageRemovedException
import jakarta.mail.MessagingException
import jakarta.mail.Session
import jakarta.mail.Store
import jakarta.mail.StoreClosedException
import jakarta.mail.UIDFolder
import jakarta.mail.internet.MailDateFormat
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.text.ParseException
import java.util.Properties
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import org.eclipse.angus.mail.imap.IMAPFolder

/** Ce que donne un essai de connexion. Chaque cas a son message à l'écran. */
enum class ResultatConnexion {
    REUSSIE,
    IDENTIFIANTS_REFUSES,
    SERVEUR_INTROUVABLE,
    SERVEUR_MUET,
    CERTIFICAT_REFUSE,
    CHIFFREMENT_IMPOSSIBLE,
    AUTRE_ERREUR,
}

/** Le résultat d'un passage : ce qui a été relevé, ou la raison de l'échec. */
sealed interface Lecture {
    data class Reussie(val releve: Releve) : Lecture
    data class Ratee(val raison: ResultatConnexion) : Lecture
}

/**
 * La connexion à la boîte mail : IMAP, toujours chiffrée avant l'envoi du mot de passe, certificat
 * vérifié. Il n'existe aucun chemin sans chiffrement, et aucun code d'envoi de mail dans l'app.
 *
 * Les deux paramètres ne servent qu'aux essais ; l'app garde les vérifications du téléphone.
 */
class ConnexionImap(
    private val fabrique: SSLSocketFactory? = null,
    private val verificateurDeNom: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
) {
    /** Se connecte, ouvre la boîte de réception en lecture seule, puis referme. Ne modifie rien. */
    fun tester(compte: Compte): ResultatConnexion =
        avecBoite(compte, { boite -> boite.dossier("INBOX") { ResultatConnexion.REUSSIE } }, { it })

    /**
     * Relève les nouveaux mails, sans en marquer aucun comme lu. La première fois, les [PREMIERS]
     * derniers. S'il n'y a rien de nouveau, la connexion se referme aussitôt.
     */
    fun relever(compte: Compte, demande: Demande): Lecture =
        avecBoite(compte, { Lecture.Reussie(relever(it, demande)) }, { Lecture.Ratee(it) })

    /**
     * Déplace des mails : le seul endroit de l'app qui modifie la boîte. [continuer] est demandé avant chaque
     * mail, et [fait] prévient aussitôt après.
     */
    fun deplacer(compte: Compte, ordre: Ordre, continuer: (ADeplacer) -> Boolean, fait: (ADeplacer, Issue) -> Unit): BilanRangement =
        avecBoite(compte, { BilanRangement(panne = Rangement(it).deplacer(ordre, continuer, fait)) }, { BilanRangement(connexion = it) })

    /** Les dossiers où ranger les démarchages. */
    fun dossiers(compte: Compte): Dossiers = avecBoite(compte, { Dossiers.Lus(Rangement.dossiers(it)) }, { Dossiers.Rates(it) })

    private fun relever(boite: Store, demande: Demande): Releve {
        val releve = boite.dossier("INBOX") { reception ->
            val uids = reception as UIDFolder
            val connue = demande.uidValidite == uids.uidValidity
            val (messages, dernierUid) = if (connue) nouveaux(reception, demande.dernierUid) else derniers(reception)
            val mails = lireTout(reception, messages)
            val disparus = if (connue && demande.suivis.isNotEmpty()) {
                val suivis = demande.suivis.toLongArray()
                val presents = visibles(reception, uids.getMessagesByUID(suivis).filterNotNull()).map(uids::getUID).toSet()
                demande.suivis - presents
            } else {
                emptySet()
            }
            Releve(
                uidValidite = uids.uidValidity,
                dernierUid = dernierUid,
                mails = mails, disparus = disparus,
            )
        }
        val adresses = releve.mails.map { it.adresse } + demande.sansLien
        return if (adresses.isEmpty()) releve else Envoyes(boite, demande.dossierEnvoyes).completer(releve, adresses.toSet())
    }

    private fun <T> avecBoite(compte: Compte, travail: (Store) -> T, echec: (ResultatConnexion) -> T): T {
        var nomRefuse = false
        var chiffree = false
        // Appelé dès que la liaison est chiffrée, et avant l'envoi du mot de passe.
        val verificateur = HostnameVerifier { nom, session ->
            chiffree = true
            verificateurDeNom.verify(nom, session).also { if (!it) nomRefuse = true }
        }
        return try {
            Session.getInstance(proprietes(compte.securite, verificateur)).getStore(protocole(compte.securite)).use { boite ->
                boite.connect(compte.serveur, compte.port, compte.identifiant, compte.motDePasse)
                travail(boite)
            }
        } catch (e: MessagingException) {
            val raison = if (nomRefuse) ResultatConnexion.CERTIFICAT_REFUSE else traduire(e)
            // Un serveur qui refuse de chiffrer répond comme pour un mauvais mot de passe, qui n'est pourtant pas parti.
            val sansChiffrement = compte.securite == Securite.STARTTLS && !chiffree &&
                (raison == ResultatConnexion.IDENTIFIANTS_REFUSES || raison == ResultatConnexion.AUTRE_ERREUR)
            echec(
                when {
                    sansChiffrement -> ResultatConnexion.CHIFFREMENT_IMPOSSIBLE
                    // Le chiffrement avait réussi : c'est une coupure, survenue ensuite.
                    chiffree && raison == ResultatConnexion.CHIFFREMENT_IMPOSSIBLE -> ResultatConnexion.SERVEUR_MUET
                    else -> raison
                },
            )
        } catch (_: RuntimeException) {
            // Une réponse du serveur que la bibliothèque ne sait pas lire ne doit pas fermer l'app.
            echec(ResultatConnexion.AUTRE_ERREUR)
        }
    }

    /**
     * Sans ceux qui portent la marque « supprimé ». Quand on range ou supprime un mail, Thunderbird et d'autres
     * laissent l'original dans la boîte, avec cette marque, et le cachent jusqu'au prochain nettoyage.
     */
    private fun visibles(reception: Folder, messages: List<Message>): List<Message> {
        val restants = messages.filterNot { it.isExpunged }
        if (restants.isEmpty()) return emptyList()
        reception.fetch(restants.toTypedArray(), FetchProfile().apply { add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID) })
        return restants.filterNot {
            try { it.isExpunged || it.isSet(Flags.Flag.DELETED) } catch (_: MessageRemovedException) { true }
        }
    }

    /** Les [PREMIERS] derniers mails visibles, et le numéro à partir duquel chercher les suivants. */
    private fun derniers(reception: Folder): Pair<List<Message>, Long> {
        val trouves = mutableListOf<Message>()
        var fin = reception.messageCount
        val dernierUid = if (fin == 0) 0L else (reception as UIDFolder).getUID(reception.getMessage(fin))
        while (fin > 0 && trouves.size < PREMIERS) {
            val debut = maxOf(1, fin - PAR_PASSAGE + 1)
            trouves += visibles(reception, reception.getMessages(debut, fin).toList()).asReversed()
            fin = debut - 1
        }
        return trouves.take(PREMIERS) to dernierUid
    }

    /** Les plus anciens d'abord : s'il y en a trop pour un passage, le suivant prend la suite. */
    private fun nouveaux(reception: Folder, dernierUid: Long): Pair<List<Message>, Long> {
        val uids = reception as UIDFolder
        // Le serveur redonne toujours le dernier mail, même déjà connu.
        val arrives = uids.getMessagesByUID(dernierUid + 1, UIDFolder.LASTUID).filterNotNull()
            .filter { !it.isExpunged && uids.getUID(it) > dernierUid }.sortedBy(uids::getUID).take(PAR_PASSAGE)
        val dernier = arrives.lastOrNull()?.let(uids::getUID) ?: dernierUid
        return visibles(reception, arrives) to dernier
    }

    private fun lireTout(reception: Folder, messages: List<Message>): List<Mail> {
        if (messages.isEmpty()) return emptyList()
        val aLire = FetchProfile().apply {
            // Les en-têtes eux-mêmes, et non leur résumé par le serveur (ENVELOPE) : un seul
            // expéditeur mal écrit y ferait échouer toute la lecture.
            add("From")
            add("Subject")
            add("Date")
            add(Rangement.IDENTIFIANT)
            add(IMAPFolder.FetchProfileItem.INTERNALDATE)
            add(FetchProfile.Item.CONTENT_INFO)
            add(UIDFolder.FetchProfileItem.UID)
        }
        reception.fetch(messages.toTypedArray(), aLire)
        return messages.mapNotNull { message ->
            // Un mail effacé entre-temps est sauté.
            try { reception.lire(message) } catch (_: MessageRemovedException) { null }
        }.sortedByDescending { it.uid }
    }

    private fun Folder.lire(message: Message): Mail {
        val (nom, adresse) = EnTetes.expediteur(siLisible(null) { message.getHeader("From")?.firstOrNull() })
        return Mail(
            uid = (this as UIDFolder).getUID(message),
            nom = TexteDuMail.couper(nom, 200),
            adresse = TexteDuMail.couper(adresse, 320),
            objet = TexteDuMail.couper(EnTetes.texte(siLisible(null) { message.getHeader("Subject")?.firstOrNull() }), 300),
            recu = siLisible(null) { message.receivedDate }?.time
                ?: siLisible(null) { MailDateFormat().parse(message.getHeader("Date")?.firstOrNull().orEmpty()) }?.time ?: 0L,
            texte = siLisible("") { TexteDuMail.debut(message, TEXTE) },
            messageId = EnTetes.identifiant(siLisible(null) { message.getHeader(Rangement.IDENTIFIANT)?.firstOrNull() }),
        )
    }

    private fun protocole(securite: Securite) = if (securite == Securite.TLS) "imaps" else "imap"

    private fun proprietes(securite: Securite, verificateur: HostnameVerifier) = Properties().apply {
        val p = "mail.${protocole(securite)}"
        if (securite == Securite.STARTTLS) {
            put("$p.starttls.enable", "true")
            // Sans chiffrement possible, on abandonne avant d'envoyer le mot de passe.
            put("$p.starttls.required", "true")
        }
        put("$p.ssl.checkserveridentity", "true")
        // Angus Mail demande la vérification du nom du serveur sous la forme « LDAPS », qu'Android
        // ne fait pas. Sans cette ligne, un certificat valable d'un AUTRE serveur serait accepté.
        // Elle s'applique avant l'envoi du mot de passe.
        put("$p.ssl.hostnameverifier", verificateur)
        put("$p.ssl.protocols", "TLSv1.2 TLSv1.3")
        fabrique?.let { put("$p.ssl.socketFactory", it) }
        put("$p.peek", "true") // lire sans marquer comme lu
        put("$p.fetchsize", "65536")
        put("mail.mime.allowutf8", "true")
        put("$p.connectiontimeout", DELAI_MS)
        put("$p.timeout", DELAI_MS)
        put("$p.writetimeout", DELAI_MS)
    }

    private fun traduire(e: MessagingException): ResultatConnexion {
        val causes = causes(e)
        return when {
            causes.any { it is AuthenticationFailedException } -> ResultatConnexion.IDENTIFIANTS_REFUSES
            causes.any { it is UnknownHostException } -> ResultatConnexion.SERVEUR_INTROUVABLE
            causes.any { it is CertificateException } -> ResultatConnexion.CERTIFICAT_REFUSE
            causes.any { it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException ||
                it is FolderClosedException || it is StoreClosedException } ->
                ResultatConnexion.SERVEUR_MUET
            causes.any { it is SSLException } -> ResultatConnexion.CHIFFREMENT_IMPOSSIBLE
            else -> ResultatConnexion.AUTRE_ERREUR
        }
    }

    /** Toutes les causes d'une erreur : Angus Mail en range une partie dans « nextException ». */
    private fun causes(e: Throwable): Set<Throwable> {
        val vues = linkedSetOf<Throwable>()
        val file = ArrayDeque(listOf(e))
        while (file.isNotEmpty()) {
            val x = file.removeFirst()
            if (!vues.add(x)) continue
            x.cause?.let(file::add)
            (x as? MessagingException)?.nextException?.let(file::add)
        }
        return vues
    }

    private companion object {
        const val DELAI_MS = "15000"
        /** Ce que l'IA lit du texte, au plus. */
        const val TEXTE = 1500
        const val PREMIERS = 20
        const val PAR_PASSAGE = 100
    }
}

/** Ouvre un dossier en lecture seule, travaille, puis le referme. */
internal fun <T> Store.dossier(nom: String, travail: (Folder) -> T): T {
    val dossier = getFolder(nom)
    dossier.open(Folder.READ_ONLY)
    val resultat = travail(dossier)
    // « false » : ne jamais effacer définitivement en refermant (règle 2).
    dossier.close(false)
    return resultat
}

/** Un mail mal formé reste dans la liste, avec ce qu'on a pu lire. Une connexion perdue arrête tout. */
internal fun <T> Folder.siLisible(sinon: T, lecture: () -> T): T = try {
    lecture()
} catch (e: FolderClosedException) {
    throw e
} catch (e: StoreClosedException) {
    throw e
} catch (e: MessageRemovedException) {
    throw e
} catch (_: MessagingException) {
    sinon
} catch (e: IOException) {
    // Angus Mail signale une coupure en pleine lecture par une erreur ordinaire.
    if (!isOpen) throw FolderClosedException(this, "connexion perdue", e)
    sinon
} catch (_: ParseException) {
    sinon
} catch (_: RuntimeException) {
    sinon
}
