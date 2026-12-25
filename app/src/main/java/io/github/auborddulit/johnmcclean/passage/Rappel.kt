package io.github.auborddulit.johnmcclean.passage

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.auborddulit.johnmcclean.MainActivity
import io.github.auborddulit.johnmcclean.R
import io.github.auborddulit.johnmcclean.enProbleme
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.mail.ResultatConnexion
import io.github.auborddulit.johnmcclean.textes
import io.github.auborddulit.johnmcclean.tri.Base
import io.github.auborddulit.johnmcclean.tri.Categorie
import io.github.auborddulit.johnmcclean.tri.Groupe
import io.github.auborddulit.johnmcclean.tri.MailTrie
import io.github.auborddulit.johnmcclean.tri.PanneIa
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.Stock
import io.github.auborddulit.kit.base.R as KitR
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.concurrent.thread

/**
 * La notification du jour. Elle raconte les derniers passages, sans se connecter : une alarme d'Android
 * n'a que quelques secondes. Seulement des chiffres : elle peut s'afficher sur l'écran verrouillé.
 */
class Rappel(
    private val contexte: Context,
    private val stock: Stock,
    private val tri: ReglagesTri,
    private val reglages: ReglagesPassages = ReglagesPassages(contexte),
    private val maintenant: () -> Long = System::currentTimeMillis,
) {
    constructor(contexte: Context) :
        this(contexte, Stock(Base.ouvrir(contexte).acces(), CoffreFort(contexte)), ReglagesTri(contexte))

    private fun ici(): ZonedDateTime = Instant.ofEpochMilli(maintenant()).atZone(ZoneId.systemDefault())

    /** Prévient si l'heure est passée, puis prévoit la fois suivante. */
    fun verifier() = synchronized(UN_SEUL) {
        val prevue = reglages.prochaine
        // Un téléphone éteint le vendredi soir et rallumé le dimanche attend le lundi.
        if (reglages.prevenir == true && prevue != 0L && maintenant() >= prevue && ici().dayOfWeek in reglages.jours) prevenir()
        programmer()
    }

    /** Prévoit la prochaine notification, ou retire celle qui était prévue. */
    fun programmer() {
        val prochaine = reglages.prochaineApres(ici())?.toInstant()?.toEpochMilli() ?: 0
        reglages.prochaine = prochaine
        val alarmes = contexte.getSystemService(AlarmManager::class.java)
        fun alarme(numero: Int) = PendingIntent.getBroadcast(
            contexte, numero, Intent(contexte, RappelRecepteur::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (prochaine == 0L) return repeat(2) { alarmes.cancel(alarme(it)) }
        // L'une sonne à dix minutes près quand le téléphone est réveillé, l'autre passe même s'il dort, mais parfois
        // très en retard. La première arrivée prévient et repousse les deux. L'heure exacte demanderait une autorisation de plus.
        alarmes.setWindow(AlarmManager.RTC_WAKEUP, prochaine, DIX_MINUTES, alarme(0))
        alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prochaine, alarme(1))
    }

    private fun prevenir() {
        if (bloquee(contexte)) return
        val nouveaux = stock.mails().filter { it.groupe == Groupe.A_TRIER && !it.annonce && !it.parti }
        val arret = arret()
        if (nouveaux.isEmpty() && arret == null) return
        val (titre, texte) = message(nouveaux, arret)
        afficher(titre, texte)
        nouveaux.forEach { mail -> stock.modifier(mail.uid) { it.copy(annonce = true) } }
    }

    private fun message(nouveaux: List<MailTrie>, arret: String?): Pair<String, String> {
        val r = contexte.resources
        val combien = r.getQuantityString(R.plurals.notif_nouveaux, nouveaux.size, nouveaux.size)
        if (arret != null) {
            return r.getString(R.string.notif_arret) to
                if (nouveaux.isEmpty()) r.getString(R.string.notif_arret_texte, arret) else r.getString(R.string.notif_arret_et_mails, arret, combien)
        }
        val demarchages = nouveaux.count { it.affichee == Categorie.DEMARCHAGE }
        val aVerifier = nouveaux.size - demarchages
        return combien to listOfNotNull(
            if (demarchages > 0) r.getQuantityString(R.plurals.notif_demarchages, demarchages, demarchages) else null,
            if (aVerifier > 0) r.getString(R.string.notif_a_verifier, aVerifier) else null,
        ).joinToString(" · ")
    }

    /** Pourquoi le tri est arrêté, ou null. Une coupure passagère ne compte qu'au bout de quelques heures. */
    private fun arret(): String? {
        val bilan = tri.bilan
        val passagere = bilan.connexion in CONNEXION_PASSAGERE || bilan.ia == PanneIa.DEBORDEE || bilan.ia == PanneIa.SANS_RESEAU
        if (passagere && maintenant() - tri.enPanneDepuis < PATIENCE) return null
        return when {
            bilan.connexion != null -> contexte.getString(textes(bilan.connexion.enProbleme()).first)
            bilan.dossiersPossibles.isNotEmpty() -> contexte.getString(R.string.notif_envoyes)
            // Un seul mail refusé n'arrête pas le tri des autres.
            bilan.ia != null && bilan.ia != PanneIa.DEMANDE_REFUSEE -> contexte.getString(textes(bilan.ia).first)
            else -> null
        }
    }

    @SuppressLint("MissingPermission") // vérifiée par bloquee()
    private fun afficher(titre: String, texte: String) {
        creerCanal(contexte)
        val ouvrir = PendingIntent.getActivity(
            contexte, 0, Intent(contexte, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(contexte, CANAL)
            .setSmallIcon(R.drawable.ic_trait)
            .setColor(ContextCompat.getColor(contexte, KitR.color.kit_sarcelle))
            .setContentTitle(titre).setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(ouvrir).setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(contexte).notify(NUMERO, notification)
    }

    companion object {
        private val UN_SEUL = Any()
        const val CANAL = "jour"
        private const val NUMERO = 1
        private const val DIX_MINUTES = 10 * 60_000L
        private const val PATIENCE = 3 * 3_600_000L
        private val CONNEXION_PASSAGERE =
            setOf(ResultatConnexion.SERVEUR_INTROUVABLE, ResultatConnexion.SERVEUR_MUET, ResultatConnexion.AUTRE_ERREUR)

        private fun creerCanal(contexte: Context) = NotificationManagerCompat.from(contexte).createNotificationChannel(
            NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(contexte.getString(R.string.notif_jour)).build(),
        )

        private fun autorisee(contexte: Context) = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(contexte, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** Vrai si Android empêche la notification de s'afficher. */
        fun bloquee(contexte: Context): Boolean {
            val gestion = NotificationManagerCompat.from(contexte)
            return !autorisee(contexte) || !gestion.areNotificationsEnabled() ||
                gestion.getNotificationChannelCompat(CANAL)?.importance == NotificationManagerCompat.IMPORTANCE_NONE
        }

        /** L'app est ouverte : la notification n'a plus rien à apprendre. */
        fun retirer(contexte: Context) = NotificationManagerCompat.from(contexte).cancel(NUMERO)
    }
}

/** L'alarme du jour. Android efface les alarmes au redémarrage : elle est alors remise ici. */
class RappelRecepteur : BroadcastReceiver() {
    override fun onReceive(contexte: Context, intention: Intent) {
        val attente = goAsync()
        thread { try { Rappel(contexte.applicationContext).verifier() } finally { attente.finish() } }
    }
}
