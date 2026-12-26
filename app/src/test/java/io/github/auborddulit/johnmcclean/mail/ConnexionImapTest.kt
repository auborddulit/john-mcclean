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
                enFond { dedans.use { repondre(it, client) } }
            }
        }
        return prise.localPort
    }

    /** Ce que le faux serveur ne dit plus savoir faire. */
    private var sansCapacites = emptyList<String>()
    /** Coupe la liaison au moment où le serveur répond [coupureReponse] : la commande, elle, est faite. */
    private var coupureReponse: String? = null

    private fun repondre(dedans: Socket, client: Socket) {
        val tampon = ByteArray(8192)
        while (true) {
            val n = dedans.getInputStream().read(tampon).takeIf { it >= 0 } ?: return
            val texte = String(tampon, 0, n, Charsets.ISO_8859_1)
            if (coupureReponse?.let { it in texte } == true) return client.close()
            val change = if ("CAPABILITY" in texte) sansCapacites.fold(texte) { t, c -> t.replace(" $c", "") } else texte
            client.getOutputStream().write(change.toByteArray(Charsets.ISO_8859_1))
        }
    }

    /** Ce que l'app a demandé au serveur. */
    private val demandes: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** Coupe la liaison quand le client demande [coupure]. */
    private var coupure: String? = null
    /** Rend cette commande incompréhensible pour le serveur, qui la refuse. */
    private var refus: String? = null

    private fun ecouter(client: Socket, dedans: Socket) {
        val tampon = ByteArray(8192)
        while (true) {
            val n = client.getInputStream().read(tampon).takeIf { it >= 0 } ?: return
            demandes += String(tampon, 0, n, Charsets.ISO_8859_1)
            if (coupure?.let { it in String(tampon, 0, n, Charsets.ISO_8859_1) } == true) return dedans.close()
            refus?.let { mot ->
                val i = String(tampon, 0, n, Charsets.ISO_8859_1).indexOf(mot)
                if (i >= 0) mot.indices.forEach { tampon[i + it] = 'X'.code.toByte() }
            }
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
        assertTrue(connexion.relever(compte(port, securite = Securite.STARTTLS), PREMIERE) is Lecture.Reussie)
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

    private fun lire(port: Int) = relever(port).mails

    private fun relever(port: Int, demande: Demande = PREMIERE) =
        (connexion.relever(compte(port), demande) as Lecture.Reussie).releve

    @Test
    fun `les 20 derniers mails sont lus, du plus recent au plus ancien, sans etre marques comme lus`() {
        val port = demarrer()
        assertEquals(emptyList<Mail>(), lire(port))
        deposer(*Array(23) { "From: Client $it <client$it@exemple.com>\nSubject: Mail $it\n\nBonjour $it" })
        val mails = lire(port)
        assertEquals((22 downTo 3).map { "Mail $it" }, mails.map { it.objet })
        assertEquals("Client 22", mails[0].nom)
        assertEquals("client22@exemple.com", mails[0].adresse)
        assertEquals("Bonjour 22", mails[0].texte)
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
        assertEquals("Vous êtes invité", accents.texte)
        assertEquals("agence@exemple.com", versions.nom)
        assertEquals("", versions.objet)
        assertEquals("version simple", versions.texte)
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
        assertEquals(Lecture.Ratee(ResultatConnexion.SERVEUR_MUET), connexion.relever(compte(port), PREMIERE))
    }

    @Test
    fun `une lecture ratee donne la raison`() {
        assertEquals(
            Lecture.Ratee(ResultatConnexion.IDENTIFIANTS_REFUSES), connexion.relever(compte(demarrer(), motDePasse = "faux"), PREMIERE),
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

    @Test
    fun `ensuite, seuls les nouveaux mails sont lus, les plus anciens d'abord`() {
        val port = demarrer()
        deposer("Subject: un\n\nBonjour", "Subject: deux\n\nBonjour")
        val debut = relever(port)
        val suite = Demande(debut.uidValidite, debut.dernierUid, suivis = debut.mails.map { it.uid }.toSet() + 99)
        val vide = relever(port, suite)
        assertEquals(emptyList<Mail>(), vide.mails)
        assertEquals(setOf(99L), vide.disparus)
        assertEquals(debut.dernierUid, vide.dernierUid)
        deposer("Subject: trois\n\nBonjour")
        assertEquals(listOf("trois"), relever(port, suite).mails.map { it.objet })
        // Une nouvelle numérotation du serveur : on repart des derniers mails.
        assertEquals(3, relever(port, suite.copy(uidValidite = 12345)).mails.size)
    }

    /** Ce que font Thunderbird et d'autres quand on range un mail : l'original reste là, caché, jusqu'au nettoyage. */
    private fun marquerSupprimes(vararg objets: String) {
        val boite = serveur!!.managers.imapHostManager.getInbox(serveur!!.userManager.getUser("contact@exemple.fr"))
        boite.messages.filter { it.mimeMessage.subject in objets }.forEach { it.mimeMessage.setFlag(Flags.Flag.DELETED, true) }
    }

    @Test
    fun `un mail range ailleurs, mais encore cache dans la boite, n'est pas montre`() {
        val port = demarrer()
        deposer(*Array(250) { "Subject: Mail $it\n\nBonjour" })
        marquerSupprimes(*Array(230) { "Mail ${it + 15}" }, "Mail 249")
        val debut = relever(port)
        // Les 20 derniers visibles, même derrière beaucoup de mails cachés.
        assertEquals(((248 downTo 245) + (14 downTo 0)).map { "Mail $it" }, debut.mails.map { it.objet })
        assertEquals(debut.mails[0].uid + 1, debut.dernierUid)

        val suite = Demande(debut.uidValidite, debut.dernierUid, suivis = debut.mails.map { it.uid }.toSet())
        deposer("Subject: visible\n\nBonjour", "Subject: range\n\nBonjour")
        marquerSupprimes("range", "Mail 14")
        val fin = relever(port, suite)
        assertEquals(listOf("visible"), fin.mails.map { it.objet })
        assertEquals(setOf(debut.mails.single { it.objet == "Mail 14" }.uid), fin.disparus)
        // Le mail caché ne sera pas relu à chaque passage.
        assertEquals(fin.mails.single().uid + 1, fin.dernierUid)
        val boite = serveur!!.managers.imapHostManager.getInbox(serveur!!.userManager.getUser("contact@exemple.fr"))
        assertEquals(252, boite.messageCount)
    }

    @Test
    fun `le texte lu s'arrete a 1500 caracteres`() {
        val port = demarrer()
        deposer("Subject: long\n\n" + "a".repeat(5000))
        assertEquals(1500, lire(port).single().texte.length)
    }

    private fun envoyer(dossier: String, vararg entetes: String) {
        val s = serveur!!
        val gestion = s.managers.imapHostManager
        val utilisateur = s.userManager.getUser("contact@exemple.fr")
        val boite = gestion.getFolder(utilisateur, dossier) ?: gestion.createMailbox(utilisateur, dossier)
        entetes.forEach { boite.store(MimeMessage(null as Session?, "$it\r\n\r\nBonjour".byteInputStream())) }
    }

    @Test
    fun `les gens a qui l'utilisateur a deja ecrit sont reconnus, a l'adresse exacte`() {
        val port = demarrer()
        envoyer(
            "Sent", "To: Claire <Claire@Client.example>, bob@autre.example", "Cc: \"Paul, M\" <paul@copie.example>",
            "Bcc: zoe@cachee.example", "To: ami@gmail.com",
        )
        val adresses = mapOf(
            "claire@client.example" to Lien.ECRIT, "paul@copie.example" to Lien.ECRIT, "zoe@cachee.example" to Lien.ECRIT,
            "marc@client.example" to Lien.MEME_DOMAINE, "laire@client.example" to Lien.MEME_DOMAINE,
            "x@client.example.pirate.example" to Lien.AUCUN, "x@ient.example" to Lien.AUCUN, "inconnu@gmail.com" to Lien.AUCUN,
            "zoé@client.example" to Lien.AUCUN,
        )
        deposer(*adresses.keys.map { "From: $it\nSubject: s\n\nBonjour" }.toTypedArray())
        val releve = relever(port)
        assertEquals(adresses, releve.liens)
        assertEquals(emptyList<String>(), releve.dossiersPossibles)
    }

    @Test
    fun `sans dossier Envoyes reconnu, l'app propose les dossiers, puis utilise celui choisi`() {
        val port = demarrer()
        envoyer("Mes courriers", "To: claire@client.example")
        deposer("From: claire@client.example\n\nBonjour")
        val releve = relever(port)
        assertEquals(listOf("Mes courriers"), releve.dossiersPossibles)
        assertEquals(emptyMap<String, Lien>(), releve.liens)

        val suite = Demande(releve.uidValidite, releve.dernierUid, sansLien = setOf("claire@client.example"))
        assertEquals(mapOf("claire@client.example" to Lien.ECRIT), relever(port, suite.copy(dossierEnvoyes = "Mes courriers")).liens)
        assertEquals(mapOf("claire@client.example" to Lien.AUCUN), relever(port, suite.copy(dossierEnvoyes = "")).liens)
    }

    @Test
    fun `une recherche refusee dans les envoyes n'empeche pas de lire les nouveaux mails`() {
        val port = demarrer()
        envoyer("Sent", "To: claire@client.example")
        deposer("From: claire@client.example\nSubject: s\n\nBonjour")
        refus = "SEARCH"
        val releve = relever(port)
        assertEquals(listOf("s"), releve.mails.map { it.objet })
        assertEquals(emptyMap<String, Lien>(), releve.liens)
        assertEquals(listOf("Sent"), releve.dossiersPossibles)
    }

    private fun boite(nom: String) = serveur!!.managers.imapHostManager.getFolder(serveur!!.userManager.getUser("contact@exemple.fr"), nom)
    private fun objets(nom: String) = boite(nom).messages.filterNot { it.flags.contains(Flags.Flag.DELETED) }.map { it.mimeMessage.subject }

    /** Deux mails à ranger entre deux autres, dont un que l'utilisateur a marqué « supprimé » lui-même. */
    private fun preparerRangement(): Pair<Int, Ordre> {
        val port = demarrer()
        deposer(
            "Subject: vrai\nMessage-ID: <1@x.example>\n\nBonjour", "Subject: pub un\nMessage-ID: <2@x.example>\n\nBonjour",
            "Subject: supprime\n\nBonjour", "Subject: pub deux\n\nSans identifiant",
        )
        marquerSupprimes("supprime")
        envoyer("Démarchage", "Subject: ancien\r\nMessage-ID: <0@x.example>")
        val releve = relever(port)
        fun aDeplacer(objet: String) = releve.mails.single { it.objet == objet }.let { ADeplacer(it.uid, it.messageId) }
        demandes.clear()
        return port to Ordre("INBOX", releve.uidValidite, "Démarchage", listOf(aDeplacer("pub un"), aDeplacer("pub deux")))
    }

    private fun deplacer(port: Int, ordre: Ordre, continuer: (ADeplacer) -> Boolean = { true }): Pair<BilanRangement, List<Issue>> {
        val issues = mutableListOf<Issue>()
        return connexion.deplacer(compte(port), ordre, continuer) { _, issue -> issues += issue } to issues
    }

    /** L'aller et le retour, quel que soit ce que le serveur sait faire. Jamais de nettoyage général. */
    private fun allerRetour(vararg absentes: String) {
        val (port, ordre) = preparerRangement()
        sansCapacites = absentes.toList()
        val (bilan, issues) = deplacer(port, ordre)
        assertEquals(BilanRangement(), bilan)
        assertEquals(listOf("vrai"), objets("INBOX"))
        assertEquals(listOf("ancien", "pub un", "pub deux"), objets("Démarchage"))
        val pub = boite("Démarchage").messages.associate { it.mimeMessage.subject to it.uid }
        assertEquals(listOf(pub["pub un"], pub["pub deux"]), issues.map { (it as Issue.Arrive).uid })
        assertEquals("<2@x.example>", (issues[0] as Issue.Arrive).messageId)
        // Le mail que l'utilisateur avait marqué « supprimé » est toujours là : il pourra encore le récupérer.
        assertTrue(boite("INBOX").messages.any { it.mimeMessage.subject == "supprime" })
        assertTrue(boite("INBOX").messages.none { it.flags.contains(Flags.Flag.SEEN) })

        val retour = Ordre("Démarchage", (issues[0] as Issue.Arrive).validite, "INBOX", issues.map { (it as Issue.Arrive).let { a -> ADeplacer(a.uid, a.messageId) } })
        assertEquals(BilanRangement(), deplacer(port, retour).first)
        assertEquals(listOf("vrai", "pub un", "pub deux"), objets("INBOX"))
        assertEquals(listOf("ancien"), objets("Démarchage"))
        val lignes = demandes.flatMap { it.lines() }.map { it.substringAfter(' ').trim().uppercase() }
        assertTrue(lignes.none { it == "EXPUNGE" })
        assertEquals("MOVE" !in absentes, lignes.any { it.startsWith("MOVE") || it.startsWith("UID MOVE") })
        assertEquals("MOVE" in absentes, lignes.any { it.startsWith("COPY") || it.startsWith("UID COPY") })
        assertEquals("MOVE" in absentes && "UIDPLUS" !in absentes, lignes.any { it.startsWith("UID EXPUNGE ") })
        assertTrue(demandes.any { "D&AOk-marchage" in it })
        // Refermer un dossier ouvert en écriture avec CLOSE ferait aussi un nettoyage général.
        lignes.forEachIndexed { i, l -> if (l == "CLOSE") assertTrue(lignes.take(i).last { it.startsWith("SELECT") || it.startsWith("EXAMINE") }.startsWith("EXAMINE")) }
    }

    @Test fun `ranger puis remettre, sur un serveur moderne`() = allerRetour()
    @Test fun `ranger puis remettre, quand le serveur ne donne pas les nouveaux numeros`() = allerRetour("UIDPLUS")
    @Test fun `ranger puis remettre, quand le serveur ne sait que copier`() = allerRetour("MOVE")
    @Test fun `ranger puis remettre, sur un serveur tres ancien`() = allerRetour("MOVE", "UIDPLUS")

    @Test
    fun `une coupure juste apres le deplacement ne perd pas la trace du mail`() {
        val (port, ordre) = preparerRangement()
        coupureReponse = "COPYUID"
        val (bilan, issues) = deplacer(port, ordre)
        assertEquals(ResultatConnexion.SERVEUR_MUET, bilan.connexion)
        assertEquals(emptyList<Issue>(), issues)
        assertEquals(listOf("ancien", "pub un"), objets("Démarchage"))

        coupureReponse = null
        val suite = deplacer(port, ordre).second
        assertEquals(boite("Démarchage").messages.single { it.mimeMessage.subject == "pub un" }.uid, (suite[0] as Issue.Arrive).uid)
        assertEquals(listOf("ancien", "pub un", "pub deux"), objets("Démarchage"))
    }

    @Test
    fun `une coupure juste apres la copie laisse au pire un doublon, jamais un mail perdu`() {
        val (port, ordre) = preparerRangement()
        sansCapacites = listOf("MOVE")
        coupureReponse = "COPYUID"
        assertEquals(ResultatConnexion.SERVEUR_MUET, deplacer(port, ordre).first.connexion)
        assertTrue("pub un" in objets("INBOX"))
        coupureReponse = null
        assertEquals(BilanRangement(), deplacer(port, ordre).first)
        assertEquals(listOf("vrai"), objets("INBOX"))
        assertEquals(listOf("ancien", "pub un", "pub un", "pub deux"), objets("Démarchage"))
    }

    @Test
    fun `si la copie est refusee, l'original ne bouge pas`() {
        val (port, ordre) = preparerRangement()
        sansCapacites = listOf("MOVE")
        refus = "COPY"
        val (bilan, issues) = deplacer(port, ordre)
        assertEquals(PanneRangement.REFUSE, bilan.panne)
        assertEquals(emptyList<Issue>(), issues)
        assertEquals(listOf("vrai", "pub un", "pub deux"), objets("INBOX"))
        assertTrue(demandes.none { "STORE" in it })
    }

    @Test
    fun `dossier disparu, mail deja range par l'utilisateur, et arret demande`() {
        val (port, ordre) = preparerRangement()
        assertEquals(PanneRangement.DOSSIER_INTROUVABLE, deplacer(port, ordre.copy(vers = "Ailleurs")).first.panne)
        assertEquals(emptyList<Issue>(), deplacer(port, ordre) { false }.second)
        assertEquals(listOf("vrai", "pub un", "pub deux"), objets("INBOX"))
        marquerSupprimes("pub un")
        assertEquals(Issue.Absent, deplacer(port, ordre).second[0])
        // Une autre numérotation : seul l'identifiant du mail compte.
        val autre = ordre.copy(validite = 12345, mails = listOf(ADeplacer(1, "<1@x.example>"), ADeplacer(1, "")))
        val issues = deplacer(port, autre).second
        assertTrue(issues[0] is Issue.Arrive)
        assertEquals(Issue.Absent, issues[1])
        assertEquals(listOf("ancien", "pub deux", "vrai"), objets("Démarchage"))
    }

    @Test
    fun `les dossiers proposes sont lisibles, sans corbeille, indesirables ni envoyes`() {
        val port = demarrer()
        listOf("Pub", "Pub.2025", "Corbeille", "Corbeille.Vieux", "Spam", "Sent", "Drafts", "INBOX.Démarchage", "Archives").forEach { envoyer(it) }
        assertEquals(
            listOf("Archives", "Démarchage", "Pub", "Pub/2025"), (connexion.dossiers(compte(port)) as Dossiers.Lus).dossiers.map { it.nom },
        )
        assertEquals(ResultatConnexion.IDENTIFIANTS_REFUSES, (connexion.dossiers(compte(port, "faux")) as Dossiers.Rates).raison)
    }

    private companion object {
        val PREMIERE = Demande(uidValidite = null, dernierUid = 0)

        /** Ce que fait la vérification d'Android : le nom demandé doit être dans le certificat. */
        val NOM_DU_CERTIFICAT = HostnameVerifier { nom, session ->
            (session.peerCertificates.first() as X509Certificate).subjectAlternativeNames.any { it[1] == nom }
        }
    }
}
