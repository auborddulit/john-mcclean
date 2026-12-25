package io.github.auborddulit.johnmcclean.tri

import android.content.Context
import android.util.Base64
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.auborddulit.johnmcclean.mail.Chiffre
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Lien
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.json.JSONException
import org.json.JSONObject

enum class Categorie { DEMARCHAGE, A_VERIFIER, NORMAL }

/** Qui a décidé de la catégorie. */
enum class Origine { TOUJOURS_GARDER, TOUJOURS_ECARTER, CONNU, IA }

/** Ce que l'utilisateur a répondu. Il passe avant la catégorie. */
enum class Avis { GARDER, ECARTER }

/** L'endroit où l'accueil range un mail. */
enum class Groupe { PAS_TRIE, A_TRIER, GARDE, ECARTE }

/** Un mail suivi par l'app. [categorie] est vide tant qu'il n'est pas trié. */
data class MailTrie(
    val uid: Long,
    val nom: String,
    val adresse: String,
    val objet: String,
    val recu: Long,
    val texte: String,
    val lien: Lien? = null,
    val categorie: Categorie? = null,
    val score: Double = 0.0,
    val raison: String = "",
    val origine: Origine? = null,
    val avis: Avis? = null,
    /** Déjà compté dans une notification du jour. */
    val annonce: Boolean = false,
    /** Quand Claude a refusé ce mail pour la dernière fois, ou 0. */
    val refuseLe: Long = 0,
    /** Rangé ailleurs ou supprimé : l'app ne le montre plus, mais garde l'avis donné, pour le rapport de tri. */
    val parti: Boolean = false,
) {
    /** Une offre dont l'IA n'est pas assez sûre ne serait pas déplacée : elle est à vérifier. */
    val affichee: Categorie?
        get() = if (categorie == Categorie.DEMARCHAGE && origine == Origine.IA && score < SEUIL) Categorie.A_VERIFIER else categorie

    val groupe: Groupe
        get() = when {
            avis == Avis.GARDER -> Groupe.GARDE
            avis == Avis.ECARTER -> Groupe.ECARTE
            categorie == null -> Groupe.PAS_TRIE
            categorie == Categorie.NORMAL -> Groupe.GARDE
            origine == Origine.TOUJOURS_ECARTER -> Groupe.ECARTE
            else -> Groupe.A_TRIER
        }

    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "MailTrie(…)"

    companion object {
        const val SEUIL = 0.9
    }
}

/** Une ligne de la base : seuls le numéro du mail et sa date sont lisibles, le reste est chiffré. */
@Entity(tableName = "tri")
data class LigneTri(@PrimaryKey val uid: Long, val recu: Long, val contenu: String)

/** Une adresse ou un domaine de « Toujours garder » ou de « Toujours écarter ». */
@Entity(tableName = "liste")
data class Expediteur(@PrimaryKey val valeur: String, val garder: Boolean)

@Dao
interface AccesTri {
    @Query("SELECT * FROM tri ORDER BY uid DESC") fun lignes(): List<LigneTri>
    @Query("SELECT COUNT(*) FROM tri") fun combien(): Int
    @Query("SELECT * FROM tri WHERE uid = :uid") fun ligne(uid: Long): LigneTri?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ecrire(lignes: List<LigneTri>)
    @Query("DELETE FROM tri WHERE uid IN (:uids)") fun effacer(uids: List<Long>)
    @Query("DELETE FROM tri") fun vider()

    @Query("SELECT * FROM liste ORDER BY valeur") fun expediteurs(): List<Expediteur>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ajouter(expediteur: Expediteur)
    @Query("DELETE FROM liste WHERE valeur = :valeur") fun retirer(valeur: String)
}

@Database(entities = [LigneTri::class, Expediteur::class], version = 1, exportSchema = false)
abstract class Base : RoomDatabase() {
    abstract fun acces(): AccesTri

    companion object {
        @Volatile private var unique: Base? = null

        fun ouvrir(contexte: Context): Base = unique ?: synchronized(this) {
            unique ?: Room.databaseBuilder(contexte.applicationContext, Base::class.java, "tri").build().also { unique = it }
        }
    }
}

/**
 * Les mails triés et les listes d'expéditeurs. Le contenu des mails est chiffré avec une clé à part,
 * elle-même rangée dans le [CoffreFort] : le coffre d'Android serait trop lent pour chaque mail.
 */
class Stock(private val base: AccesTri, private val coffre: CoffreFort) {

    fun mails(): List<MailTrie> = base.lignes().mapNotNull(::ouvrir)

    /** Faux si le téléphone n'a pas pu chiffrer : rien n'est alors gardé. */
    fun ecrire(mails: List<MailTrie>): Boolean = synchronized(verrou) {
        val lignes = mails.mapNotNull(::fermer)
        (lignes.size == mails.size).also { if (it) base.ecrire(lignes) }
    }

    /** Vrai si des mails gardés ne se déchiffrent plus (coffre d'Android remis à zéro). */
    fun illisible(): Boolean = mails().size != base.combien()

    /** Change un mail d'après son état actuel, pour ne pas écraser un choix fait entre-temps. */
    fun modifier(uid: Long, changement: (MailTrie) -> MailTrie) = synchronized(verrou) {
        base.ligne(uid)?.let(::ouvrir)?.let(changement)?.let(::fermer)?.let { base.ecrire(listOf(it)) }
        Unit
    }

    fun effacer(uids: Collection<Long>) = synchronized(verrou) { uids.chunked(500).forEach(base::effacer) }

    fun vider() = synchronized(verrou) { base.vider() }

    fun listes() = Listes(base.expediteurs())

    fun ajouter(expediteur: Expediteur) = base.ajouter(expediteur)

    fun retirer(valeur: String) = base.retirer(valeur)

    @Volatile private var cle: SecretKey? = null

    private companion object {
        /** Le même pour l'écran et les passages automatiques, qui écrivent chacun de leur côté. */
        val verrou = Any()
    }

    private fun cle(): SecretKey = cle ?: synchronized(verrou) {
        cle ?: run {
            val gardee = coffre.lire(CoffreFort.CLE_DES_MAILS)
            val octets = gardee?.let { Base64.decode(it, Base64.NO_WRAP) } ?: ByteArray(32).also {
                SecureRandom().nextBytes(it)
                // Une clé qu'on ne peut pas garder rendrait les mails illisibles au prochain lancement.
                if (!coffre.ecrire(CoffreFort.CLE_DES_MAILS, Base64.encodeToString(it, Base64.NO_WRAP))) {
                    throw GeneralSecurityException("coffre indisponible")
                }
            }
            SecretKeySpec(octets, "AES").also { cle = it }
        }
    }

    private fun fermer(m: MailTrie): LigneTri? {
        val contenu = JSONObject().put("nom", m.nom).put("adresse", m.adresse).put("objet", m.objet).put("texte", m.texte)
            .putOpt("lien", m.lien?.name).putOpt("categorie", m.categorie?.name).put("score", m.score).put("raison", m.raison)
            .putOpt("origine", m.origine?.name).putOpt("avis", m.avis?.name)
            .put("annonce", m.annonce).put("refuse", m.refuseLe).put("parti", m.parti)
        return Chiffre.fermer(::cle, "mail-${m.uid}", contenu.toString())?.let { LigneTri(m.uid, m.recu, it) }
    }

    private fun ouvrir(ligne: LigneTri): MailTrie? = try {
        Chiffre.ouvrir(::cle, "mail-${ligne.uid}", ligne.contenu)?.let(::JSONObject)?.let { o ->
            MailTrie(
                uid = ligne.uid, recu = ligne.recu, nom = o.getString("nom"), adresse = o.getString("adresse"),
                objet = o.getString("objet"), texte = o.getString("texte"),
                lien = Lien.entries.firstOrNull { it.name == o.optString("lien") },
                categorie = Categorie.entries.firstOrNull { it.name == o.optString("categorie") },
                score = o.getDouble("score"), raison = o.getString("raison"),
                origine = Origine.entries.firstOrNull { it.name == o.optString("origine") },
                avis = Avis.entries.firstOrNull { it.name == o.optString("avis") },
                annonce = o.optBoolean("annonce"), refuseLe = o.optLong("refuse"), parti = o.optBoolean("parti"),
            )
        }
    } catch (_: JSONException) {
        null
    }
}

/** « Toujours garder » et « Toujours écarter ». Une adresse exacte passe avant son domaine. */
class Listes(val expediteurs: List<Expediteur>) {
    private val choix = expediteurs.associate { it.valeur to it.garder }

    /** Vrai : toujours garder. Faux : toujours écarter. Null : pas dans les listes. */
    fun garder(adresse: String): Boolean? = adresse.lowercase().let { a ->
        if ('@' in a) choix[a] ?: choix[a.substringAfterLast('@')] else null
    }
}
