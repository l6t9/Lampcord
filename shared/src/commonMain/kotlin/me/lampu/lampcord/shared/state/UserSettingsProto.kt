package me.lampu.lampcord.shared.state

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import me.lampu.lampcord.shared.model.GuildFolder
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class GuildFolderSettings(
    val folders: List<GuildFolder>,
    val positions: List<String>
)

@OptIn(ExperimentalEncodingApi::class)
fun decodeGuildFoldersProto(base64: String): GuildFolderSettings? {
    if (base64.isBlank()) return null
    val bytes = runCatching { Base64.decode(base64) }.getOrNull() ?: return null
    val folders = mutableListOf<GuildFolder>()
    val positions = mutableListOf<String>()
    val r = Reader(bytes)
    while (r.hasNext()) {
        val (field, wire) = r.key() ?: return GuildFolderSettings(folders, positions)
        if (field == 14 && wire == 2) {
            val msg = r.bytes() ?: return GuildFolderSettings(folders, positions)
            val folder = readFolder(msg) ?: continue
            if (folder.guildIds.isEmpty()) continue
            positions.addAll(folder.guildIds)
            // A lone server with no id is just a position entry in the rail (requiem keeps as Guild entry).
            if (folder.id == null && folder.guildIds.size == 1) {
                folders.add(
                    GuildFolder(
                        id = null,
                        guild_ids = folder.guildIds.map { JsonPrimitive(it) },
                        name = folder.name,
                        color = folder.color
                    )
                )
            } else {
                folders.add(
                    GuildFolder(
                        id = folder.id?.let { JsonPrimitive(it.toString()) },
                        guild_ids = folder.guildIds.map { JsonPrimitive(it) },
                        name = folder.name,
                        color = folder.color
                    )
                )
            }
        } else {
            if (!r.skip(wire)) return GuildFolderSettings(folders, positions)
        }
    }
    return GuildFolderSettings(folders = folders, positions = positions)
}

private data class RawFolder(
    val id: Long?,
    val name: String?,
    val color: Int?,
    val guildIds: List<String>
)

private fun readFolder(buf: ByteArray): RawFolder? {
    val r = Reader(buf)
    var id: Long? = null
    var hasId = false
    var name: String? = null
    var color: Int? = null
    val guildIds = mutableListOf<String>()
    while (r.hasNext()) {
        val (field, wire) = r.key() ?: break
        when {
            field == 1 && wire == 1 -> {
                val v = r.fixed64() ?: return null
                id = v.toLong()
                hasId = true
            }
            field == 2 && wire == 2 -> name = r.bytes()?.decodeToString()
            field == 3 && wire == 0 -> color = (r.varint() ?: return null).toInt()
            field == 4 && wire == 1 -> {
                val v = r.fixed64() ?: return null
                guildIds.add(v.toULong().toString())
            }
            else -> if (!r.skip(wire)) return null
        }
    }
    return RawFolder(
        id = if (hasId) id else null,
        name = name,
        color = color,
        guildIds = guildIds
    )
}

private class Reader(private val buf: ByteArray) {
    private var pos: Int = 0
    fun hasNext(): Boolean = pos < buf.size

    fun key(): Pair<Int, Int>? {
        val v = varint() ?: return null
        return (v shr 3).toInt() to (v and 7uL).toInt()
    }

    fun varint(): ULong? {
        var value: ULong = 0u
        var shift = 0
        while (pos < buf.size && shift < 64) {
            val b = buf[pos++].toInt() and 0xff
            value = value or ((b.toULong() and 0x7fuL) shl shift)
            if ((b and 0x80) == 0) return value
            shift += 7
        }
        return null
    }

    fun fixed64(): ULong? {
        if (pos + 8 > buf.size) return null
        var v: ULong = 0u
        for (i in 0 until 8) {
            v = v or ((buf[pos + i].toULong() and 0xffuL) shl (8 * i))
        }
        pos += 8
        return v
    }

    fun bytes(): ByteArray? {
        val len = varint()?.toInt() ?: return null
        if (len < 0 || pos + len > buf.size) return null
        val out = buf.copyOfRange(pos, pos + len)
        pos += len
        return out
    }

    fun skip(wire: Int): Boolean {
        return when (wire) {
            0 -> { varint() != null }
            1 -> { if (pos + 8 > buf.size) false else { pos += 8; true } }
            2 -> { bytes() != null }
            5 -> { if (pos + 4 > buf.size) false else { pos += 4; true } }
            else -> false
        }
    }
}
