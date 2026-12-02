/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.storage.database

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection

/**
 * Runs a block of DAO calls as one database transaction.
 *
 * Exists for writes that span several statements and several DAOs, where a reader must see either
 * all of it or none of it. Replacing a week of the timetable is the case that needed it: delete
 * the week, then insert lecture by lecture. Without a transaction, anything reading in between —
 * the timetable screen, the widget, the change monitor — saw a week cut off part-way. Dualis lists
 * a week row by row, so the inserts run in time order and a half-written week looked exactly like
 * "only the morning lectures".
 */
interface TransactionRunner {
    suspend fun <R> inTransaction(block: suspend () -> R): R

    companion object {
        /** No transaction at all — for tests whose DAOs are in-memory fakes. */
        val Direct: TransactionRunner = object : TransactionRunner {
            override suspend fun <R> inTransaction(block: suspend () -> R): R = block()
        }
    }
}

/**
 * [TransactionRunner] on the real database.
 *
 * DAO calls made inside [block] run on the transaction's connection; an exception rolls the
 * whole block back.
 */
class RoomTransactionRunner(private val database: AppDatabase) : TransactionRunner {
    override suspend fun <R> inTransaction(block: suspend () -> R): R =
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction { block() }
        }
}
