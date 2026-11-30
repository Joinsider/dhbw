/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.mensa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.formatEuroPrice
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.mensa_allergens
import de.fampopprol.dhbwhorb.resources.mensa_diet_beef
import de.fampopprol.dhbwhorb.resources.mensa_diet_fish
import de.fampopprol.dhbwhorb.resources.mensa_diet_pork
import de.fampopprol.dhbwhorb.resources.mensa_diet_poultry
import de.fampopprol.dhbwhorb.resources.mensa_diet_vegan
import de.fampopprol.dhbwhorb.resources.mensa_diet_vegetarian
import de.fampopprol.dhbwhorb.resources.mensa_nutrition
import de.fampopprol.dhbwhorb.resources.mensa_price_employees
import de.fampopprol.dhbwhorb.resources.mensa_price_others
import de.fampopprol.dhbwhorb.resources.mensa_price_pupils
import de.fampopprol.dhbwhorb.resources.mensa_price_students
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MensaMealCard(
    meal: MensaMeal,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(meal.id) { mutableStateOf(false) }
    val hasDetails = meal.allergens.isNotEmpty() ||
        meal.nutritionInfo != null ||
        meal.prices.employees != null ||
        meal.prices.others != null ||
        meal.prices.pupils != null

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasDetails) Modifier.clickable { expanded = !expanded } else Modifier
            ),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = meal.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )

                Column(horizontalAlignment = Alignment.End) {
                    val primaryPrice = meal.prices.students ?: meal.prices.others ?: meal.prices.employees
                    if (primaryPrice != null) {
                        Text(
                            text = formatEuroPrice(primaryPrice),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (hasDetails) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (meal.dietTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    meal.dietTags.forEach { tag ->
                        DietTagChip(tag = tag)
                    }
                }
            }

            AnimatedVisibility(visible = expanded && hasDetails) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider()

                    val priceEntries = buildList {
                        meal.prices.students?.let { add(stringResource(Res.string.mensa_price_students) to it) }
                        meal.prices.employees?.let { add(stringResource(Res.string.mensa_price_employees) to it) }
                        meal.prices.pupils?.let { add(stringResource(Res.string.mensa_price_pupils) to it) }
                        meal.prices.others?.let { add(stringResource(Res.string.mensa_price_others) to it) }
                    }
                    if (priceEntries.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            priceEntries.forEach { (label, amount) ->
                                Text(
                                    text = "$label: ${formatEuroPrice(amount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (meal.allergens.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(Res.string.mensa_allergens),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = meal.allergens.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val nutrition = meal.nutritionInfo
                    if (nutrition != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(Res.string.mensa_nutrition),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = nutrition,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DietTagChip(tag: MensaDietTag) {
    val label = when (tag) {
        MensaDietTag.VEGAN -> stringResource(Res.string.mensa_diet_vegan)
        MensaDietTag.VEGETARIAN -> stringResource(Res.string.mensa_diet_vegetarian)
        MensaDietTag.POULTRY -> stringResource(Res.string.mensa_diet_poultry)
        MensaDietTag.PORK -> stringResource(Res.string.mensa_diet_pork)
        MensaDietTag.BEEF -> stringResource(Res.string.mensa_diet_beef)
        MensaDietTag.FISH -> stringResource(Res.string.mensa_diet_fish)
    }
    val (containerColor, contentColor) = when (tag) {
        MensaDietTag.VEGAN -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        MensaDietTag.VEGETARIAN -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
