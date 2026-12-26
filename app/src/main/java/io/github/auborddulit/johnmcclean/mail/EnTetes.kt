package io.github.auborddulit.johnmcclean.mail

import jakarta.mail.internet.AddressException
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeUtility
import java.io.UnsupportedEncodingException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** Lit l'expéditeur et l'objet, même mal écrits : ce qui ne se décode pas est montré tel quel. */
internal object EnTetes {
    /** Le texte lisible d'un en-tête, sur une ligne. */
    fun texte(brut: String?): String {
        if (brut == null) return ""
        val entier = enUtf8(MimeUtility.unfold(brut))
        val decode = try { MimeUtility.decodeText(entier) } catch (_: UnsupportedEncodingException) { entier }
        return TexteDuMail.nettoyer(decode)
    }

    /** Le nom affiché (à défaut, l'adresse) et l'adresse, vide si elle est illisible. */
    fun expediteur(brut: String?): Pair<String, String> {
        if (brut == null) return "" to ""
        val lu = try {
            InternetAddress.parseHeader(enUtf8(MimeUtility.unfold(brut)), false).firstOrNull()
        } catch (_: AddressException) {
            null
        }
        val adresse = TexteDuMail.nettoyer(lu?.address.orEmpty())
        if ('@' !in adresse) return texte(brut) to ""
        return TexteDuMail.nettoyer(lu?.personal.orEmpty()).ifEmpty { adresse } to adresse
    }

    /** L'identifiant d'un mail, ou vide s'il n'en a pas ou s'il est démesuré. */
    fun identifiant(brut: String?): String = MimeUtility.unfold(brut.orEmpty()).trim().takeIf { it.length <= 500 }.orEmpty()

    /** Certains mails écrivent leurs accents sans les coder : la bibliothèque les lit alors de travers. */
    private fun enUtf8(texte: String): String {
        if (texte.all { it < '\u0080' } || texte.any { it > '\u00FF' }) return texte
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(texte.toByteArray(Charsets.ISO_8859_1))).toString()
        } catch (_: CharacterCodingException) {
            texte
        }
    }
}
