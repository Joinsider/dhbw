/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardBalance
import de.fampopprol.dhbwhorb.domain.mensa.MensaCardError
import de.fampopprol.dhbwhorb.domain.mensa.formatMilliEuro
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.cancel
import de.fampopprol.dhbwhorb.resources.mensa_card_balance_placeholder
import de.fampopprol.dhbwhorb.resources.mensa_card_clear
import de.fampopprol.dhbwhorb.resources.mensa_card_enable_nfc
import de.fampopprol.dhbwhorb.resources.mensa_card_id
import de.fampopprol.dhbwhorb.resources.mensa_card_last_transaction
import de.fampopprol.dhbwhorb.resources.mensa_card_nfc_disabled
import de.fampopprol.dhbwhorb.resources.mensa_card_scan
import de.fampopprol.dhbwhorb.resources.mensa_card_scanned_at
import de.fampopprol.dhbwhorb.resources.mensa_card_scanning_hint
import de.fampopprol.dhbwhorb.resources.mensa_card_scanning_title
import de.fampopprol.dhbwhorb.resources.mensa_card_title
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MensaCardBanner(
    nfcAvailability: NfcAvailability,
    cardBalance: MensaCardBalance?,
    isScanning: Boolean,
    cardError: MensaCardError?,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onClearBalance: () -> Unit,
    onOpenNfcSettings: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (nfcAvailability == NfcAvailability.UNAVAILABLE) return

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mensaCardBanner"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CreditCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(Res.string.mensa_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (cardBalance != null) {
                    IconButton(onClick = onClearBalance) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(Res.string.mensa_card_clear)
                        )
                    }
                }
            }

            if (cardBalance != null) {
                Text(
                    text = formatMilliEuro(cardBalance.balanceMilliEuro),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                val lastTx = cardBalance.lastTransactionMilliEuro
                if (lastTx != null && lastTx > 0) {
                    Text(
                        text = stringResource(
                            Res.string.mensa_card_last_transaction,
                            formatMilliEuro(lastTx)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = stringResource(
                        Res.string.mensa_card_scanned_at,
                        formatScanTimestamp(cardBalance.scannedAt)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (cardBalance.cardId.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.mensa_card_id, cardBalance.cardId),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = stringResource(Res.string.mensa_card_balance_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (cardError != null && cardError !is MensaCardError.Cancelled) {
                Text(
                    text = cardError.toUserMessage(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (nfcAvailability == NfcAvailability.DISABLED) {
                Text(
                    text = stringResource(Res.string.mensa_card_nfc_disabled),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onOpenNfcSettings != null) {
                    OutlinedButton(onClick = onOpenNfcSettings) {
                        Text(text = stringResource(Res.string.mensa_card_enable_nfc))
                    }
                }
            } else {
                Button(
                    onClick = onStartScan,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Nfc,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(Res.string.mensa_card_scan))
                }
            }
        }
    }

    if (isScanning) {
        AlertDialog(
            onDismissRequest = onCancelScan,
            icon = {
                Icon(
                    imageVector = Icons.Default.Nfc,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(text = stringResource(Res.string.mensa_card_scanning_title))
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LoadingIndicator(modifier = Modifier.size(40.dp))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(Res.string.mensa_card_scanning_hint),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onCancelScan) {
                    Text(text = stringResource(Res.string.cancel))
                }
            }
        )
    }
}

private fun formatScanTimestamp(dt: LocalDateTime): String {
    val day = dt.day.toString().padStart(2, '0')
    val month = dt.month.number.toString().padStart(2, '0')
    val hour = dt.hour.toString().padStart(2, '0')
    val minute = dt.minute.toString().padStart(2, '0')
    return "$day.$month.${dt.year}, $hour:$minute"
}
