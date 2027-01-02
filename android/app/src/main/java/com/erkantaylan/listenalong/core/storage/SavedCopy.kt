package com.erkantaylan.listenalong.core.storage

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The last answer of one endpoint, for a first paint at once and for offline.
 * Each record says whose it is ([key]: the server and the account), so another
 * server's or account's copy is never shown. Anything unreadable reads as none.
 */
class SavedCopy<T>(private val store: TextStore, serializer: KSerializer<T>) {
    @Serializable
    data class Record<T>(val key: String, val savedAt: Long, val value: T)

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val record = Record.serializer(serializer)

    fun read(key: String): Record<T>? =
        store.read()?.let { raw -> runCatching { json.decodeFromString(record, raw) }.getOrNull() }?.takeIf { it.key == key }

    fun write(key: String, value: T, now: Long) {
        runCatching { store.write(json.encodeToString(record, Record(key, now, value))) }
    }
}
