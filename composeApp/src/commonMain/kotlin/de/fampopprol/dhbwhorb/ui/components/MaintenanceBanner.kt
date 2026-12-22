/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.domain.model.ServiceStatus
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.maintenance_announced_body_from
import de.fampopprol.dhbwhorb.resources.maintenance_announced_body_range
import de.fampopprol.dhbwhorb.resources.maintenance_announced_title
import de.fampopprol.dhbwhorb.resources.maintenance_body
import de.fampopprol.dhbwhorb.resources.maintenance_body_until
import de.fampopprol.dhbwhorb.resources.maintenance_title
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource

/**
 * A notice above the content while Dualis is in maintenance or has a maintenance announced.
 *
 * Renders nothing for [ServiceStatus.Available]. The server's message is shown as plain text only,
 * never as a link.
 */
@Composable
fun MaintenanceBanner(status: ServiceStatus, modifier: Modifier = Modifier) {
    when (status) {
        ServiceStatus.Available -> Unit

        is ServiceStatus.Maintenance -> {
            val body = status.message
                ?: status.untilEpochMillis?.let { stringResource(Res.string.maintenance_body_until, formatTime(it)) }
                ?: stringResource(Res.string.maintenance_body)
            BannerSurface(
                title = stringResource(Res.string.maintenance_title),
                body = body,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = modifier
            )
        }

        is ServiceStatus.Announced -> {
            val until = status.untilEpochMillis
            val body = status.message
                ?: if (until != null) {
                    stringResource(
                        Res.string.maintenance_announced_body_range,
                        formatTime(status.fromEpochMillis),
                        formatTime(until)
                    )
                } else {
                    stringResource(Res.string.maintenance_announced_body_from, formatTime(status.fromEpochMillis))
                }
            BannerSurface(
                title = stringResource(Res.string.maintenance_announced_title),
                body = body,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun BannerSurface(
    title: String,
    body: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("maintenanceBanner"),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Build,
                contentDescription = null,
                modifier = Modifier.padding(end = 12.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** `dd.MM., HH:mm` in the system time zone, zero-padded. */
private fun formatTime(epochMillis: Long): String {
    val local: LocalDateTime = Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return "${local.day.pad()}.${local.month.ordinal.plus(1).pad()}., ${local.hour.pad()}:${local.minute.pad()}"
}

private fun Int.pad(): String = toString().padStart(2, '0')
