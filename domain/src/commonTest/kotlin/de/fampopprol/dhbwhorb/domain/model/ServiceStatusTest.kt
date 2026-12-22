/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ServiceStatusTest {

    @Test
    fun onlyMaintenance_isUnderMaintenance() {
        assertFalse(ServiceStatus.Available.isUnderMaintenance)
        assertFalse(ServiceStatus.Announced(1L, 2L, "soon").isUnderMaintenance)
        assertTrue(ServiceStatus.Maintenance(untilEpochMillis = null, message = null, detected = true).isUnderMaintenance)
        assertTrue(ServiceStatus.Maintenance(untilEpochMillis = 2L, message = "now", detected = false).isUnderMaintenance)
    }

    /** The store deduplicates by equality, so equal statuses must compare equal. */
    @Test
    fun equality_isByValue() {
        assertEquals(ServiceStatus.Announced(1L, null, null), ServiceStatus.Announced(1L, null, null))
        assertEquals(ServiceStatus.Maintenance(2L, "m", false), ServiceStatus.Maintenance(2L, "m", false))
        assertNotEquals(ServiceStatus.Maintenance(2L, "m", false), ServiceStatus.Maintenance(2L, "m", true))
    }
}
