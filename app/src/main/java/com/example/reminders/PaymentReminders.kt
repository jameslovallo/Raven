package com.example.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.manual.PaymentReminderSchedule
import com.example.data.model.AccountItem
import com.example.data.model.SyncProvider
import java.util.concurrent.TimeUnit

/** Schedules a monthly "check your balance" reminder per manual account with a payment day. */
object PaymentReminders {
  const val EXTRA_OPEN_MANUAL_ACCOUNT = "com.example.extra.OPEN_MANUAL_ACCOUNT"
  private const val CHANNEL_ID = "payment_reminders"
  private const val KEY_ACCOUNT_ID = "account_id"
  private const val KEY_ACCOUNT_NAME = "account_name"
  private const val KEY_DAY = "day"

  private fun workName(accountId: String) = "payment_reminder_$accountId"

  fun schedule(context: Context, account: AccountItem, replace: Boolean = true) {
    val day = account.paymentDayOfMonth
    if (account.provider != SyncProvider.MANUAL || day == null) {
      cancel(context, account.id)
      return
    }
    enqueue(
      context,
      account.id,
      account.accountLabel.ifBlank { account.institutionName },
      day,
      if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
    )
  }

  /** Makes sure every manual account with a payment day has a pending reminder (app start/import). */
  fun syncAll(context: Context, accounts: List<AccountItem>) {
    accounts.forEach { schedule(context, it, replace = false) }
  }

  fun cancel(context: Context, accountId: String) {
    WorkManager.getInstance(context).cancelUniqueWork(workName(accountId))
  }

  internal fun enqueue(
    context: Context,
    accountId: String,
    name: String,
    day: Int,
    policy: ExistingWorkPolicy,
  ) {
    val request =
      OneTimeWorkRequestBuilder<PaymentReminderWorker>()
        .setInitialDelay(PaymentReminderSchedule.delayMillis(day), TimeUnit.MILLISECONDS)
        .setInputData(workDataOf(KEY_ACCOUNT_ID to accountId, KEY_ACCOUNT_NAME to name, KEY_DAY to day))
        .build()
    WorkManager.getInstance(context)
      .enqueueUniqueWork(
        workName(accountId),
        policy,
        request,
      )
  }

  fun canPostNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

  internal fun showNotification(context: Context, accountId: String, name: String) {
    if (!canPostNotifications(context)) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL_ID, "Payment reminders", NotificationManager.IMPORTANCE_DEFAULT)
    )
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_MANUAL_ACCOUNT, accountId)
      }
    val pending =
      PendingIntent.getActivity(
        context,
        accountId.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle("$name payment day")
        .setContentText("Tap to open the website and update your balance.")
        .setContentIntent(pending)
        .setAutoCancel(true)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(accountId.hashCode(), notification) }
  }

  class PaymentReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
      val accountId = inputData.getString(KEY_ACCOUNT_ID) ?: return Result.failure()
      val name = inputData.getString(KEY_ACCOUNT_NAME).orEmpty().ifBlank { "Account" }
      val day = inputData.getInt(KEY_DAY, 0)
      showNotification(applicationContext, accountId, name)
      // Queue next month's reminder behind this one (APPEND so this running work isn't cancelled).
      if (day in 1..31) {
        enqueue(applicationContext, accountId, name, day, ExistingWorkPolicy.APPEND_OR_REPLACE)
      }
      return Result.success()
    }
  }
}
