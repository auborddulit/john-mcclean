package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.FetchProfile
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.MessagingException
import jakarta.mail.Store
import jakarta.mail.StoreClosedException
import jakarta.mail.search.HeaderTerm
import org.eclipse.angus.mail.imap.IMAPFolder

/** Cherche dans le dossier Envoyés à qui l'utilisateur a déjà écrit. Lecture seule. */
internal class Envoyes(private val boite: Store, private val choisi: String?) {

    fun completer(releve: Releve, adresses: Set<String>): Releve {
        // Une adresse illisible ou hors de l'alphabet simple ferait refuser la recherche, donc tout le tri.
        val cherchees = adresses.filter { a -> '@' in a && a.all { it in '!'..'~' } }
        val inconnues = (adresses - cherchees.toSet()).associateWith { Lien.AUCUN }
        if (choisi == "") return releve.copy(liens = adresses.associateWith { Lien.AUCUN })
        if (cherchees.isEmpty()) return releve.copy(liens = inconnues)

        val dossiers = boite.defaultFolder.list("*").filter { it.type and Folder.HOLDS_MESSAGES != 0 }
        val autres = dossiers.map { it.fullName }.filterNot { it.equals("INBOX", ignoreCase = true) }
        val nom = (dossiers.firstOrNull { it.fullName == choisi } ?: trouver(dossiers))?.fullName
        if (nom == null) {
            // Rien d'autre que la réception : il n'y a pas d'envois à consulter. Sinon, l'utilisateur choisira.
            return if (autres.isEmpty()) releve.copy(liens = adresses.associateWith { Lien.AUCUN })
            else releve.copy(liens = inconnues, dossiersPossibles = autres)
        }
        return try {
            boite.dossier(nom) { envoyes -> releve.copy(liens = inconnues + cherchees.associateWith { lien(envoyes, it) }) }
        } catch (e: MessagingException) {
            if (e is FolderClosedException || e is StoreClosedException) throw e // la connexion est perdue
            // Un dossier qui ne s'ouvre pas ne doit pas empêcher de voir les nouveaux mails.
            releve.copy(liens = inconnues, dossiersPossibles = autres)
        }
    }

    /** Par son rôle annoncé par le serveur, sinon par un nom habituel. */
    private fun trouver(dossiers: List<Folder>): Folder? =
        dossiers.firstOrNull { d -> (d as? IMAPFolder)?.attributes.orEmpty().any { it.equals("\\Sent", ignoreCase = true) } }
            ?: dossiers.firstOrNull { it.name.lowercase() in NOMS }

    private fun lien(envoyes: Folder, adresse: String): Lien {
        val domaine = adresse.substringAfterLast('@').lowercase()
        return when {
            destinataires(envoyes, adresse).any { it.equals(adresse, ignoreCase = true) } -> Lien.ECRIT
            Domaines.partage(domaine) -> Lien.AUCUN
            destinataires(envoyes, domaine).any { it.substringAfterLast('@').equals(domaine, ignoreCase = true) } -> Lien.MEME_DOMAINE
            else -> Lien.AUCUN
        }
    }

    /** Le serveur cherche un morceau de texte, sans « @ » au début : certains le refusent. L'appelant vérifie ensuite. */
    private fun destinataires(envoyes: Folder, texte: String): Sequence<String> = CHAMPS.asSequence().flatMap { nom ->
        envoyes.search(HeaderTerm(nom, texte)).toList().asReversed().chunked(50).asSequence().flatMap { lot ->
            envoyes.fetch(lot.toTypedArray(), FetchProfile().apply { add(nom) })
            lot.flatMap { envoyes.siLisible(null) { it.getHeader(nom) }.orEmpty().toList() }
                .flatMap { ADRESSE.findAll(it).map(MatchResult::value) }
        }
    }

    companion object {
        private val CHAMPS = listOf("To", "Cc", "Bcc")
        private val ADRESSE = Regex("""[^\s<>,;:"()\[\]]+@[^\s<>,;:"()\[\]]+""")
        val NOMS = setOf(
            "sent", "sent items", "sent messages", "sent mail", "envoyés", "envoyes", "éléments envoyés", "messages envoyés",
        )
    }
}
