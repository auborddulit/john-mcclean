package io.github.auborddulit.johnmcclean.mail

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Un mail tel que la liste le montre. [extrait] est le début du texte, déjà nettoyé. */
data class Mail(
    val uid: Long,
    val nom: String,
    val adresse: String,
    val objet: String,
    val recu: Long,
    val extrait: String,
) {
    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "Mail(…)"
}

/** Les derniers mails, et le moment de leur lecture. Gardés chiffrés sur le téléphone. */
data class ListeMails(val mails: List<Mail>, val lue: Long) {
    fun versTexte(): String {
        val liste = JSONArray()
        for (m in mails) {
            liste.put(
                JSONObject().put("uid", m.uid).put("nom", m.nom).put("adresse", m.adresse)
                    .put("objet", m.objet).put("recu", m.recu).put("extrait", m.extrait),
            )
        }
        return JSONObject().put("lue", lue).put("mails", liste).toString()
    }

    companion object {
        fun depuisTexte(texte: String): ListeMails? = try {
            val o = JSONObject(texte)
            val liste = o.getJSONArray("mails")
            ListeMails(
                List(liste.length()) { i ->
                    val m = liste.getJSONObject(i)
                    Mail(
                        uid = m.getLong("uid"), nom = m.getString("nom"), adresse = m.getString("adresse"),
                        objet = m.getString("objet"), recu = m.getLong("recu"), extrait = m.getString("extrait"),
                    )
                },
                o.getLong("lue"),
            )
        } catch (_: JSONException) {
            null
        }
    }
}
