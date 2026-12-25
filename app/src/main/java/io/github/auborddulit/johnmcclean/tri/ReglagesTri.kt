package io.github.auborddulit.johnmcclean.tri

import android.content.Context
import androidx.core.content.edit
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import java.time.LocalDate
import org.json.JSONArray

/** Les modèles proposés, du moins cher au plus cher. */
enum class Modele(val id: String, val nom: String) {
    HAIKU("claude-haiku-5-5", "Haiku 5.5"),
    SONNET("claude-sonnet-5-6", "Sonnet 5.6"),
    OPUS("claude-opus-5-6", "Opus 5.6"),
}

/** Les réglages du tri et le repère du dernier passage. Aucun secret ici : voir CoffreFort. */
class ReglagesTri(contexte: Context) {
    private val fichier = contexte.getSharedPreferences("tri", Context.MODE_PRIVATE)

    /** L'accord explicite pour envoyer le début des mails d'inconnus à l'API Claude. */
    var accord: Boolean
        get() = fichier.getBoolean("accord", false)
        set(valeur) = fichier.edit { putBoolean("accord", valeur) }

    var modele: Modele
        get() = Modele.entries.firstOrNull { it.id == fichier.getString("modele", null) } ?: Modele.HAIKU
        set(valeur) = fichier.edit { putString("modele", valeur.id) }

    var limiteParJour: Int
        get() = fichier.getInt("limite", 100)
        set(valeur) = fichier.edit { putInt("limite", valeur) }

    var versionConsignes: Int
        get() = fichier.getInt("version-consignes", 1)
        set(valeur) = fichier.edit { putInt("version-consignes", valeur) }

    /** Null : le trouver tout seul. Vide : la boîte n'en a pas. */
    var dossierEnvoyes: String?
        get() = fichier.getString("envoyes", null)
        set(valeur) = fichier.edit { putString("envoyes", valeur) }

    /** De quoi reconnaître la boîte dont viennent les mails gardés. */
    val boite: Int get() = fichier.getInt("boite", 0)

    val uidValidite: Long? get() = fichier.getLong("uid-validite", -1).takeIf { it >= 0 }
    val dernierUid: Long get() = fichier.getLong("dernier-uid", 0)
    val dernierPassage: Long get() = fichier.getLong("dernier-passage", 0)

    fun noterPassage(uidValidite: Long, dernierUid: Long, quand: Long) = fichier.edit {
        putLong("uid-validite", uidValidite)
        putLong("dernier-uid", dernierUid)
        putLong("dernier-passage", quand)
    }

    /** Ce que le dernier passage a laissé à dire, pour l'accueil et la notification du jour. */
    val bilan: Bilan
        get() = Bilan(
            connexion = ResultatConnexion.entries.firstOrNull { it.name == fichier.getString("bilan-connexion", null) },
            ia = PanneIa.entries.firstOrNull { it.name == fichier.getString("bilan-ia", null) },
            dossiersPossibles = JSONArray(fichier.getString("bilan-dossiers", null) ?: "[]").let { d -> (0 until d.length()).map(d::getString) },
        )

    /** Depuis quand les passages échouent, ou 0. */
    val enPanneDepuis: Long get() = fichier.getLong("en-panne-depuis", 0)

    fun noterBilan(bilan: Bilan, quand: Long) = fichier.edit {
        putString("bilan-connexion", bilan.connexion?.name)
        putString("bilan-ia", bilan.ia?.name)
        putString("bilan-dossiers", JSONArray(bilan.dossiersPossibles).toString())
        if (!bilan.enPanne) remove("en-panne-depuis") else if (enPanneDepuis == 0L) putLong("en-panne-depuis", quand)
    }

    /** La boîte a changé : plus rien de l'ancienne ne vaut. */
    fun changerDeBoite(boite: Int) = fichier.edit {
        putInt("boite", boite)
        listOf("uid-validite", "dernier-uid", "dernier-passage", "envoyes", "bilan-connexion", "bilan-ia", "bilan-dossiers", "en-panne-depuis").forEach(::remove)
    }

    /** Compte un appel de plus à l'IA, ou répond faux si la limite du jour est atteinte. */
    @Synchronized
    fun compterUnAppel(jour: LocalDate): Boolean {
        val deja = if (fichier.getString("jour", null) == jour.toString()) fichier.getInt("appels", 0) else 0
        if (deja >= limiteParJour) return false
        fichier.edit { putString("jour", jour.toString()); putInt("appels", deja + 1) }
        return true
    }
}
