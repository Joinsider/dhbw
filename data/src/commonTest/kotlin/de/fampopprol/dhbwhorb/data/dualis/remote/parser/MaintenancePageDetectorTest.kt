/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote.parser

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MaintenancePageDetectorTest {

    /**
     * The welcome page as Dualis served it before the holidays: it announces a maintenance window
     * in advance and carries the login form. It must keep reading as an ordinary page, so that a
     * wrong password is still reported as a wrong password.
     */
    private val welcomePageWithAnnouncement = """
        <form name="cn_loginForm" action="/scripts/mgrqispi.dll" method="post"><input type="hidden" name="PRGNAME" value="LOGINCHECK"></form>
        <h1>Herzlich willkommen bei der Dualen Hochschule Baden-W&uuml;rttemberg!</h1>
        <br><h3>Geplante Wartungspause &uuml;ber die Feiertage</h3>
        <br>Dieser Dienst wird zum Schutz der IT-Systeme der DHBW &uuml;ber die Feiertage planm&auml;&szlig;ig abgeschaltet:
        <br>&nbsp;&nbsp;&nbsp;vom 23.12.2026, 16:00 Uhr, bis 28.12.2026, vormittags
        <br>&nbsp;&nbsp;&nbsp;vom 30.12.2026, 16:00 Uhr, bis 04.01.2027, vormittags
        <br>Ihre DHBW-IT
        <br><h3>Scheduled maintenance over the Holidays</h3>
        <br>To protect DHBW's IT systems, this service will be switched off as planned over the holidays:
        <br>&nbsp;&nbsp;&nbsp;from 23 December 2026, 4 pm, until the morning of 28 December 2026
        <br>Your DHBW-IT
    """.trimIndent()

    @Test
    fun theWelcomePageWithAnnouncedMaintenance_isNotDetected() {
        assertFalse(MaintenancePageDetector.looksLikeMaintenance(welcomePageWithAnnouncement))
    }

    @Test
    fun aGermanMaintenanceHeading_isDetected() {
        assertTrue(MaintenancePageDetector.looksLikeMaintenance("<h1>Wartungsarbeiten</h1>"))
    }

    @Test
    fun aPresentTenseUnavailableSentence_isDetectedAcrossHtmlEntities() {
        assertTrue(
            MaintenancePageDetector.looksLikeMaintenance("<p>Dualis ist derzeit nicht verf&uuml;gbar</p>")
        )
    }

    @Test
    fun anEnglishServiceUnavailablePage_isDetected() {
        assertTrue(MaintenancePageDetector.looksLikeMaintenance("<title>Service Unavailable</title>"))
    }

    @Test
    fun aSwitchedOffNotice_isDetected() {
        assertTrue(
            MaintenancePageDetector.looksLikeMaintenance("<p>This service is currently switched off</p>")
        )
    }

    @Test
    fun matchingIgnoresLetterCaseAndLineBreaksInsideAPhrase() {
        // Capitals, a tag and a newline between the words: the text still reads as one phrase.
        assertTrue(
            MaintenancePageDetector.looksLikeMaintenance("<div>DERZEIT<br/>NICHT\n VERF&Uuml;GBAR</div>")
        )
    }

    @Test
    fun aNormalTimetablePage_isNotDetected() {
        val timetable = """
            <html><head><title>Stundenplan</title></head><body>
            <table class="timetable"><tr><th>Montag</th></tr>
            <tr><td>Mathematik II, Raum 3.04, Prof. Muster</td></tr></table>
            </body></html>
        """.trimIndent()

        assertFalse(MaintenancePageDetector.looksLikeMaintenance(timetable))
    }

    @Test
    fun anEmptyPage_isNotDetected() {
        assertFalse(MaintenancePageDetector.looksLikeMaintenance(""))
    }
}
