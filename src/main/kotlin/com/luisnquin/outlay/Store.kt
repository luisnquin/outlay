package com.luisnquin.outlay

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object Store {
    var expenses by mutableStateOf(emptyList<Expense>())
        private set

    lateinit var file: File
        private set

    fun open(context: Context) {
        file = File(context.filesDir, "expenses.json")
        if (file.exists()) expenses = parseExpenses(AtomicFile(file).readFully().decodeToString()) else save(emptyList())
    }

    @Synchronized
    fun upsert(items: List<Expense>) = save((expenses.associateBy { it.id } + items.associateBy { it.id }).values.toList())

    @Synchronized
    fun remove(id: String): Boolean {
        val rest = expenses.filter { it.id != id }
        return (rest.size < expenses.size).also { if (it) save(rest) }
    }

    private fun save(next: List<Expense>) {
        val atomic = AtomicFile(file)
        val out = atomic.startWrite()
        try {
            out.write(next.toJson().encodeToByteArray())
            atomic.finishWrite(out)
        } catch (e: Exception) {
            atomic.failWrite(out)
            throw e
        }
        expenses = next
    }
}
