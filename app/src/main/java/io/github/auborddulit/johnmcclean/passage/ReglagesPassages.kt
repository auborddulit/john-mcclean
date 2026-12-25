package io.github.auborddulit.johnmcclean.passage

import android.content.Context
import androidx.core.content.edit
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/** L'intervalle entre deux passages. Quinze minutes est le minimum d'Android. */
enum class Frequence(val minutes: Long) { QUART_D_HEURE(15), HEURE(60), JOUR(24 * 60) }

/** Les passages automatiques et la notification du jour. */
class ReglagesPassages(contexte: Context) {
    private val fichier = contexte.getSharedPreferences("passages", Context.MODE_PRIVATE)

    var frequence: Frequence
        get() = Frequence.entries.firstOrNull { it.name == fichier.getString("frequence", null) } ?: Frequence.QUART_D_HEURE
        set(valeur) = fichier.edit { putString("frequence", valeur.name) }

    /** Null tant que l'utilisateur n'a pas répondu à la question de l'accueil. */
    var prevenir: Boolean?
        get() = if (fichier.contains("prevenir")) fichier.getBoolean("prevenir", false) else null
        set(valeur) = fichier.edit { if (valeur == null) remove("prevenir") else putBoolean("prevenir", valeur) }

    var heure: LocalTime
        get() = LocalTime.ofSecondOfDay(fichier.getInt("heure", 18 * 60) * 60L)
        set(valeur) = fichier.edit { putInt("heure", valeur.toSecondOfDay() / 60) }

    var jours: Set<DayOfWeek>
        get() = fichier.getInt("jours", SEMAINE).let { bits -> DayOfWeek.entries.filter { bits and (1 shl it.ordinal) != 0 }.toSet() }
        set(valeur) = fichier.edit { putInt("jours", valeur.sumOf { 1 shl it.ordinal }) }

    /** L'instant de la prochaine notification, ou 0. Il sert à rattraper celle qu'un téléphone éteint a manquée. */
    var prochaine: Long
        get() = fichier.getLong("prochaine", 0)
        set(valeur) = fichier.edit { putLong("prochaine", valeur) }

    /** Le prochain jour choisi, à l'heure choisie. Null si la notification est éteinte. */
    fun prochaineApres(maintenant: ZonedDateTime): ZonedDateTime? {
        if (prevenir != true) return null
        return (0L..7L).map { maintenant.toLocalDate().plusDays(it).atTime(heure).atZone(maintenant.zone) }
            .firstOrNull { it > maintenant && it.dayOfWeek in jours }
    }

    private companion object {
        const val SEMAINE = 0b0011111 // du lundi au vendredi
    }
}
