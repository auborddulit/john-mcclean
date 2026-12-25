package io.github.auborddulit.johnmcclean

import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.tri.Essais
import io.github.auborddulit.johnmcclean.tri.MailPourIa
import io.github.auborddulit.johnmcclean.tri.Modele
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.johnmcclean.tri.ReponseIa
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class IaViewModelTest {
    private val e = Essais()
    private val essais = mutableListOf<Pair<String, MailPourIa>>()
    private var reponse: ReponseIa = Essais.DEMARCHAGE
    private var activations = 0

    @After fun fermer() = e.base.close()

    private fun modele() = IaViewModel(e.app, e.coffre, e.reglages, { cle, _, _, mail -> essais += cle to mail; reponse }, Dispatchers.Unconfined)
        .apply { surActivation = { activations++ } }

    @Test
    fun `sans accord, la cle n'est ni essayee ni enregistree`() {
        val m = modele().apply { saisir("cle-inventee"); enregistrerEtTester() }
        assertFalse(m.pretAEnregistrer)
        assertTrue(essais.isEmpty())
        assertNull(e.coffre.lire(CoffreFort.CLE_API))
    }

    @Test
    fun `une cle qui marche est gardee chiffree, et l'essai n'envoie aucun vrai mail`() {
        val m = modele().apply { choisirAccord(true); saisir(" cle-inventee "); enregistrerEtTester() }
        assertTrue(m.reussite && m.active)
        assertEquals("", m.saisie)
        assertEquals("cle-inventee", essais.single().first)
        assertTrue("agence.example" in essais.single().second.expediteur)
        assertEquals("cle-inventee", e.coffre.lire(CoffreFort.CLE_API))
        assertEquals(1, activations)
        assertTrue(modele().active)
    }

    @Test
    fun `une cle refusee n'est pas gardee, et l'ancienne reste`() {
        e.activerIa()
        reponse = ReponseIa.Echec(PanneIa.CLE_REFUSEE)
        val m = modele().apply { saisir("mauvaise"); enregistrerEtTester() }
        assertEquals(PanneIa.CLE_REFUSEE, m.panne)
        assertFalse(m.enCours)
        assertEquals("cle-inventee", e.coffre.lire(CoffreFort.CLE_API))
        m.ouvrirCle()
        assertEquals("" to null, m.saisie to m.panne)
    }

    @Test
    fun `effacer la cle ou retirer l'accord coupe l'IA`() {
        e.activerIa()
        val m = modele()
        m.choisirAccord(false)
        assertFalse(m.active || e.reglages.accord)
        m.choisirAccord(true)
        assertTrue(m.active)
        m.effacerCle()
        assertFalse(m.active)
        assertNull(e.coffre.lire(CoffreFort.CLE_API))
    }

    @Test
    fun `modele, limite et consignes reviennent au lancement suivant`() {
        val m = modele()
        assertEquals(Modele.HAIKU to 100, m.modele to m.limite)
        assertTrue(m.consignes().startsWith("Je suis un professionnel en France."))
        assertTrue(m.enregistrerConsignes(m.consignes()))
        assertEquals(1, m.version)
        m.choisirModele(Modele.SONNET); m.choisirLimite(50)
        assertTrue(m.enregistrerConsignes("Je suis plombier." + "x".repeat(5000)))
        val relance = modele()
        assertEquals(Triple(Modele.SONNET, 50, 2), Triple(relance.modele, relance.limite, relance.version))
        assertEquals(4000, relance.consignes().length)
    }
}
