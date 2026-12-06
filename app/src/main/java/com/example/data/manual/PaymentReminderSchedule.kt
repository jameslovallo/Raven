package com.example.data.manual

import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** When to remind the user to open a manual account's website on its payment day. */
object PaymentReminderSchedule {
  val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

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
    java.time.Duration.between(now, nextReminder(dayOfMonth, now)).toMillis()
}
