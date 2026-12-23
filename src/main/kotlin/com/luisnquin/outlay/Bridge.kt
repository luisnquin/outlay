package com.luisnquin.outlay

import android.Manifest.permission.DUMP
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

class Bridge : ContentProvider() {
    private val incoming get() = File(context!!.cacheDir, "incoming.json")

    override fun onCreate(): Boolean {
        Store.open(context!!)
        return true
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val path = uri.pathSegments
        val file = when {
            path == listOf("expenses") -> if (mode == "r") Store.file else incoming
            path.size == 2 && path[0] == "icons" && SLUG.matches(path[1]) -> Logos.custom(context!!, path[1]).also { Logos.expect(path[1]) }
            else -> throw FileNotFoundException(uri.toString())
        }
        file.parentFile?.mkdirs()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        context!!.enforceCallingPermission(DUMP, null)
        val result = when (method) {
            "import" -> {
                val items = parseExpenses(incoming.readText())
                incoming.delete()
                Store.upsert(items)
                "imported ${items.size}"
            }
            "remove" -> if (Store.remove(requireNotNull(arg))) "removed $arg" else "no expense $arg"
            else -> throw IllegalArgumentException(method)
        }
        return Bundle().apply { putString("result", result) }
    }

    override fun getType(uri: Uri): String? = null
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?): Int = 0
    override fun delete(uri: Uri, s: String?, a: Array<String>?): Int = 0
}
