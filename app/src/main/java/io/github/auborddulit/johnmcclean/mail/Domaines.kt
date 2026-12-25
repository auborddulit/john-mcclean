package io.github.auborddulit.johnmcclean.mail

/** Les adresses et les domaines, tels que les listes d'expéditeurs les comparent. */
object Domaines {
    /** Vrai si beaucoup de gens sans rapport entre eux écrivent depuis ce domaine. */
    fun partage(domaine: String): Boolean = domaine.lowercase().let { it in PARTAGES || PAYS.matches(it) }

    /** « Paul@Exemple.FR » → « paul@exemple.fr » ; « @exemple.fr » → « exemple.fr » ; null si ce n'est ni l'un ni l'autre. */
    fun normaliser(saisie: String): String? =
        saisie.trim().lowercase().removePrefix("*").removePrefix("@").takeIf { ADRESSE.matches(it) || DOMAINE.matches(it) }

    private const val NOM = """[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?(\.[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?)+"""
    private val DOMAINE = Regex(NOM)
    private val ADRESSE = Regex("""[^\s@<>,;:"()]+@$NOM""")

    /** Yahoo, Outlook, Hotmail et Live existent dans chaque pays. */
    private val PAYS = Regex("""(yahoo|ymail|outlook|hotmail|live|msn|gmx)\.([a-z]{2,3}|com?\.[a-z]{2})""")

    private val PARTAGES = setOf(
        "gmail.com", "googlemail.com", "icloud.com", "me.com", "mac.com", "aol.com", "aol.fr", "rocketmail.com",
        "proton.me", "protonmail.com", "pm.me", "tutanota.com", "tuta.io", "mail.com", "zoho.com", "zohomail.com", "zohomail.eu",
        "fastmail.com", "hey.com", "yandex.com", "yandex.ru", "mail.ru", "web.de", "t-online.de", "libero.it",
        "orange.fr", "wanadoo.fr", "free.fr", "aliceadsl.fr", "sfr.fr", "neuf.fr", "cegetel.net", "club-internet.fr", "numericable.fr",
        "noos.fr", "laposte.net", "bbox.fr", "voila.fr", "netcourrier.com", "mailo.com", "ik.me", "infomaniak.com",
        "ovh.fr", "gandi.net", "riseup.net", "disroot.org", "posteo.net", "posteo.de",
        "bluewin.ch", "skynet.be", "telenet.be", "proximus.be", "videotron.ca", "sympatico.ca",
    )
}
