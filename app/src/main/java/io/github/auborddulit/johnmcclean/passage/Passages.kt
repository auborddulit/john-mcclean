package io.github.auborddulit.johnmcclean.passage

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.auborddulit.johnmcclean.mail.CoffreFort
import io.github.auborddulit.johnmcclean.tri.Base
import io.github.auborddulit.johnmcclean.tri.Bilan
import io.github.auborddulit.johnmcclean.tri.ReglagesTri
import io.github.auborddulit.johnmcclean.tri.Stock
import io.github.auborddulit.johnmcclean.tri.Trieur
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Les passages automatiques, confiés à Android : pas de service permanent. */
class Passages(private val contexte: Context, private val reglages: ReglagesPassages = ReglagesPassages(contexte)) {

    /** Prévoit les passages s'ils ne le sont pas déjà. Sans boîte mail, les arrête. */
    fun assurer(connecte: Boolean) {
        val travaux = WorkManager.getInstance(contexte)
        if (connecte) travaux.enqueueUniquePeriodicWork(NOM, ExistingPeriodicWorkPolicy.KEEP, demande()) else travaux.cancelUniqueWork(NOM)
    }

    /** Repart de zéro : la fréquence a changé, ou une panne qui espaçait les passages est finie. */
    fun relancer() {
        WorkManager.getInstance(contexte)
            .enqueueUniquePeriodicWork(NOM, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, demande())
    }

    internal fun demande(maintenant: ZonedDateTime = ZonedDateTime.now()): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<Passage>(reglages.frequence.minutes, TimeUnit.MINUTES)
            .setInitialDelay(premier(maintenant).toMinutes(), TimeUnit.MINUTES)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            // Après un échec : 15 min, puis 30 min, 1 h, 2 h… et au plus 5 h (la limite d'Android).
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

    /** Une fois par jour, passer un peu avant la notification, pour qu'elle soit à jour. */
    private fun premier(maintenant: ZonedDateTime): Duration {
        if (reglages.frequence != Frequence.JOUR) return Duration.ofMinutes(reglages.frequence.minutes)
        val voulu = maintenant.toLocalDate().atTime(reglages.heure).atZone(maintenant.zone).minusMinutes(AVANCE)
        return Duration.between(maintenant, if (voulu > maintenant) voulu else voulu.plusDays(1))
    }

    private companion object {
        const val NOM = "passage"
        const val AVANCE = 30L
    }
}

/** Un passage, app ouverte ou fermée. Android le relance plus tard, de plus en plus tard, s'il échoue. */
class Passage(contexte: Context, parametres: WorkerParameters) : CoroutineWorker(contexte, parametres) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val coffre = CoffreFort(applicationContext)
        val stock = Stock(Base.ouvrir(applicationContext).acces(), coffre)
        val bilan = Trieur(applicationContext, stock, coffre, ReglagesTri(applicationContext)).passer(automatique = true) {}
        // Rattrape une notification manquée, et remet l'alarme si Android l'a perdue.
        Rappel(applicationContext).verifier()
        suite(bilan)
    }

    internal companion object {
        fun suite(bilan: Bilan): Result = if (bilan.enPanne) Result.retry() else Result.success()
    }
}
