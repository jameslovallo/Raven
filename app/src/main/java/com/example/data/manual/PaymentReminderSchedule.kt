package com.example.data.manual

import com.example.data.model.AccountItem
import com.example.data.model.ReminderFrequency
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

data class ResolvedReminderSchedule(
  val anchorDate: LocalDate,
  val frequency: ReminderFrequency,
)

/** When to remind the user to review an account and update its balance. */
object PaymentReminderSchedule {
  val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

  fun resolveSchedule(
    account: AccountItem,
    today: LocalDate = LocalDate.now(),
  ): ResolvedReminderSchedule? {
    val frequency = account.reminderFrequency
    val anchor = account.reminderAnchorDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    if (frequency != null && anchor != null) {
      return ResolvedReminderSchedule(anchorDate = anchor, frequency = frequency)
    }
    val legacyDay = account.paymentDayOfMonth?.takeIf { it in 1..31 } ?: return null
    val month = YearMonth.from(today)
    val anchorDate = month.atDay(legacyDay.coerceAtMost(month.lengthOfMonth()))
    return ResolvedReminderSchedule(anchorDate = anchorDate, frequency = ReminderFrequency.MONTHLY)
  }

  /**
   * The most recent reminder date on or before [today], or null if the anchor date is still in
   * the future.
   */
  fun latestDueReminderDate(
    anchorDate: LocalDate,
    frequency: ReminderFrequency,
    today: LocalDate,
  ): LocalDate? {
    if (anchorDate.isAfter(today)) return null
    return when (frequency) {
      ReminderFrequency.DAILY -> today
      ReminderFrequency.WEEKLY -> {
        val weeksElapsed = ChronoUnit.DAYS.between(anchorDate, today) / 7L
        anchorDate.plusWeeks(weeksElapsed)
      }
      ReminderFrequency.MONTHLY -> {
        val anchorMonth = YearMonth.from(anchorDate)
        val todayMonth = YearMonth.from(today)
        val monthsElapsed = ChronoUnit.MONTHS.between(anchorMonth, todayMonth).coerceAtLeast(0L)
        val targetMonth = anchorMonth.plusMonths(monthsElapsed)
        val day = anchorDate.dayOfMonth.coerceAtMost(targetMonth.lengthOfMonth())
        val candidate = targetMonth.atDay(day)
        if (!candidate.isAfter(today)) {
          candidate
        } else {
          val previousMonth = anchorMonth.plusMonths((monthsElapsed - 1L).coerceAtLeast(0L))
          val previousDay = anchorDate.dayOfMonth.coerceAtMost(previousMonth.lengthOfMonth())
          previousMonth.atDay(previousDay)
        }
      }
    }
  }

  /**
   * Returns true when the account has a due reminder on or before [today] and its last updated
   * date falls strictly before that reminder date.
   */
  fun isAccountStale(
    account: AccountItem,
    today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Boolean {
    val schedule = resolveSchedule(account, today) ?: return false
    val dueDate = latestDueReminderDate(schedule.anchorDate, schedule.frequency, today) ?: return false
    if (account.updatedAtEpochMs <= 0L) return true
    val lastUpdatedDate =
      java.time.Instant.ofEpochMilli(account.updatedAtEpochMs).atZone(zoneId).toLocalDate()
    return lastUpdatedDate.isBefore(dueDate)
  }

  /**
   * The next reminder strictly after [now] for [anchorDate] repeating on [frequency] at [time].
   */
  fun nextReminder(
    anchorDate: LocalDate,
    frequency: ReminderFrequency,
    now: ZonedDateTime,
    time: LocalTime = DEFAULT_TIME,
  ): ZonedDateTime {
    val first = anchorDate.atTime(time).atZone(now.zone)
    if (first.isAfter(now)) return first

    return when (frequency) {
      ReminderFrequency.DAILY -> {
        val todayCandidate = now.toLocalDate().atTime(time).atZone(now.zone)
        if (todayCandidate.isAfter(now)) todayCandidate else todayCandidate.plusDays(1)
      }
      ReminderFrequency.WEEKLY -> {
        val weeksElapsed = ChronoUnit.DAYS.between(anchorDate, now.toLocalDate()) / 7L
        var candidate = anchorDate.plusWeeks(weeksElapsed).atTime(time).atZone(now.zone)
        if (!candidate.isAfter(now)) {
          candidate = anchorDate.plusWeeks(weeksElapsed + 1L).atTime(time).atZone(now.zone)
        }
        candidate
      }
      ReminderFrequency.MONTHLY -> {
        val anchorMonth = YearMonth.from(anchorDate)
        val nowMonth = YearMonth.from(now)
        val monthsElapsed = ChronoUnit.MONTHS.between(anchorMonth, nowMonth).coerceAtLeast(0L)
        for (offset in 0L..3L) {
          val targetMonth = anchorMonth.plusMonths(monthsElapsed + offset)
          val day = anchorDate.dayOfMonth.coerceAtMost(targetMonth.lengthOfMonth())
          val candidate = targetMonth.atDay(day).atTime(time).atZone(now.zone)
          if (candidate.isAfter(now)) return candidate
        }
        error("unreachable")
      }
    }
  }

  fun delayMillis(
    anchorDate: LocalDate,
    frequency: ReminderFrequency,
    now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
  ): Long = Duration.between(now, nextReminder(anchorDate, frequency, now)).toMillis()

  /**
   * The next reminder strictly after [now], on [dayOfMonth] at [time]. Days past the end of a short
   * month (e.g. 31 in February) fall on that month's last day.
   */
  fun nextReminder(
    dayOfMonth: Int,
    now: ZonedDateTime,
    time: LocalTime = DEFAULT_TIME,
  ): ZonedDateTime {
    require(dayOfMonth in 1..31) { "dayOfMonth must be 1..31" }
    var month = YearMonth.from(now)
    repeat(3) {
      val day = dayOfMonth.coerceAtMost(month.lengthOfMonth())
      val candidate = month.atDay(day).atTime(time).atZone(now.zone)
      if (candidate.isAfter(now)) return candidate
      month = month.plusMonths(1)
    }
    error("unreachable")
  }

  fun delayMillis(dayOfMonth: Int, now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())): Long =
    Duration.between(now, nextReminder(dayOfMonth, now)).toMillis()
}
