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
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.auborddulit.johnmcclean.mail.Chiffre
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.Issue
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

/** L'endroit où l'accueil range un mail. [EN_ATTENTE] : à déplacer dès que possible, montré dans l'historique. */
enum class Groupe { PAS_TRIE, A_TRIER, GARDE, ECARTE, EN_ATTENTE }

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
    /** L'identifiant écrit dans le mail, ou vide. */
    val messageId: String = "",
    /** À déplacer dans le dossier de rangement. Jamais vrai en mode test. */
    val aRanger: Boolean = false,
) {
    /** Une offre dont l'IA n'est pas assez sûre n'est pas déplacée : elle est à vérifier. [seuil] est en pour cent. */
    fun affichee(seuil: Int): Categorie? =
        if (categorie == Categorie.DEMARCHAGE && origine == Origine.IA && score < seuil / 100.0) Categorie.A_VERIFIER else categorie

    val groupe: Groupe
        get() = when {
            avis == Avis.GARDER -> Groupe.GARDE
            aRanger -> Groupe.EN_ATTENTE
            avis == Avis.ECARTER -> Groupe.ECARTE
            categorie == null -> Groupe.PAS_TRIE
            categorie == Categorie.NORMAL -> Groupe.GARDE
            origine == Origine.TOUJOURS_ECARTER -> Groupe.ECARTE
            else -> Groupe.A_TRIER
        }

    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "MailTrie(…)"

    internal fun versJson(): JSONObject =
        JSONObject().put("nom", nom).put("adresse", adresse).put("objet", objet).put("texte", texte)
            .putOpt("lien", lien?.name).putOpt("categorie", categorie?.name).put("score", score).put("raison", raison)
            .putOpt("origine", origine?.name).putOpt("avis", avis?.name)
            .put("annonce", annonce).put("refuse", refuseLe).put("parti", parti).put("message-id", messageId).put("a-ranger", aRanger)

    internal companion object {
        fun depuisJson(uid: Long, recu: Long, o: JSONObject) = MailTrie(
            uid = uid, recu = recu, nom = o.getString("nom"), adresse = o.getString("adresse"),
            objet = o.getString("objet"), texte = o.getString("texte"),
            lien = Lien.entries.firstOrNull { it.name == o.optString("lien") },
            categorie = Categorie.entries.firstOrNull { it.name == o.optString("categorie") },
            score = o.getDouble("score"), raison = o.getString("raison"),
            origine = Origine.entries.firstOrNull { it.name == o.optString("origine") },
            avis = Avis.entries.firstOrNull { it.name == o.optString("avis") },
            annonce = o.optBoolean("annonce"), refuseLe = o.optLong("refuse"), parti = o.optBoolean("parti"),
            messageId = o.optString("message-id"), aRanger = o.optBoolean("a-ranger"),
        )
    }
}

/** Un mail que l'app a déplacé : où il est, pour pouvoir le remettre. */
data class Deplacement(
    val id: Long,
    val quand: Long,
    val mail: MailTrie,
    val dossier: String,
    /** Son numéro dans [dossier], ou null si le serveur ne l'a pas dit. */
    val uid: Long?,
    val validite: Long,
    /** Revenu dans la boîte de réception. */
    val remis: Boolean = false,
    /** Déjà compté dans une notification du jour, ou déplacé par l'utilisateur lui-même. */
    val annonce: Boolean = false,
) {
    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "Deplacement(…)"
}

/** Une ligne de la base : seuls le numéro du mail et sa date sont lisibles, le reste est chiffré. */
@Entity(tableName = "tri")
data class LigneTri(@PrimaryKey val uid: Long, val recu: Long, val contenu: String)

/** Un déplacement : seuls son numéro et sa date sont lisibles, le reste est chiffré. */
@Entity(tableName = "deplacement")
data class LigneDeplacement(@PrimaryKey val id: Long, val quand: Long, val contenu: String)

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

    @Query("SELECT * FROM deplacement ORDER BY id DESC") fun deplacements(): List<LigneDeplacement>
    @Query("SELECT * FROM deplacement WHERE id = :id") fun deplacement(id: Long): LigneDeplacement?
    @Query("SELECT MAX(id) FROM deplacement") fun dernierDeplacement(): Long?
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ecrireDeplacement(ligne: LigneDeplacement)
    @Query("DELETE FROM deplacement WHERE id = :id") fun effacerDeplacement(id: Long)
    @Query("DELETE FROM deplacement WHERE quand < :avant") fun effacerDeplacementsAvant(avant: Long)
    @Query("DELETE FROM deplacement") fun viderDeplacements()

    /** Le mail quitte la liste et entre dans l'historique d'un seul coup, même si le téléphone s'éteint. */
    @Transaction
    fun deplacer(uid: Long, ligne: LigneDeplacement) { ecrireDeplacement(ligne); effacer(listOf(uid)) }

    /** Le retour, lui aussi d'un seul coup. [deplacement] est null pour effacer la trace. */
    @Transaction
    fun remettre(id: Long, deplacement: LigneDeplacement?, mail: LigneTri?) {
        if (deplacement == null) effacerDeplacement(id) else ecrireDeplacement(deplacement)
        if (mail != null) ecrire(listOf(mail))
    }

    @Query("SELECT * FROM liste ORDER BY valeur") fun expediteurs(): List<Expediteur>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun ajouter(expediteur: Expediteur)
    @Query("DELETE FROM liste WHERE valeur = :valeur") fun retirer(valeur: String)
}

@Database(entities = [LigneTri::class, Expediteur::class, LigneDeplacement::class], version = 2, exportSchema = false)
abstract class Base : RoomDatabase() {
    abstract fun acces(): AccesTri

    companion object {
        /** La version 0.1.15 et les précédentes n'avaient pas d'historique. Le tri et les listes restent. */
        internal val VERS_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(
                "CREATE TABLE IF NOT EXISTS `deplacement` (`id` INTEGER NOT NULL, `quand` INTEGER NOT NULL, `contenu` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
        }

        @Volatile private var unique: Base? = null

        fun ouvrir(contexte: Context): Base = unique ?: synchronized(this) {
            unique ?: Room.databaseBuilder(contexte.applicationContext, Base::class.java, "tri").addMigrations(VERS_2).build().also { unique = it }
        }
    }
}

/**
 * Les mails triés et les listes d'expéditeurs. Le contenu des mails est chiffré avec une clé à part,
 * elle-même rangée dans le [CoffreFort] : le coffre d'Android serait trop lent pour chaque mail.
 */
class Stock(private val base: AccesTri, private val coffre: CoffreFort) {

    fun mails(): List<MailTrie> = base.lignes().mapNotNull(::ouvrir)

    fun mail(uid: Long): MailTrie? = base.ligne(uid)?.let(::ouvrir)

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

    /** Oublie les mails de la boîte de réception. L'historique reste. */
    fun vider() = synchronized(verrou) { base.vider() }

    /** La boîte n'est plus la même : l'historique ne vaut plus rien non plus. */
    fun toutVider() = synchronized(verrou) { base.vider(); base.viderDeplacements() }

    /** Du plus récent au plus ancien. */
    fun deplacements(): List<Deplacement> = base.deplacements().mapNotNull(::ouvrir)

    fun deplacement(id: Long): Deplacement? = base.deplacement(id)?.let(::ouvrir)

    /** Le mail [uid] vient d'arriver dans [dossier]. Le compte rendu part de son état actuel. */
    fun noterDeplacement(uid: Long, quand: Long, dossier: String, la: Issue.Arrive) = synchronized(verrou) {
        val mail = base.ligne(uid)?.let(::ouvrir) ?: return@synchronized
        val trace = Deplacement(
            (base.dernierDeplacement() ?: 0) + 1, quand, mail.copy(aRanger = false, messageId = la.messageId), dossier, la.uid, la.validite,
            annonce = mail.annonce || mail.avis != null,
        )
        fermer(trace)?.let { base.deplacer(uid, it) }
        Unit
    }

    /** Le mail est revenu dans la boîte de réception, sous la forme [mail], ou null si son nouveau numéro est inconnu. */
    fun noterRetour(id: Long, mail: MailTrie?, garderTrace: Boolean) = synchronized(verrou) {
        val trace = if (garderTrace) deplacement(id)?.copy(remis = true)?.let(::fermer) else null
        if (trace != null || !garderTrace) base.remettre(id, trace, mail?.let(::fermer))
    }

    fun annoncer(deplacement: Deplacement) = synchronized(verrou) {
        deplacement(deplacement.id)?.copy(annonce = true)?.let(::fermer)?.let(base::ecrireDeplacement)
        Unit
    }

    fun oublierDeplacementsAvant(quand: Long) = synchronized(verrou) { base.effacerDeplacementsAvant(quand) }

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

    private fun fermer(m: MailTrie): LigneTri? =
        Chiffre.fermer(::cle, "mail-${m.uid}", m.versJson().toString())?.let { LigneTri(m.uid, m.recu, it) }

    private fun ouvrir(ligne: LigneTri): MailTrie? = lisible {
        Chiffre.ouvrir(::cle, "mail-${ligne.uid}", ligne.contenu)?.let { MailTrie.depuisJson(ligne.uid, ligne.recu, JSONObject(it)) }
    }

    private fun fermer(d: Deplacement): LigneDeplacement? {
        val contenu = JSONObject().put("mail", d.mail.versJson()).put("mail-uid", d.mail.uid).put("recu", d.mail.recu)
            .put("dossier", d.dossier).putOpt("uid", d.uid).put("validite", d.validite).put("remis", d.remis).put("annonce", d.annonce)
        return Chiffre.fermer(::cle, "deplacement-${d.id}", contenu.toString())?.let { LigneDeplacement(d.id, d.quand, it) }
    }

    private fun ouvrir(ligne: LigneDeplacement): Deplacement? = lisible {
        Chiffre.ouvrir(::cle, "deplacement-${ligne.id}", ligne.contenu)?.let(::JSONObject)?.let { o ->
            Deplacement(
                ligne.id, ligne.quand, MailTrie.depuisJson(o.getLong("mail-uid"), o.getLong("recu"), o.getJSONObject("mail")),
                o.getString("dossier"), if (o.has("uid")) o.getLong("uid") else null, o.getLong("validite"),
                o.getBoolean("remis"), o.getBoolean("annonce"),
            )
        }
    }

    private fun <T> lisible(lecture: () -> T?): T? = try { lecture() } catch (_: JSONException) { null }
}

/** « Toujours garder » et « Toujours écarter ». Une adresse exacte passe avant son domaine. */
class Listes(val expediteurs: List<Expediteur>) {
    private val choix = expediteurs.associate { it.valeur to it.garder }

    /** Vrai : toujours garder. Faux : toujours écarter. Null : pas dans les listes. */
    fun garder(adresse: String): Boolean? = adresse.lowercase().let { a ->
        if ('@' in a) choix[a] ?: choix[a.substringAfterLast('@')] else null
    }
}
