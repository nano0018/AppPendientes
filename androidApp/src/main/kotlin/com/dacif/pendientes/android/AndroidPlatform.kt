package com.dacif.pendientes.android

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dacif.pendientes.MAX_RECORDATORIOS
import com.dacif.pendientes.ReminderScheduler
import com.dacif.pendientes.SecretStore
import kotlinx.datetime.Instant
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val CANAL = "pendientes"

/** Recordatorios con AlarmManager (no requiere el permiso de alarmas exactas; puede variar unos minutos). */
class AndroidReminderScheduler(private val ctx: Context) : ReminderScheduler {
    private val alarmas = ctx.getSystemService(AlarmManager::class.java)

    private fun intent(id: String, idx: Int, title: String = "", body: String = ""): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java)
            .setData(Uri.parse("pendientes://recordatorio/${Uri.encode(id)}/$idx"))
            .putExtra("titulo", title)
            .putExtra("cuerpo", body)
            .putExtra("notifId", id.hashCode())
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    override fun schedule(id: String, title: String, body: String, times: List<Instant>) {
        times.take(MAX_RECORDATORIOS).forEachIndexed { idx, t ->
            alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.toEpochMilliseconds(), intent(id, idx, title, body))
        }
    }

    override fun cancel(id: String) {
        repeat(MAX_RECORDATORIOS) { alarmas.cancel(intent(id, it)) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        crearCanal(ctx)
        val abrir = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setColor(0xFF2B5FA8.toInt())
            .setContentTitle(i.getStringExtra("titulo") ?: "Pendiente")
            .setContentText(i.getStringExtra("cuerpo"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(i.getIntExtra("notifId", 0), n)
    }
}

fun crearCanal(ctx: Context) {
    ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CANAL, "Recordatorios de pendientes", NotificationManager.IMPORTANCE_HIGH),
    )
}

/** Tras reiniciar el teléfono las alarmas se pierden: se reprograman todas. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) ctx.controller.reprogramarTodo()
    }
}

/** Guarda la clave privada cifrada con una clave AES que vive en el Android Keystore (no exportable). */
class KeystoreSecretStore(ctx: Context) : SecretStore {
    private val prefs = ctx.getSharedPreferences("secretos", Context.MODE_PRIVATE)
    private val alias = "pendientes-clave-privada"

    private fun claveMaestra(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun save(privateKeyPem: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, claveMaestra()) }
        val ct = c.doFinal(privateKeyPem.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP))
            .putString("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
            .apply()
    }

    override fun load(): String? = runCatching {
        val iv = Base64.decode(prefs.getString("iv", null) ?: return null, Base64.NO_WRAP)
        val ct = Base64.decode(prefs.getString("ct", null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, claveMaestra(), GCMParameterSpec(128, iv))
        }
        c.doFinal(ct).toString(Charsets.UTF_8)
    }.getOrNull()

    override fun clear() {
        prefs.edit().clear().apply()
    }
}
