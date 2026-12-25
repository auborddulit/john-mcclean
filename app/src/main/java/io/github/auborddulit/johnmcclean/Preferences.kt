package io.github.auborddulit.johnmcclean

import android.content.Context
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme

/**
 * Les choix d'apparence, enregistrés sur le téléphone. Une valeur absente ou inconnue donne « Système ».
 * Aucun secret ici : le mot de passe et la clé API auront leur propre stockage chiffré.
 */
class Preferences(contexte: Context) {
    private val fichier = contexte.getSharedPreferences("apparence", Context.MODE_PRIVATE)

    var theme: ModeTheme
        get() = ModeTheme.depuisCle(fichier.getString("theme", null))
        set(valeur) = fichier.edit().putString("theme", valeur.cle).apply()

    var accent: Accent
        get() = Accent.depuisCle(fichier.getString("accent", null))
        set(valeur) = fichier.edit().putString("accent", valeur.cle).apply()
}
