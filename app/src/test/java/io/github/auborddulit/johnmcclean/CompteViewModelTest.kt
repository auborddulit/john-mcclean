package io.github.auborddulit.johnmcclean

import android.app.Application
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Compte
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.mail.Securite
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompteViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val coffre = CoffreFort(app) { SecretKeySpec(ByteArray(32), "AES") }
    private val essayes = mutableListOf<Compte>()
    private var reponse = ResultatConnexion.REUSSIE
    private fun modele() = CompteViewModel(app, coffre, { essayes += it; reponse }, Dispatchers.Unconfined)

    private fun CompteViewModel.remplir(adresse: String = "contact@exemple.fr", mdp: String = "secret") {
        modifier(formulaire.copy(adresse = adresse))
        modifier(formulaire.copy(motDePasse = mdp))
    }

    @Test
    fun `le serveur suit l'adresse jusqu'a ce qu'on le choisisse`() {
        val m = modele()
        m.modifier(m.formulaire.copy(adresse = "contact@exemple"))
        assertEquals("", m.formulaire.serveur)
        m.modifier(m.formulaire.copy(adresse = "contact@exemple.fr"))
        assertEquals("imap.exemple.fr", m.formulaire.serveur)
        m.modifier(m.formulaire.copy(serveur = "mail.hebergeur.fr"))
        m.modifier(m.formulaire.copy(adresse = "contact@exemple.com"))
        assertEquals("mail.hebergeur.fr", m.formulaire.serveur)
    }

    @Test
    fun `un essai reussi enregistre, et le compte revient au prochain lancement`() {
        val m = modele().apply { remplir(); enregistrerEtTester() }
        assertTrue(m.reussite)
        assertEquals("contact@exemple.fr", m.adresse)
        assertEquals("", m.formulaire.motDePasse)
        val relance = modele()
        assertEquals("contact@exemple.fr", relance.adresse)
        assertEquals("", relance.formulaire.motDePasse)
    }

    @Test
    fun `un essai rate n'enregistre rien et garde l'ancien compte`() {
        reponse = ResultatConnexion.IDENTIFIANTS_REFUSES
        val m = modele().apply { remplir(); enregistrerEtTester() }
        assertEquals(Probleme.IDENTIFIANTS_REFUSES, m.probleme)
        assertNull(modele().adresse)

        reponse = ResultatConnexion.REUSSIE
        m.enregistrerEtTester()
        reponse = ResultatConnexion.SERVEUR_MUET
        m.remplir(mdp = "autre"); m.enregistrerEtTester()
        assertEquals("secret", Compte.depuisTexte(coffre.lire("compte")!!)!!.motDePasse)
    }

    @Test
    fun `sans rien changer, le mot de passe garde sert de nouveau`() {
        val m = modele().apply { remplir(); enregistrerEtTester(); enregistrerEtTester() }
        assertNull(m.probleme)
        assertEquals(listOf("secret", "secret"), essayes.map { it.motDePasse })
    }

    @Test
    fun `l'ancien mot de passe ne part jamais vers un autre serveur ou un autre compte`() {
        val m = modele().apply { remplir(); enregistrerEtTester() }
        essayes.clear()
        for (change in listOf<(Formulaire) -> Formulaire>(
            { it.copy(serveur = "pirate.exemple.com") }, { it.copy(port = "1993") },
            { it.copy(securite = Securite.STARTTLS) }, { it.copy(identifiant = "autre") }, { it.copy(adresse = "autre@exemple.fr") },
        )) {
            m.ouvrir()
            m.modifier(change(m.formulaire))
            m.enregistrerEtTester()
            assertEquals(Probleme.MOT_DE_PASSE_A_RETAPER, m.probleme)
        }
        assertTrue(essayes.isEmpty())
    }

    @Test
    fun `le port suit la securite, sauf s'il est choisi a la main`() {
        val m = modele().apply { remplir(); choisirSecurite(Securite.STARTTLS) }
        assertEquals("143", m.formulaire.port)
        m.enregistrerEtTester()
        assertEquals(Securite.STARTTLS, essayes.single().securite)
        assertEquals(Securite.STARTTLS, modele().formulaire.securite)
        m.choisirSecurite(Securite.TLS)
        assertEquals("993", m.formulaire.port)
        m.modifier(m.formulaire.copy(port = "1993"))
        m.choisirSecurite(Securite.STARTTLS)
        assertEquals("1993", m.formulaire.port)
    }

    @Test
    fun `un champ faux est signale sans se connecter`() {
        val m = modele()
        m.enregistrerEtTester(); assertEquals(Probleme.ADRESSE, m.probleme)
        m.remplir(mdp = ""); m.enregistrerEtTester(); assertEquals(Probleme.MOT_DE_PASSE, m.probleme)
        m.remplir(); m.modifier(m.formulaire.copy(serveur = "https://exemple.fr")); m.enregistrerEtTester(); assertEquals(Probleme.SERVEUR, m.probleme)
        m.modifier(m.formulaire.copy(serveur = "imap.exemple.fr", port = "70000")); m.enregistrerEtTester(); assertEquals(Probleme.PORT, m.probleme)
        assertTrue(essayes.isEmpty())
    }

    @Test
    fun `oublier efface le compte du telephone`() {
        modele().apply { remplir(); enregistrerEtTester(); oublier(); assertNull(adresse) }
        assertNull(coffre.lire("compte"))
        assertNull(modele().adresse)
    }
}
