package io.github.auborddulit.johnmcclean.mail

import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.GreenMailUtil
import com.icegreen.greenmail.util.ServerSetup
import jakarta.mail.Flags
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSocket
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Essais avec un faux serveur de mail, sur l'ordinateur. Toutes les données sont fictives. */
class ConnexionImapTest {
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    private val confiance = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build().sslSocketFactory()
    private var serveur: GreenMail? = null
    private var tunnel: ServerSocket? = null
    private var enTrop: ServerSocket? = null

    @After
    fun arreter() {
        tunnel?.close()
        enTrop?.close()
        serveur?.stop()
    }

    /**
     * Démarre un faux serveur de mail derrière un tunnel chiffré, dont le certificat est au nom de [nom].
     * (Le chiffrement intégré de GreenMail garde le même certificat pour tous les essais.)
     */
    private fun demarrer(nom: String = "localhost"): Int {
        val mail = GreenMail(ServerSetup(0, "localhost", ServerSetup.PROTOCOL_IMAP)).also { serveur = it }
        mail.start()
        mail.setUser("contact@exemple.fr", "contact@exemple.fr", "bon-mot-de-passe")

        val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nom).build()
        val prise = HandshakeCertificates.Builder().heldCertificate(certificat).build().sslContext()
            .serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("localhost")).also { tunnel = it }
        enFond {
            while (true) {
                val client = prise.accept()
                val dedans = Socket("localhost", mail.imap.port)
                enFond { client.use { ecouter(it, dedans) } }
                enFond { dedans.use { it.getInputStream().copyTo(client.getOutputStream()) } }
            }
        }
        return prise.localPort
    }

    /** Coupe la liaison quand le client demande [coupure]. */
    private var coupure: String? = null

    private fun ecouter(client: Socket, dedans: Socket) {
        val tampon = ByteArray(8192)
        while (true) {
            val n = client.getInputStream().read(tampon).takeIf { it >= 0 } ?: return
            if (coupure?.let { it in String(tampon, 0, n, Charsets.ISO_8859_1) } == true) return dedans.close()
            dedans.getOutputStream().write(tampon, 0, n)
        }
    }

    private fun enFond(travail: () -> Unit) {
        Thread { try { travail() } catch (_: IOException) { } }.apply { isDaemon = true }.start()
    }

    private fun compte(
        port: Int, motDePasse: String = "bon-mot-de-passe", nom: String = "localhost", securite: Securite = Securite.TLS,
    ) = Compte("contact@exemple.fr", "contact@exemple.fr", nom, port, motDePasse, securite)

    /** Tout ce que l'app a envoyé en clair au serveur STARTTLS. */
    private val enClair: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /**
     * Un serveur qui commence en clair. [reponse] est sa réponse à STARTTLS ; après « OK », la suite
     * passe par le faux serveur chiffré. Sans [annonce], il ne dit pas savoir chiffrer.
     */
    private fun demarrerEnClair(nom: String = "localhost", annonce: Boolean = true, reponse: String = "OK"): Int {
        demarrer(nom)
        val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName(nom).build()
        val tls = HandshakeCertificates.Builder().heldCertificate(certificat).build().sslContext().socketFactory
        val capacites = if (annonce) "IMAP4rev1 STARTTLS" else "IMAP4rev1"
        val prise = ServerSocket(0, 5, InetAddress.getByName("localhost")).also { enTrop = it }
        enFond {
            while (true) {
                val client = prise.accept()
                enFond {
                    fun dire(texte: String) = client.getOutputStream().write("$texte\r\n".toByteArray())
                    dire("* OK [CAPABILITY $capacites] pret")
                    while (true) {
                        val ligne = generateSequence { client.getInputStream().read().takeIf { it > 0 && it != 10 } }
                            .map { it.toChar() }.joinToString("").trim()
                        if (ligne.isEmpty()) break
                        enClair += ligne
                        val numero = ligne.substringBefore(' ')
                        if (ligne.endsWith("STARTTLS")) {
                            dire("$numero $reponse")
                            if (reponse == "OK") {
                                val chiffre = tls.createSocket(client, null, client.port, true) as SSLSocket
                                chiffre.useClientMode = false
                                val dedans = Socket("localhost", serveur!!.imap.port)
                                while (dedans.getInputStream().read() != 10) Unit // l'accueil, déjà dit en clair
                                enFond { dedans.use { it.getInputStream().copyTo(chiffre.outputStream) } }
                                chiffre.use { ecouter(it, dedans) }
                                break
                            }
                        } else {
                            if (ligne.endsWith("CAPABILITY")) dire("* CAPABILITY $capacites")
                            dire("$numero OK fait")
                        }
                    }
                    client.close()
                }
            }
        }
        return prise.localPort
    }

    @Test
    fun `STARTTLS chiffre avant d'envoyer le mot de passe`() {
        val port = demarrerEnClair()
        assertEquals(ResultatConnexion.REUSSIE, connexion.tester(compte(port, securite = Securite.STARTTLS)))
        assertTrue(connexion.lireDerniers(compte(port, securite = Securite.STARTTLS)) is Lecture.Reussie)
        assertEquals(
            ResultatConnexion.IDENTIFIANTS_REFUSES, connexion.tester(compte(port, "faux", securite = Securite.STARTTLS)),
        )
        verifierRienEnClair()
    }

    @Test
    fun `STARTTLS refuse ou absent arrete tout avant le mot de passe`() {
        val sansAnnonce = demarrerEnClair(annonce = false)
        assertEquals(ResultatConnexion.CHIFFREMENT_IMPOSSIBLE, connexion.tester(compte(sansAnnonce, securite = Securite.STARTTLS)))
        arreter()
        val refus = demarrerEnClair(reponse = "NO pas maintenant")
        assertEquals(ResultatConnexion.CHIFFREMENT_IMPOSSIBLE, connexion.tester(compte(refus, securite = Securite.STARTTLS)))
        verifierRienEnClair()
    }

    @Test
    fun `STARTTLS verifie aussi le certificat et le nom du serveur`() {
        val autreNom = demarrerEnClair("autre.exemple.com")
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, connexion.tester(compte(autreNom, securite = Securite.STARTTLS)))
        arreter()
        val port = demarrerEnClair()
        assertEquals(
            ResultatConnexion.CERTIFICAT_REFUSE,
            ConnexionImap(confiance, { _, _ -> false }).tester(compte(port, securite = Securite.STARTTLS)),
        )
        assertEquals(
            ResultatConnexion.CERTIFICAT_REFUSE,
            ConnexionImap(null, NOM_DU_CERTIFICAT).tester(compte(port, securite = Securite.STARTTLS)),
        )
        verifierRienEnClair()
    }

    private fun verifierRienEnClair() {
        assertTrue(enClair.isNotEmpty())
        assertTrue(enClair.none { "LOGIN" in it.uppercase() || "AUTHENTICATE" in it.uppercase() || "exemple" in it })
    }

    private val connexion = ConnexionImap(confiance, NOM_DU_CERTIFICAT)

    @Test
    fun `le bon mot de passe marche et ne modifie aucun mail`() {
        val port = demarrer()
        val s = serveur!!
        val boite = s.managers.imapHostManager.getInbox(s.userManager.getUser("contact@exemple.fr"))
        boite.store(GreenMailUtil.createTextEmail("contact@exemple.fr", "demarcheur@exemple.com", "Offre", "Bonjour", s.imap.serverSetup))

        assertEquals(ResultatConnexion.REUSSIE, connexion.tester(compte(port)))
        assertEquals(1, boite.messageCount)
        assertFalse(boite.messages.single().flags.contains(Flags.Flag.SEEN))
    }

    private fun deposer(vararg sources: String) {
        val boite = serveur!!.managers.imapHostManager.getInbox(serveur!!.userManager.getUser("contact@exemple.fr"))
        sources.forEach { boite.store(MimeMessage(null as Session?, it.trimIndent().replace("\n", "\r\n").byteInputStream())) }
    }

    private fun lire(port: Int) = (connexion.lireDerniers(compte(port)) as Lecture.Reussie).mails

    @Test
    fun `les 20 derniers mails sont lus, du plus recent au plus ancien, sans etre marques comme lus`() {
        val port = demarrer()
        assertEquals(emptyList<Mail>(), lire(port))
        deposer(*Array(23) { "From: Client $it <client$it@exemple.com>\nSubject: Mail $it\n\nBonjour $it" })
        val mails = lire(port)
        assertEquals((22 downTo 3).map { "Mail $it" }, mails.map { it.objet })
        assertEquals("Client 22", mails[0].nom)
        assertEquals("client22@exemple.com", mails[0].adresse)
        assertEquals("Bonjour 22", mails[0].extrait)
        assertTrue(mails[0].recu > 0)
        val boite = serveur!!.managers.imapHostManager.getInbox(serveur!!.userManager.getUser("contact@exemple.fr"))
        assertEquals(23, boite.messageCount)
        assertTrue(boite.messages.none { it.flags.contains(Flags.Flag.SEEN) })
    }

    @Test
    fun `accents, versions multiples, piece jointe et mail abime sont lus sans planter`() {
        val port = demarrer()
        deposer(
            """
            From: =?ISO-8859-1?Q?Mairie_de_V=E9lizy?= <mairie@exemple.com>
            Subject: =?UTF-8?B?UsOpdW5pb24gcHVibGlxdWU=?=
            Content-Type: text/plain; charset=iso-8859-1
            Content-Transfer-Encoding: quoted-printable

            Vous =EAtes invit=E9
            """,
            """
            From: agence@exemple.com
            Content-Type: multipart/mixed; boundary=a

            --a
            Content-Type: multipart/alternative; boundary=b

            --b
            Content-Type: text/html; charset=utf-8

            <p>version riche</p>
            --b
            Content-Type: text/plain; charset=utf-8

            version simple
            --b--
            --a
            Content-Type: text/plain; name=secret.txt
            Content-Disposition: attachment; filename=secret.txt

            piece jointe
            --a--
            """,
            """
            From: pas une adresse <<>>
            Date: Wed, 23 Dec 2026 10:00:00 +0000
            Subject: =?inconnu?Q?abc?=
            Content-Type: multipart/mixed

            sans separateur
            """,
        )
        val (abime, versions, accents) = lire(port)
        assertEquals("Mairie de Vélizy", accents.nom)
        assertEquals("Réunion publique", accents.objet)
        assertEquals("Vous êtes invité", accents.extrait)
        assertEquals("agence@exemple.com", versions.nom)
        assertEquals("", versions.objet)
        assertEquals("version simple", versions.extrait)
        assertEquals("pas une adresse <<>>", abime.nom)
        assertEquals("=?inconnu?Q?abc?=", abime.objet)
        assertTrue(abime.recu > 0)
    }

    /** Une liste incomplète ne doit pas passer pour une vraie liste. */
    @Test
    fun `une coupure en pleine lecture est signalee`() {
        coupure = "BODY.PEEK["
        val port = demarrer()
        deposer("Subject: un\n\nBonjour", "Subject: deux\n\nBonjour")
        assertEquals(Lecture.Ratee(ResultatConnexion.SERVEUR_MUET), connexion.lireDerniers(compte(port)))
    }

    @Test
    fun `une lecture ratee donne la raison`() {
        assertEquals(
            Lecture.Ratee(ResultatConnexion.IDENTIFIANTS_REFUSES), connexion.lireDerniers(compte(demarrer(), motDePasse = "faux")),
        )
    }

    @Test
    fun `un mauvais mot de passe est refuse`() {
        assertEquals(ResultatConnexion.IDENTIFIANTS_REFUSES, connexion.tester(compte(demarrer(), motDePasse = "faux")))
    }

    @Test
    fun `un certificat inconnu est refuse`() {
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, ConnexionImap(null, NOM_DU_CERTIFICAT).tester(compte(demarrer())))
    }

    @Test
    fun `un certificat valable mais au nom d'un autre serveur est refuse`() {
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, connexion.tester(compte(demarrer("autre.exemple.com"))))
    }

    /** Sur Android, seule notre propre vérification regarde le nom : elle doit suffire à tout arrêter. */
    @Test
    fun `notre verification du nom arrete la connexion a elle seule`() {
        val appels = AtomicInteger()
        val refuse = HostnameVerifier { nom, _ -> appels.incrementAndGet(); assertEquals("localhost", nom); false }
        assertEquals(ResultatConnexion.CERTIFICAT_REFUSE, ConnexionImap(confiance, refuse).tester(compte(demarrer())))
        assertTrue(appels.get() > 0)
    }

    @Test
    fun `un serveur sans chiffrement est refuse`() {
        ServerSocket(0, 5, InetAddress.getByName("localhost")).use { prise ->
            val recu = StringBuilder()
            enFond {
                while (true) prise.accept().use {
                    it.getOutputStream().write("* OK IMAP4rev1 pret\r\n".toByteArray())
                    val tampon = ByteArray(4096)
                    recu.append(String(tampon, 0, it.getInputStream().read(tampon).coerceAtLeast(0), Charsets.ISO_8859_1))
                }
            }
            assertEquals(ResultatConnexion.CHIFFREMENT_IMPOSSIBLE, connexion.tester(compte(prise.localPort)))
            assertFalse("bon-mot-de-passe" in recu)
        }
    }

    @Test
    fun `un port ferme et un nom inconnu ont chacun leur reponse`() {
        val libre = ServerSocket(0).use { it.localPort }
        assertEquals(ResultatConnexion.SERVEUR_MUET, connexion.tester(compte(libre)))
        assertEquals(ResultatConnexion.SERVEUR_INTROUVABLE, connexion.tester(compte(993, nom = "imap.exemple.invalid")))
    }

    private companion object {
        /** Ce que fait la vérification d'Android : le nom demandé doit être dans le certificat. */
        val NOM_DU_CERTIFICAT = HostnameVerifier { nom, session ->
            (session.peerCertificates.first() as X509Certificate).subjectAlternativeNames.any { it[1] == nom }
        }
    }
}
