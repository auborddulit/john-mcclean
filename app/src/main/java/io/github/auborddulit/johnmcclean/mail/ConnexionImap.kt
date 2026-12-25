package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.AuthenticationFailedException
import jakarta.mail.Folder
import jakarta.mail.MessagingException
import jakarta.mail.Session
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.Properties
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory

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

/**
 * La connexion à la boîte mail : IMAP, chiffrée dès le premier octet (TLS), certificat vérifié.
 * Il n'existe aucun chemin sans chiffrement, et aucun code d'envoi de mail dans l'app.
 *
 * Les deux paramètres ne servent qu'aux essais ; l'app garde les vérifications du téléphone.
 */
class ConnexionImap(
    private val fabrique: SSLSocketFactory? = null,
    private val verificateurDeNom: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
) {
    /** Se connecte, ouvre la boîte de réception en lecture seule, puis referme. Ne modifie rien. */
    fun tester(compte: Compte): ResultatConnexion {
        var nomRefuse = false
        val verificateur = HostnameVerifier { nom, session ->
            verificateurDeNom.verify(nom, session).also { if (!it) nomRefuse = true }
        }
        return try {
            Session.getInstance(proprietes(verificateur)).getStore("imaps").use { boite ->
                boite.connect(compte.serveur, compte.port, compte.identifiant, compte.motDePasse)
                val reception = boite.getFolder("INBOX")
                reception.open(Folder.READ_ONLY)
                // « false » : ne jamais effacer définitivement en refermant (règle 2).
                reception.close(false)
            }
            ResultatConnexion.REUSSIE
        } catch (e: MessagingException) {
            if (nomRefuse) ResultatConnexion.CERTIFICAT_REFUSE else traduire(e)
        } catch (_: RuntimeException) {
            // Une réponse du serveur que la bibliothèque ne sait pas lire ne doit pas fermer l'app.
            ResultatConnexion.AUTRE_ERREUR
        }
    }

    private fun proprietes(verificateur: HostnameVerifier) = Properties().apply {
        put("mail.imaps.ssl.checkserveridentity", "true")
        // Angus Mail demande la vérification du nom du serveur sous la forme « LDAPS », qu'Android
        // ne fait pas. Sans cette ligne, un certificat valable d'un AUTRE serveur serait accepté.
        // Elle s'applique avant l'envoi du mot de passe.
        put("mail.imaps.ssl.hostnameverifier", verificateur)
        put("mail.imaps.ssl.protocols", "TLSv1.2 TLSv1.3")
        fabrique?.let { put("mail.imaps.ssl.socketFactory", it) }
        put("mail.imaps.connectiontimeout", DELAI_MS)
        put("mail.imaps.timeout", DELAI_MS)
        put("mail.imaps.writetimeout", DELAI_MS)
    }

    private fun traduire(e: MessagingException): ResultatConnexion {
        val causes = causes(e)
        return when {
            causes.any { it is AuthenticationFailedException } -> ResultatConnexion.IDENTIFIANTS_REFUSES
            causes.any { it is UnknownHostException } -> ResultatConnexion.SERVEUR_INTROUVABLE
            causes.any { it is CertificateException } -> ResultatConnexion.CERTIFICAT_REFUSE
            causes.any { it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException } ->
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
    }
}
