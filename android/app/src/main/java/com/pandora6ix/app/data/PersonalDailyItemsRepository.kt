package com.pandora6ix.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.net.URLEncoder

@Serializable
private data class DailyItemPage(val items: List<DailyItem>, val nextCursor: String? = null)

@Serializable
private data class DeletedDailyItem(val id: String, val deleted: Boolean)

@Serializable
internal data class DailyItemWrite(
    val id: String,
    val date: String,
    val content: String,
    val done: Boolean,
    val endDate: String,
    val startMinute: Int?,
    val endMinute: Int?
) {
    constructor(item: DailyItem) : this(
        item.id, item.date, item.content, item.done, item.endDate, item.startMinute, item.endMinute
    )
}

/** Cloud source of truth for the signed-in account's home Todo items. */
class PersonalDailyItemsRepository(private val api: ApiClient) {
    private val path = "/personal-daily-items"

    suspend fun all(): List<DailyItem> {
        val result = mutableListOf<DailyItem>()
        var cursor: String? = null
        val seen = mutableSetOf<String>()
        do {
            val query = if (cursor == null) path else "$path?cursor=${URLEncoder.encode(cursor, "UTF-8")}"
            val page = api.get(query, DailyItemPage.serializer())
            result.addAll(page.items)
            cursor = page.nextCursor
            check(cursor == null || seen.add(cursor)) { "Repeated Todo cursor" }
        } while (cursor != null)
        return result
    }

    suspend fun refresh(store: DailyItemsStore): List<DailyItem> {
        var remote = all()
        if (!store.migrated) {
            for (local in pendingMigration(store.load(), remote)) create(local)
            remote = all()
            store.markMigrated()
        }
        store.save(remote)
        return remote
    }

    suspend fun save(item: DailyItem, exists: Boolean): DailyItem {
        val body = api.json.encodeToString(DailyItemWrite(item))
        return if (exists) api.put("$path/${item.id}", body, DailyItem.serializer())
        else api.post(path, body, DailyItem.serializer())
    }

    suspend fun delete(id: String) {
        api.delete("$path/$id", DeletedDailyItem.serializer())
    }

    private suspend fun create(item: DailyItem): DailyItem = save(item, exists = false)
}

internal fun pendingMigration(local: List<DailyItem>, remote: List<DailyItem>): List<DailyItem> {
    val remoteIds = remote.mapTo(mutableSetOf()) { it.id }
    return local.distinctBy { it.id }.filter { it.id !in remoteIds }
}
