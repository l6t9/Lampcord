package me.lampu.lampcord.shared.state

import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.lampu.lampcord.shared.settings.Settings

@Serializable
data class DmCategory(
    val id: String,
    var name: String,
    val channelIds: MutableList<String> = mutableListOf(),
    var collapsed: Boolean = false
)

class DmCategoriesStore(private val json: Json) {
    val categories = mutableStateListOf<DmCategory>()

    init {
        load()
    }

    private fun load() {
        try {
            val stored = Settings.shared.dmCategoriesJson
            if (stored.isNotBlank()) {
                categories.clear()
                categories.addAll(json.decodeFromString<List<DmCategory>>(stored))
            }
        } catch (_: Exception) {
        }
    }

    fun addCategory(name: String, channelId: String? = null): DmCategory {
        val category = DmCategory(
            id = kotlin.random.Random.nextLong().toString(),
            name = name.trim(),
            channelIds = channelId?.let { mutableListOf(it) } ?: mutableListOf()
        )
        categories.add(category)
        persist()
        return category
    }

    fun removeCategory(id: String) {
        if (categories.removeAll { it.id == id }) persist()
    }

    fun renameCategory(id: String, name: String) {
        val idx = categories.indexOfFirst { it.id == id }
        if (idx < 0) return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        categories[idx] = categories[idx].copy(name = trimmed)
        persist()
    }

    fun toggleCollapsed(id: String) {
        val idx = categories.indexOfFirst { it.id == id }
        if (idx < 0) return
        val cat = categories[idx]
        categories[idx] = cat.copy(collapsed = !cat.collapsed)
        persist()
    }

    fun addChannelToCategory(categoryId: String, channelId: String) {
        categories.forEachIndexed { index, category ->
            if (category.channelIds.contains(channelId)) {
                categories[index] = category.copy(channelIds = category.channelIds.filterNot { it == channelId }.toMutableList())
            }
        }
        val idx = categories.indexOfFirst { it.id == categoryId }
        if (idx < 0) {
            persist()
            return
        }
        val cat = categories[idx]
        if (!cat.channelIds.contains(channelId)) {
            categories[idx] = cat.copy(channelIds = (cat.channelIds + channelId).toMutableList())
        }
        persist()
    }

    fun removeChannelFromCategory(categoryId: String, channelId: String) {
        val idx = categories.indexOfFirst { it.id == categoryId }
        if (idx < 0) return
        val cat = categories[idx]
        if (cat.channelIds.remove(channelId)) {
            categories[idx] = cat.copy(channelIds = cat.channelIds.toMutableList())
            persist()
        }
    }

    fun removeChannel(channelId: String) {
        var changed = false
        categories.forEachIndexed { index, category ->
            if (category.channelIds.contains(channelId)) {
                categories[index] = category.copy(channelIds = category.channelIds.filterNot { it == channelId }.toMutableList())
                changed = true
            }
        }
        if (changed) persist()
    }

    fun categoryForChannel(channelId: String): DmCategory? = categories.firstOrNull { channelId in it.channelIds }

    private fun persist() {
        Settings.shared.dmCategoriesJson = json.encodeToString(categories.toList())
    }
}
