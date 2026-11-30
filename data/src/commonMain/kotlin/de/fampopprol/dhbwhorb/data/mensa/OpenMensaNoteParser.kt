/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.mensa

import de.fampopprol.dhbwhorb.domain.mensa.MensaDietTag
import de.fampopprol.dhbwhorb.domain.mensa.MensaMeal
import de.fampopprol.dhbwhorb.domain.mensa.MensaMealPrice

/**
 * Result of splitting OpenMensa `notes` into structured dietary tags, allergens/additives, and
 * formatted nutrition text.
 */
data class ParsedMealNotes(
    val dietTags: List<MensaDietTag>,
    val allergens: List<String>,
    val nutritionInfo: String?
)

object OpenMensaNoteParser {

    fun parse(notes: List<String>): ParsedMealNotes {
        val dietTags = LinkedHashSet<MensaDietTag>()
        val allergens = mutableListOf<String>()
        val nutritionBlocks = mutableListOf<String>()

        for (rawNote in notes) {
            val trimmed = rawNote.trim()
            if (trimmed.isEmpty()) continue

            if (isNutritionNote(trimmed)) {
                val normalized = trimmed
                    .lineSequence()
                    .map { line -> line.replace('\u2003', ' ').trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
                if (normalized.isNotEmpty()) {
                    nutritionBlocks.add(normalized)
                }
                continue
            }

            when (trimmed.lowercase()) {
                "vegan" -> dietTags.add(MensaDietTag.VEGAN)
                "vegetarisch" -> dietTags.add(MensaDietTag.VEGETARIAN)
                "geflügel" -> dietTags.add(MensaDietTag.POULTRY)
                "schwein" -> dietTags.add(MensaDietTag.PORK)
                "rind" -> dietTags.add(MensaDietTag.BEEF)
                "fisch" -> dietTags.add(MensaDietTag.FISH)
                else -> allergens.add(trimmed)
            }
        }

        return ParsedMealNotes(
            dietTags = dietTags.toList(),
            allergens = allergens,
            nutritionInfo = nutritionBlocks.takeIf { it.isNotEmpty() }?.joinToString("\n\n")
        )
    }

    private fun isNutritionNote(note: String): Boolean {
        val lower = note.lowercase()
        return lower.startsWith("nährwerte") || note.contains('\n')
    }
}

fun OpenMensaMealDto.toDomain(): MensaMeal {
    val parsed = OpenMensaNoteParser.parse(notes)
    return MensaMeal(
        id = id,
        name = name.trim(),
        category = category.trim(),
        prices = MensaMealPrice(
            students = prices.students,
            employees = prices.employees,
            pupils = prices.pupils,
            others = prices.others
        ),
        dietTags = parsed.dietTags,
        allergens = parsed.allergens,
        nutritionInfo = parsed.nutritionInfo
    )
}
