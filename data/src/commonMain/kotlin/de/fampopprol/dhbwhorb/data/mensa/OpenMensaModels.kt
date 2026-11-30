/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.mensa

import kotlinx.serialization.Serializable

/**
 * JSON DTO for `/api/v2/canteens/{id}/days`.
 */
@Serializable
data class OpenMensaDayDto(
    val date: String,
    val closed: Boolean
)

/**
 * JSON DTO for `prices` inside an OpenMensa meal object.
 * Note: OpenMensa v2 uses plural keys (`students`, `employees`, `pupils`, `others`), all nullable.
 */
@Serializable
data class OpenMensaPricesDto(
    val students: Double? = null,
    val employees: Double? = null,
    val pupils: Double? = null,
    val others: Double? = null
)

/**
 * JSON DTO for `/api/v2/canteens/{id}/days/{date}/meals`.
 */
@Serializable
data class OpenMensaMealDto(
    val id: Long,
    val name: String,
    val category: String = "",
    val prices: OpenMensaPricesDto = OpenMensaPricesDto(),
    val notes: List<String> = emptyList()
)
