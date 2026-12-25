package io.github.auborddulit.johnmcclean

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

/** « 09:42 » aujourd'hui, « hier », « 23 déc. » cette année, « 23 déc. 2025 » avant. */
fun dateCourte(contexte: Context, quand: Long, aujourdhui: LocalDate = LocalDate.now()): String {
    if (quand <= 0) return ""
    val jour = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault()).toLocalDate()
    if (jour == aujourdhui) return DateFormat.getTimeFormat(contexte).format(Date(quand))
    if (jour == aujourdhui.minusDays(1)) return contexte.getString(R.string.date_hier)
    val langue = contexte.resources.configuration.locales[0]
    val modele = DateFormat.getBestDateTimePattern(langue, if (jour.year == aujourdhui.year) "dMMM" else "dMMMy")
    return DateTimeFormatter.ofPattern(modele, langue).format(jour)
}
