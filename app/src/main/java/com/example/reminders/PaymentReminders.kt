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
import com.example.data.model.InstitutionItem
import com.example.data.model.ReminderFrequency
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Schedules a "sync your balance" reminder per manual account with a reminder date & cadence. */
object PaymentReminders {
  const val EXTRA_OPEN_MANUAL_ACCOUNT = "com.example.extra.OPEN_MANUAL_ACCOUNT"
  private const val CHANNEL_ID = "payment_reminders"
  private const val KEY_ACCOUNT_ID = "account_id"
  private const val KEY_ACCOUNT_NAME = "account_name"
  private const val KEY_ANCHOR_DATE = "anchor_date"
  private const val KEY_FREQUENCY = "frequency"
  private const val KEY_DAY = "day"

  private fun workName(accountId: String) = "payment_reminder_$accountId"

  fun schedule(
    context: Context,
    account: AccountItem,
    institutionName: String,
    replace: Boolean = true,
  ) {
    val schedule = PaymentReminderSchedule.resolveSchedule(account)
    if (schedule == null) {
      cancel(context, account.id)
      return
    }
    enqueue(
      context = context,
      accountId = account.id,
      name = account.accountLabel.ifBlank { institutionName },
      anchorDate = schedule.anchorDate,
      frequency = schedule.frequency,
      policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
    )
  }

  /** Makes sure every manual account with a schedule has a pending reminder (app start/import). */
  fun syncAll(
    context: Context,
    accounts: List<AccountItem>,
    institutions: List<InstitutionItem>,
  ) {
    val nameById = institutions.associate { it.id to it.name }
    accounts.forEach { account ->
      schedule(context, account, nameById[account.institutionId] ?: "Account", replace = false)
    }
  }

  fun cancel(context: Context, accountId: String) {
    WorkManager.getInstance(context).cancelUniqueWork(workName(accountId))
  }

  internal fun enqueue(
    context: Context,
    accountId: String,
    name: String,
    anchorDate: LocalDate,
    frequency: ReminderFrequency,
    policy: ExistingWorkPolicy,
  ) {
    val delayMs =
      PaymentReminderSchedule.delayMillis(anchorDate = anchorDate, frequency = frequency)
        .coerceAtLeast(1_000L)
    val request =
      OneTimeWorkRequestBuilder<PaymentReminderWorker>()
        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
        .setInputData(
          workDataOf(
            KEY_ACCOUNT_ID to accountId,
            KEY_ACCOUNT_NAME to name,
            KEY_ANCHOR_DATE to anchorDate.toString(),
            KEY_FREQUENCY to frequency.name,
          )
        )
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(workName(accountId), policy, request)
  }

  fun canPostNotifications(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

  internal fun showNotification(context: Context, accountId: String, name: String) {
    if (!canPostNotifications(context)) return
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL_ID, "Balance reminders", NotificationManager.IMPORTANCE_DEFAULT)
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
        .setContentTitle("Sync $name")
        .setContentText("Tap to open the account and update your balance.")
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
      showNotification(applicationContext, accountId, name)

      val anchorStr = inputData.getString(KEY_ANCHOR_DATE)
      val freqStr = inputData.getString(KEY_FREQUENCY)
      val anchor = anchorStr?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
      val freq = freqStr?.let { runCatching { ReminderFrequency.valueOf(it) }.getOrNull() }

      if (anchor != null && freq != null) {
        enqueue(
          context = applicationContext,
          accountId = accountId,
          name = name,
          anchorDate = anchor,
          frequency = freq,
          policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
        )
      } else {
        val legacyDay = inputData.getInt(KEY_DAY, 0)
        if (legacyDay in 1..31) {
          val today = LocalDate.now()
          val nextMonth = java.time.YearMonth.from(today)
          val anchorFallback = nextMonth.atDay(legacyDay.coerceAtMost(nextMonth.lengthOfMonth()))
          enqueue(
            context = applicationContext,
            accountId = accountId,
            name = name,
            anchorDate = anchorFallback,
            frequency = ReminderFrequency.MONTHLY,
            policy = ExistingWorkPolicy.APPEND_OR_REPLACE,
          )
        }
      }
      return Result.success()
    }
  }
}
