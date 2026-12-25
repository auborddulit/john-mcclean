package io.github.auborddulit.johnmcclean

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.ConnexionImap
import io.github.auborddulit.johnmcclean.mail.Lecture
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.mail.Securite
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import javax.net.ssl.SSLSocket
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ce que seul un vrai Android peut prouver : le coffre d'Android Keystore, et la vérification du nom
 * du serveur. Lancement à la main : ./gradlew connectedDebugAndroidTest. Données fictives.
 */
@RunWith(AndroidJUnit4::class)
class SurTelephoneTest {
    private val contexte = InstrumentationRegistry.getInstrumentation().targetContext
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    private val confiance = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build().sslSocketFactory()
    private val recu: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var prise: ServerSocket? = null

    @After
    fun arreter() { prise?.close(); CoffreFort(contexte).effacer("essai") }

    @Test
    fun le_coffre_du_telephone_garde_et_rend_le_secret() {
        assertTrue(CoffreFort(contexte).ecrire("essai", "secret é€"))
        assertEquals("secret é€", CoffreFort(contexte).lire("essai"))
        assertTrue(CoffreFort(contexte).ecrire("essai", "autre"))
        assertEquals("autre", CoffreFort(contexte).lire("essai"))
    }

    @Test
    fun la_connexion_marche_en_lecture_seule() {
        assertEquals(ResultatConnexion.REUSSIE, ConnexionImap(confiance).tester(compte(demarrer("localhost"))))
        assertNotNull(recu.find { "EXAMINE" in it })
        assertTrue(recu.none { "SELECT" in it || "STORE" in it || "EXPUNGE" in it })
    }

    /** Android n'a pas les mêmes outils que l'ordinateur pour décoder un mail : on le vérifie ici. */
    @Test
    fun un_mail_a_deux_versions_se_lit_sans_etre_marque_comme_lu() {
        val lecture = ConnexionImap(confiance).lireDerniers(compte(demarrer("localhost"))) as Lecture.Reussie
        val mail = lecture.mails.single()
        assertEquals("Mairie de Vélizy", mail.nom)
        assertEquals("Réunion publique", mail.objet)
        assertEquals("Vous êtes invité", mail.extrait)
        assertTrue(mail.recu > 0)
        assertTrue(recu.none { "BODY[" in it || "STORE" in it })
    }

    @Test
    fun un_autre_nom_de_serveur_est_refuse_avant_le_mot_de_passe() {
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, ConnexionImap(confiance).tester(compte(demarrer("autre.exemple.com"))))
        assertTrue(recu.none { "LOGIN" in it || "AUTHENTICATE" in it })
    }

    @Test
    fun un_certificat_inconnu_est_refuse() {
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, ConnexionImap().tester(compte(demarrer("localhost"))))
        assertTrue(recu.isEmpty())
    }

    @Test
    fun starttls_chiffre_et_verifie_le_nom_avant_le_mot_de_passe() {
        val bon = compte(demarrerEnClair("localhost")).copy(securite = Securite.STARTTLS)
        assertEquals(ResultatConnexion.REUSSIE, ConnexionImap(confiance).tester(bon))
        prise?.close()
        recu.clear()
        val mauvais = compte(demarrerEnClair("autre.exemple.com")).copy(securite = Securite.STARTTLS)
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, ConnexionImap(confiance).tester(mauvais))
        assertTrue(recu.none { "LOGIN" in it || "AUTHENTICATE" in it })
    }

    /** Le même faux serveur, qui commence en clair puis chiffre à la demande de l'app. */
    private fun demarrerEnClair(nom: String): Int {
        val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nom).build()
        val tls = HandshakeCertificates.Builder().heldCertificate(certificat).build().sslContext().socketFactory
        val serveur = ServerSocket(0, 5, InetAddress.getByName("localhost")).also { prise = it }
        enFond {
            while (true) {
                val client = serveur.accept()
                enFond {
                    client.getOutputStream().write("* OK [CAPABILITY IMAP4rev1 STARTTLS] pret\r\n".toByteArray())
                    val ligne = StringBuilder()
                    while (!ligne.endsWith("\n")) ligne.append(client.getInputStream().read().also { if (it < 0) throw IOException() }.toChar())
                    recu += ligne.trim().toString()
                    client.getOutputStream().write("${ligne.toString().substringBefore(' ')} OK\r\n".toByteArray())
                    val chiffre = tls.createSocket(client, null, client.port, true) as SSLSocket
                    chiffre.useClientMode = false
                    chiffre.use { repondre(it, accueil = false) }
                }
            }
        }
        return serveur.localPort
    }

    private fun compte(port: Int) = Compte("contact@exemple.fr", "contact@exemple.fr", "localhost", port, "secret")

    /** Un minuscule faux serveur IMAP chiffré, dont le certificat est au nom de [nom]. */
    private fun demarrer(nom: String): Int {
        val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nom).build()
        val serveur = HandshakeCertificates.Builder().heldCertificate(certificat).build().sslContext()
            .serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("localhost")).also { prise = it }
        enFond { while (true) serveur.accept().let { client -> enFond { client.use { repondre(it) } } } }
        return serveur.localPort
    }

    private fun repondre(client: Socket, accueil: Boolean = true) {
        val sortie = client.getOutputStream()
        fun dire(texte: String) { sortie.write("$texte\r\n".toByteArray()); sortie.flush() }
        if (accueil) dire("* OK [CAPABILITY IMAP4rev1] pret")
        client.getInputStream().bufferedReader().forEachLine { ligne ->
            recu += ligne
            val numero = ligne.substringBefore(' ')
            if ("BODY.PEEK[HEADER" in ligne) {
                val enTetes = "From: =?ISO-8859-1?Q?Mairie_de_V=E9lizy?= <mairie@exemple.com>\r\n" +
                    "Subject: =?UTF-8?B?UsOpdW5pb24gcHVibGlxdWU=?=\r\n\r\n"
                val partie = { type: String -> "(\"text\" \"$type\" (\"charset\" \"iso-8859-1\") NIL NIL \"quoted-printable\" ${TEXTE.length} 1)" }
                dire(
                    "* 1 FETCH (UID 7 INTERNALDATE \"25-Dec-2026 10:00:00 +0000\" " +
                        "BODYSTRUCTURE (${partie("html")}${partie("plain")} \"alternative\" (\"boundary\" \"b\") NIL NIL) " +
                        "BODY[HEADER.FIELDS (From Subject Date)] {${enTetes.length}}\r\n$enTetes)",
                )
            } else if ("BODY.PEEK[2]" in ligne) {
                dire("* 1 FETCH (BODY[2]<0> {${TEXTE.length}}\r\n$TEXTE)")
            }
            when (ligne.split(' ').getOrNull(1)?.uppercase()) {
                "CAPABILITY" -> dire("* CAPABILITY IMAP4rev1")
                "LIST" -> dire("* LIST () \"/\" INBOX")
                "EXAMINE" -> { dire("* 1 EXISTS"); dire("* 0 RECENT"); dire("* FLAGS (\\Seen)"); dire("* OK [UIDVALIDITY 1] ok") }
                "LOGOUT" -> dire("* BYE fin")
            }
            dire("$numero OK fait")
        }
    }

    private fun enFond(travail: () -> Unit) {
        Thread { try { travail() } catch (_: IOException) { } }.apply { isDaemon = true }.start()
    }

    private companion object {
        const val TEXTE = "Vous =EAtes invit=E9"
    }
}
