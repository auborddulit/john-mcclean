package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.Part
import jakarta.mail.internet.ContentType
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.internet.MimeUtility
import jakarta.mail.internet.ParseException
import java.nio.charset.Charset

/**
 * Sort le début du texte d'un mail. Le contenu vient d'inconnus : tout est borné (profondeur, taille),
 * rien n'est exécuté ni téléchargé, et les pièces jointes ne sont jamais lues.
 */
internal object TexteDuMail {
    private const val PROFONDEUR_MAX = 8
    private const val OCTETS_MAX = 128 * 1024

    /** Le début du texte de [part], sur une ligne, en [longueur] caractères au plus. */
    fun debut(part: Part, longueur: Int): String = couper(nettoyer(chercher(part, 0)), longueur)

    private fun chercher(part: Part, profondeur: Int): String {
        if (profondeur > PROFONDEUR_MAX || part.disposition.equals(Part.ATTACHMENT, ignoreCase = true)) return ""
        return when {
            part.isMimeType("multipart/*") -> {
                val morceaux = MimeMultipart(part.dataHandler.dataSource)
                val parties = List(morceaux.count) { morceaux.getBodyPart(it) }
                // Deux versions du même message : la version sans mise en forme d'abord.
                val ordre = if (part.isMimeType("multipart/alternative")) {
                    parties.sortedByDescending { it.isMimeType("text/plain") }
                } else {
                    parties
                }
                ordre.firstNotNullOfOrNull { p -> chercher(p, profondeur + 1).takeIf { nettoyer(it).isNotEmpty() } }.orEmpty()
            }
            part.isMimeType("text/html") -> sansBalises(lire(part))
            part.isMimeType("text/plain") -> lire(part)
            else -> ""
        }
    }

    private fun lire(part: Part): String {
        val octets = part.inputStream.use { entree ->
            val tampon = ByteArray(OCTETS_MAX)
            var lus = 0
            while (lus < tampon.size) {
                val n = entree.read(tampon, lus, tampon.size - lus)
                if (n < 0) break
                lus += n
            }
            tampon.copyOf(lus)
        }
        alphabet(part)?.let { return String(octets, it) }
        // Alphabet absent ou inconnu : UTF-8, sinon l'ancien alphabet de Windows.
        val utf8 = octets.toString(Charsets.UTF_8)
        return if ('\uFFFD' in utf8.dropLast(1)) String(octets, Charset.forName("windows-1252")) else utf8
    }

    private fun alphabet(part: Part): Charset? = try {
        ContentType(part.contentType).getParameter("charset")
            ?.let { Charset.forName(MimeUtility.javaCharset(it)) }
            ?.takeIf { it != Charsets.US_ASCII }
    } catch (_: ParseException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Enlève les balises, en une seule lecture : un mail piégé ne peut pas la ralentir. */
    fun sansBalises(html: String): String {
        val texte = StringBuilder()
        var i = 0
        while (i < html.length) {
            when {
                html.startsWith("<!--", i) -> i = apres(html, "-->", i + 4)
                html[i] == '<' -> {
                    val cache = CACHES.firstOrNull { html.startsWith(it, i + 1, ignoreCase = true) }
                    val fin = apres(html, ">", i)
                    // Le contenu de <style>, <script>, <head>… n'est pas du texte à lire.
                    i = if (cache != null) apres(html, ">", apres(html, "</$cache", fin)) else fin
                    texte.append(' ')
                }
                html[i] == '&' -> {
                    val fin = html.indexOf(';', i).takeIf { it in i + 2..i + 10 }
                    val signe = fin?.let { signe(html.substring(i + 1, it)) }
                    if (signe != null) { texte.append(signe); i = fin + 1 } else { texte.append('&'); i++ }
                }
                else -> texte.append(html[i++])
            }
        }
        return texte.toString()
    }

    private val CACHES = listOf("style", "script", "title")

    private fun apres(html: String, repere: String, debut: Int): Int {
        val i = html.indexOf(repere, debut, ignoreCase = true)
        return if (i < 0) html.length else i + repere.length
    }

    private fun signe(nom: String): String? {
        if (nom[0] != '#') return SIGNES[nom]
        if (nom.length < 2) return null
        val code = if (nom[1] == 'x' || nom[1] == 'X') nom.drop(2).toIntOrNull(16) else nom.drop(1).toIntOrNull()
        return code?.takeIf { it in 1..0x10FFFF && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }
    }

    private val SIGNES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”", "laquo" to "«", "raquo" to "»",
        "ndash" to "–", "mdash" to "—", "hellip" to "…", "euro" to "€", "deg" to "°", "middot" to "·", "bull" to "•",
        "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë", "agrave" to "à", "acirc" to "â",
        "ccedil" to "ç", "icirc" to "î", "iuml" to "ï", "ocirc" to "ô", "ugrave" to "ù", "ucirc" to "û", "oelig" to "œ",
        "Eacute" to "É", "Egrave" to "È", "Agrave" to "À", "Ccedil" to "Ç", "zwnj" to "", "zwj" to "", "shy" to "",
    )

    /**
     * Sur une seule ligne, sans caractère invisible : certains servent à cacher du texte ou à
     * l'afficher à l'envers.
     */
    fun nettoyer(texte: String): String {
        val propre = StringBuilder()
        for (c in texte) {
            when {
                c.isWhitespace() || c == '\u00A0' || Character.getType(c) == Character.CONTROL.toInt() ->
                    if (propre.isNotEmpty() && propre.last() != ' ') propre.append(' ')
                c == '\u034F' || Character.getType(c) == Character.FORMAT.toInt() -> Unit
                else -> propre.append(c)
            }
        }
        return propre.trim().toString()
    }

    fun couper(texte: String, longueur: Int): String {
        if (texte.length <= longueur) return texte
        // Ne pas couper un émoji en deux.
        val fin = if (texte[longueur - 1].isHighSurrogate()) longueur - 1 else longueur
        return texte.substring(0, fin)
    }
}
