package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.AuthenticationFailedException
import jakarta.mail.FetchProfile
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.MessageRemovedException
import jakarta.mail.MessagingException
import jakarta.mail.Session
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

/** Le résultat d'une lecture : les mails, ou la raison de l'échec. */
sealed interface Lecture {
    data class Reussie(val mails: List<Mail>) : Lecture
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
    fun tester(compte: Compte): ResultatConnexion = avecReception(compte, { ResultatConnexion.REUSSIE }, { it })

    /** Les [nombre] derniers mails reçus, du plus récent au plus ancien. Aucun n'est marqué comme lu. */
    fun lireDerniers(compte: Compte, nombre: Int = 20): Lecture =
        avecReception(compte, { Lecture.Reussie(derniers(it, nombre)) }, { Lecture.Ratee(it) })

    private fun <T> avecReception(compte: Compte, travail: (Folder) -> T, echec: (ResultatConnexion) -> T): T {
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
                val reception = boite.getFolder("INBOX")
                reception.open(Folder.READ_ONLY)
                val resultat = travail(reception)
                // « false » : ne jamais effacer définitivement en refermant (règle 2).
                reception.close(false)
                resultat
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

    private fun derniers(reception: Folder, nombre: Int): List<Mail> {
        val total = reception.messageCount
        if (total == 0) return emptyList()
        val messages = reception.getMessages(maxOf(1, total - nombre + 1), total)
        val aLire = FetchProfile().apply {
            // Les en-têtes eux-mêmes, et non leur résumé par le serveur (ENVELOPE) : un seul
            // expéditeur mal écrit y ferait échouer toute la lecture.
            add("From")
            add("Subject")
            add("Date")
            add(IMAPFolder.FetchProfileItem.INTERNALDATE)
            add(FetchProfile.Item.CONTENT_INFO)
            add(UIDFolder.FetchProfileItem.UID)
        }
        reception.fetch(messages, aLire)
        return messages.mapNotNull { message ->
            // Un mail effacé entre-temps est sauté.
            try { reception.lire(message) } catch (_: MessageRemovedException) { null }
        }.sortedByDescending(Mail::uid) // l'ordre d'arrivée, que l'expéditeur ne peut pas truquer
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
            extrait = siLisible("") { TexteDuMail.debut(message, EXTRAIT) },
        )
    }

    /** Un mail mal formé reste dans la liste, avec ce qu'on a pu lire. Une connexion perdue arrête tout. */
    private fun <T> Folder.siLisible(sinon: T, lecture: () -> T): T = try {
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
        /** Ce que la liste garde du texte : de quoi remplir ses deux lignes. */
        const val EXTRAIT = 300
    }
}
