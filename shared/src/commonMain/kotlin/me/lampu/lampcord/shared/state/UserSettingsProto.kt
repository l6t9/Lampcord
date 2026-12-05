package me.lampu.lampcord.shared.state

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
    val bytes = runCatching { Base64.decode(base64.trim()) }.getOrNull() ?: return null
    return decodeGuildFoldersFromSettings(bytes)
}

private const val FIELD_GUILD_FOLDERS = 14

private fun decodeGuildFoldersFromSettings(settings: ByteArray): GuildFolderSettings? {
    val top = fields(settings)
    val foldersField = top.firstOrNull { it.number == FIELD_GUILD_FOLDERS && it.wire == 2 } ?: return null
    val message = foldersField.payload ?: return null
    val outFolders = mutableListOf<GuildFolder>()
    val outPositions = mutableListOf<String>()

    for (field in fields(message)) {
        when (field.number) {
            1 -> {
                val payload = field.payload ?: continue
                val folder = readFolder(payload)
                if (folder.guildIds.isEmpty()) continue
                // A lone server with no id is just a position entry in the rail.
                // Keep it as a folder entry with null id so existing rail code renders it as a guild.
                outFolders.add(
                    GuildFolder(
                        id = folder.id?.let { JsonPrimitive(it) },
                        guild_ids = folder.guildIds.map { JsonPrimitive(it) },
                        name = folder.name,
                        color = folder.color
                    )
                )
            }
            2 -> outPositions.addAll(fixed64s(field).map { it.toULong().toString() })
            else -> {}
        }
    }

    val positions = if (outPositions.isNotEmpty()) {
        outPositions
    } else {
        outFolders.flatMap { f -> f.guild_ids.mapNotNull { el -> (el as? kotlinx.serialization.json.JsonPrimitive)?.content } }
    }
    return GuildFolderSettings(folders = outFolders, positions = positions)
}

private data class RawFolder(
    val id: String?,
    val name: String?,
    val color: Int?,
    val guildIds: List<String>
)

private fun readFolder(message: ByteArray): RawFolder {
    var id: String? = null
    var name: String? = null
    var color: Int? = null
    val guildIds = mutableListOf<String>()

    for (field in fields(message)) {
        when (field.number) {
            1 -> guildIds.addAll(fixed64s(field).map { it.toULong().toString() })
            2 -> {
                val wrapped = wrappedField(field)
                val v = wrapped?.varintValue
                if (v != null) id = v.toULong().toString()
            }
            3 -> {
                val wrapped = wrappedField(field)
                val p = wrapped?.payload
                if (p != null) {
                    val s = runCatching { p.decodeToString() }.getOrNull()
                    if (!s.isNullOrEmpty()) name = s
                }
            }
            4 -> {
                val wrapped = wrappedField(field)
                val v = wrapped?.varintValue
                if (v != null) color = v.toInt()
            }
            else -> {}
        }
    }
    return RawFolder(id = id, name = name, color = color, guildIds = guildIds)
}

private fun wrappedField(field: ProtoField): ProtoField? {
    val payload = field.payload ?: return null
    return fields(payload).firstOrNull { it.number == 1 }
}

private fun fixed64s(field: ProtoField): List<ULong> {
    val payload = field.payload
    return if (payload != null) {
        // packed fixed64 values
        val out = ArrayList<ULong>(payload.size / 8)
        var i = 0
        while (i + 8 <= payload.size) {
            var v: ULong = 0u
            for (j in 0 until 8) {
                v = v or ((payload[i + j].toULong() and 0xffu) shl (8 * j))
            }
            out.add(v)
            i += 8
        }
        out
    } else {
        field.fixed64Value?.let { listOf(it) } ?: emptyList()
    }
}

private data class ProtoField(
    val number: Int,
    val wire: Int,
    val payload: ByteArray? = null,
    val varintValue: ULong? = null,
    val fixed64Value: ULong? = null,
)

private fun fields(buf: ByteArray): List<ProtoField> {
    val out = mutableListOf<ProtoField>()
    var pos = 0
    while (pos < buf.size) {
        val keyStart = pos
        val key = readVarint(buf, pos) ?: break
        pos = key.next
        val wire = (key.value and 7u).toInt()
        val number = (key.value shr 3).toInt()
        when (wire) {
            0 -> {
                val v = readVarint(buf, pos) ?: break
                pos = v.next
                out.add(ProtoField(number = number, wire = wire, varintValue = v.value))
            }
            1 -> {
                if (pos + 8 > buf.size) break
                var v: ULong = 0u
                for (j in 0 until 8) v = v or ((buf[pos + j].toULong() and 0xffu) shl (8 * j))
                pos += 8
                out.add(ProtoField(number = number, wire = wire, fixed64Value = v))
            }
            2 -> {
                val lenV = readVarint(buf, pos) ?: break
                pos = lenV.next
                val len = lenV.value.toInt()
                if (len < 0 || pos + len > buf.size) break
                val payload = buf.copyOfRange(pos, pos + len)
                pos += len
                out.add(ProtoField(number = number, wire = wire, payload = payload))
            }
            5 -> {
                if (pos + 4 > buf.size) break
                pos += 4
                out.add(ProtoField(number = number, wire = wire))
            }
            else -> break
        }
        if (pos == keyStart) break
    }
    return out
}

private data class VarintRead(val value: ULong, val next: Int)

private fun readVarint(buf: ByteArray, start: Int): VarintRead? {
    var value: ULong = 0u
    var shift = 0
    var pos = start
    while (pos < buf.size && shift < 64) {
        val b = buf[pos++].toInt() and 0xff
        value = value or ((b.toULong() and 0x7fu) shl shift)
        if ((b and 0x80) == 0) return VarintRead(value, pos)
        shift += 7
    }
    return null
}
