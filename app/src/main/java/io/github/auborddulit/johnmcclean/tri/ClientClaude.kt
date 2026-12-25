package io.github.auborddulit.johnmcclean.tri

import io.github.auborddulit.johnmcclean.mail.Lien
import io.github.auborddulit.johnmcclean.mail.TexteDuMail
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pourquoi l'IA n'a pas pu répondre. Le mail ne bouge pas et sera représenté plus tard. */
enum class PanneIa {
    CLE_REFUSEE, CREDIT_EPUISE, PLAFOND_CLAUDE, MODELE_INDISPONIBLE, DEBORDEE, SANS_RESEAU, DEMANDE_REFUSEE,
    /** La limite d'appels par jour, réglée dans l'app. */
    LIMITE_DU_JOUR,
}

sealed interface ReponseIa {
    data class Classe(val categorie: Categorie, val score: Double, val raison: String) : ReponseIa
    /** L'IA a répondu, mais pas dans la forme demandée : le mail est à vérifier (règle 4). */
    data object Invalide : ReponseIa
    data class Echec(val panne: PanneIa) : ReponseIa
}

/** Ce que l'IA reçoit d'un mail, et rien d'autre. */
class MailPourIa(val expediteur: String, val objet: String, val texte: String, val lien: Lien)

/**
 * L'appel à l'API Claude : un par mail, sans historique ni outil. Le mail est une donnée non fiable ;
 * l'IA ne peut rendre qu'une catégorie, un score et une raison, revérifiés ici.
 *
 * Appel direct en HTTPS : la bibliothèque officielle pèse plus de 50 Mo, trop pour un téléphone.
 */
class ClientClaude(private val adresse: String = "https://api.anthropic.com/v1/messages") {

    fun classer(cle: String, modele: Modele, systeme: String, mail: MailPourIa): ReponseIa {
        val connexion = URL(adresse).openConnection() as HttpURLConnection
        return try {
            connexion.requestMethod = "POST"
            connexion.connectTimeout = DELAI_CONNEXION
            connexion.readTimeout = DELAI_REPONSE
            // La clé ne doit jamais suivre une redirection vers un autre serveur.
            connexion.instanceFollowRedirects = false
            connexion.doOutput = true
            connexion.setRequestProperty("content-type", "application/json")
            connexion.setRequestProperty("anthropic-version", "2026-10-21")
            connexion.setRequestProperty("x-api-key", cle)
            // Sans cette ligne, Android annonce le modèle du téléphone.
            connexion.setRequestProperty("user-agent", "JohnMcClean")
            connexion.outputStream.use { it.write(corps(modele, systeme, mail).toByteArray()) }
            when (val code = connexion.responseCode) {
                200 -> lire(connexion.inputStream.use(::texteBorne))
                else -> ReponseIa.Echec(panne(code, connexion.errorStream?.use(::texteBorne).orEmpty()))
            }
        } catch (_: IOException) {
            ReponseIa.Echec(PanneIa.SANS_RESEAU)
        } catch (_: IllegalArgumentException) {
            ReponseIa.Echec(PanneIa.CLE_REFUSEE) // une clé avec un caractère impossible
        } finally {
            connexion.disconnect()
        }
    }

    private fun corps(modele: Modele, systeme: String, mail: MailPourIa): String {
        val schema = JSONObject()
            .put("type", "object")
            .put(
                "properties",
                JSONObject()
                    .put("categorie", JSONObject().put("type", "string").put("enum", JSONArray(Categorie.entries.map { it.name })))
                    .put("score", JSONObject().put("type", "number"))
                    .put("raison", JSONObject().put("type", "string")),
            )
            .put("required", JSONArray(listOf("categorie", "score", "raison")))
            .put("additionalProperties", false)
        val donnees = JSONObject()
            .put("expediteur", mail.expediteur).put("objet", mail.objet).put("debut_du_texte", mail.texte)
            .put("deja_ecrit_a_un_collegue", mail.lien == Lien.MEME_DOMAINE)
        // Sans « < », le mail ne peut pas refermer lui-même les balises qui l'entourent.
        val isole = donnees.toString().replace("<", "\\u003c").replace(">", "\\u003e")
        return JSONObject()
            .put("model", modele.id)
            .put("max_tokens", 1500) // la réflexion de l'IA compte aussi ; la réponse fait trois lignes
            .put("system", systeme)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "<mail>\n$isole\n</mail>")))
            .put(
                "output_config",
                JSONObject().put("effort", "low").put("format", JSONObject().put("type", "json_schema").put("schema", schema)),
            )
            .toString()
    }

    private fun lire(reponse: String): ReponseIa = try {
        val o = JSONObject(reponse)
        val blocs = o.getJSONArray("content")
        val texte = (0 until blocs.length()).map(blocs::getJSONObject).lastOrNull { it.optString("type") == "text" }
        if (o.optString("stop_reason") == "end_turn" && texte != null) valider(texte.getString("text")) else ReponseIa.Invalide
    } catch (_: JSONException) {
        ReponseIa.Invalide
    }

    private fun panne(code: Int, corps: String): PanneIa {
        val erreur = try { JSONObject(corps).optJSONObject("error") } catch (_: JSONException) { null }
        return when {
            code == 401 || code == 403 -> PanneIa.CLE_REFUSEE
            code == 402 || erreur?.optString("type") == "billing_error" -> PanneIa.CREDIT_EPUISE
            code == 404 -> PanneIa.MODELE_INDISPONIBLE
            erreur?.optJSONObject("details")?.optString("error_code") == "enforced_spend_limit_reached" -> PanneIa.PLAFOND_CLAUDE
            code == 429 || code >= 500 -> PanneIa.DEBORDEE
            else -> PanneIa.DEMANDE_REFUSEE
        }
    }

    private fun texteBorne(entree: InputStream): String {
        val lecteur = entree.reader()
        val tampon = CharArray(REPONSE_MAX)
        var lus = 0
        while (lus < tampon.size) {
            val n = lecteur.read(tampon, lus, tampon.size - lus)
            if (n < 0) break
            lus += n
        }
        return String(tampon, 0, lus)
    }

    companion object {
        private const val DELAI_CONNEXION = 15_000
        private const val DELAI_REPONSE = 60_000
        private const val REPONSE_MAX = 200_000
        private const val RAISON_MAX = 120

        /** Seulement les trois champs prévus, chacun dans sa forme exacte. Tout le reste est refusé. */
        fun valider(json: String): ReponseIa = try {
            val o = JSONObject(json)
            val categorie = Categorie.entries.firstOrNull { it.name == o.opt("categorie") }
            val score = (o.opt("score") as? Number)?.toDouble()
            val raison = (o.opt("raison") as? String)?.let(TexteDuMail::nettoyer)
            if (o.length() == 3 && categorie != null && score != null && score in 0.0..1.0 && !raison.isNullOrEmpty()) {
                ReponseIa.Classe(categorie, score, TexteDuMail.couper(raison, RAISON_MAX))
            } else {
                ReponseIa.Invalide
            }
        } catch (_: JSONException) {
            ReponseIa.Invalide
        }
    }
}
