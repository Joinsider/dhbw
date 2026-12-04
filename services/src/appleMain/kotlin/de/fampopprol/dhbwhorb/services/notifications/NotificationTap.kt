/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.services.notifications

/**
 * How a tapped notification says where it leads, on iOS and macOS.
 *
 * The category is the marker: the two dispatchers file a timetable change under
 * [CHANGE_CATEGORY], and Swift's notification delegate asks [opensChangeHistory] when the user
 * taps one. Lecture reminders are planned by `AppleLectureReminderScheduler` without this category,
 * so a tapped reminder just opens the app. Defined once here so the dispatchers and Swift cannot
 * disagree on the string.
 */
object NotificationTap {
    const val CHANGE_CATEGORY = "LECTURE_CHANGE"

    fun opensChangeHistory(categoryIdentifier: String): Boolean = categoryIdentifier == CHANGE_CATEGORY
}
