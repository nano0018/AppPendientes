package com.dacif.pendientes.android

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dacif.pendientes.PendientesController
import com.dacif.pendientes.PendientesStore
import java.io.File
import java.util.concurrent.TimeUnit

class PendientesApplication : Application() {
    /** Una sola instancia por proceso: la usan la actividad, el worker y los receivers. */
    val controller: PendientesController by lazy {
        PendientesController(
            store = PendientesStore(File(filesDir, "pendientes.json").path),
            scheduler = AndroidReminderScheduler(this),
            secrets = KeystoreSecretStore(this),
        )
    }

    override fun onCreate() {
        super.onCreate()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "sync-pendientes",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }
}

val Context.controller: PendientesController
    get() = (applicationContext as PendientesApplication).controller

/** Sincronización periódica en segundo plano (cada ~2 h, con red). */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.controller
        if (c.estado.value.ajustes.url.isBlank()) return Result.success()
        // Si falla la descarga se reintenta en el siguiente ciclo; el error queda visible en la app.
        c.sincronizar()
        return Result.success()
    }
}
