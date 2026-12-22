/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.components

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * desktopTest, like `GradeCardTest`: the fallback texts are localised resources, and pinning the
 * locale and the time zone needs JVM APIs.
 */
@OptIn(ExperimentalTestApi::class)
class MaintenanceBannerTest {

    private lateinit var originalLocale: Locale
    private lateinit var originalZone: TimeZone

    /** 2026-12-23 16:00 and 2026-12-28 12:00 in Berlin. */
    private val from = 1_798_038_000_000L
    private val until = 1_798_455_600_000L

    @BeforeTest
    fun pin() {
        originalLocale = Locale.getDefault()
        originalZone = TimeZone.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
    }

    @AfterTest
    fun restore() {
        Locale.setDefault(originalLocale)
        TimeZone.setDefault(originalZone)
    }

    @Test
    fun available_showsNothing() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Available) }

        onNodeWithTag("maintenanceBanner").assertDoesNotExist()
    }

    @Test
    fun maintenance_showsTheFlagsMessage() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Maintenance(until, "Back on Monday.", detected = false)) }

        onNodeWithText("Dualis is under maintenance").assertIsDisplayed()
        onNodeWithText("Back on Monday.").assertIsDisplayed()
    }

    @Test
    fun maintenance_withoutMessage_showsTheEnd() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Maintenance(until, null, detected = false)) }

        onNodeWithText("Expected until 28.12., 12:00. You are seeing the last saved data.").assertIsDisplayed()
    }

    @Test
    fun detectedMaintenance_showsTheGeneralText() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Maintenance(null, null, detected = true)) }

        onNodeWithText("Dualis cannot be reached right now. You are seeing the last saved data.").assertIsDisplayed()
    }

    @Test
    fun announced_showsTheFlagsMessage() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Announced(from, until, "Over Christmas.")) }

        onNodeWithText("Scheduled Dualis maintenance").assertIsDisplayed()
        onNodeWithText("Over Christmas.").assertIsDisplayed()
    }

    @Test
    fun announced_withoutMessage_showsTheWindow() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Announced(from, until, null)) }

        onNodeWithText("Dualis will be unavailable from 23.12., 16:00 until 28.12., 12:00.").assertIsDisplayed()
    }

    @Test
    fun announced_withoutEnd_showsTheStart() = runComposeUiTest {
        setContent { MaintenanceBanner(ServiceStatus.Announced(from, null, null)) }

        onNodeWithText("Dualis will be unavailable from 23.12., 16:00.").assertIsDisplayed()
    }
}
