package io.github.auborddulit.johnmcclean.mail

/** Un mail relevé sur le serveur. [texte] est le début du texte, déjà nettoyé. */
data class Mail(
    val uid: Long,
    val nom: String,
    val adresse: String,
    val objet: String,
    val recu: Long,
    val texte: String,
    /** L'identifiant écrit dans le mail (Message-ID), ou vide : il le suit d'un dossier à l'autre. */
    val messageId: String = "",
) {
    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "Mail(…)"
}

/** Ce que l'utilisateur a déjà écrit à un expéditeur, d'après son dossier Envoyés. */
enum class Lien { ECRIT, MEME_DOMAINE, AUCUN }

/** Ce que l'app sait déjà, pour ne demander au serveur que le reste. */
data class Demande(
    val uidValidite: Long?,
    val dernierUid: Long,
    /** Les mails dont il faut vérifier qu'ils sont toujours visibles dans la boîte de réception. */
    val suivis: Set<Long> = emptySet(),
    /** Les expéditeurs dont on ignore encore le [Lien]. */
    val sansLien: Set<String> = emptySet(),
    /** Choisi à la main : son nom, ou vide s'il n'y en a pas. Null : le trouver tout seul. */
    val dossierEnvoyes: String? = null,
)

/** Ce qu'un passage a rapporté. */
data class Releve(
    val uidValidite: Long,
    val dernierUid: Long,
    val mails: List<Mail>,
    val disparus: Set<Long> = emptySet(),
    val liens: Map<String, Lien> = emptyMap(),
    /** Rempli si le dossier Envoyés est introuvable : les dossiers parmi lesquels le choisir. */
    val dossiersPossibles: List<String> = emptyList(),
)
