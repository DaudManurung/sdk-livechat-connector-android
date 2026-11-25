package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.ChatComponent
import com.imi.dolphin.livechat.model.ConfirmationAction
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber

/**
 * Misahin teks bot dari blok JSON `{"components":[...]}` yang nempel di dalamnya.
 *
 * - Blok lengkap  -> di-parse jadi [ChatComponent], dibuang dari teks.
 * - Blok belum lengkap (lagi streaming) -> dibuang dari teks, component kosong, biar JSON mentah gak sempat tampil.
 * - Bukan JSON valid / bukan blok components -> teks dibiarkan apa adanya.
 */
internal object ChatComponentParser {

    data class Result(val text: String?, val components: List<ChatComponent>)

    private val START = Regex("""\{\s*"components"\s*:""")

    fun split(raw: String?): Result {
        if (raw.isNullOrEmpty()) return Result(raw, emptyList())

        val start = START.find(raw)?.range?.first ?: return Result(raw, emptyList())
        val end = findBlockEnd(raw, start)

        // Belum ketutup: kemungkinan masih streaming. Sembunyikan potongan JSON-nya.
        if (end == -1) return Result(raw.substring(0, start).trim(), emptyList())

        val components = try {
            parseComponents(JSONObject(raw.substring(start, end + 1)))
        } catch (e: JSONException) {
            Timber.tag("ChatComponentParser").w(e, "blok components bukan JSON valid, teks dibiarkan")
            return Result(raw, emptyList())
        }

        val text = (raw.substring(0, start) + raw.substring(end + 1)).trim()
        return Result(text, components)
    }

    /** Index `}` penutup blok yang mulai di [start], atau -1 kalau belum seimbang. Aware terhadap string & escape. */
    private fun findBlockEnd(s: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until s.length) {
            val c = s[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return i
            }
        }
        return -1
    }

    private fun parseComponents(root: JSONObject): List<ChatComponent> {
        val arr = root.optJSONArray("components") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            when (val type = obj.optString("type")) {
                "radio" -> parseRadio(obj)
                "confirmation" -> parseConfirmation(obj)
                "menu" -> parseMenu(obj)
                else -> ChatComponent.Unknown(type, obj.toString())
            }
        }
    }

    private fun parseConfirmation(obj: JSONObject): ChatComponent.Confirmation {
        val data = obj.optJSONArray("data")
        val items = (0 until (data?.length() ?: 0)).mapNotNull { i ->
            val o = data?.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title")
            val action = ConfirmationAction.fromValue(o.optString("action")) ?: return@mapNotNull null
            if (title.isEmpty()) return@mapNotNull null
            ChatComponent.ConfirmationItem(title, action)
        }
        return ChatComponent.Confirmation(
            selected = ConfirmationAction.fromValue(obj.optString("selected")),
            data = items,
        )
    }

    private fun parseMenu(obj: JSONObject): ChatComponent.Menu {
        val data = obj.optJSONArray("data")
        val items = (0 until (data?.length() ?: 0)).mapNotNull { i ->
            val o = data?.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title")
            val payload = o.optString("payload").ifEmpty { title }
            if (title.isEmpty()) return@mapNotNull null
            ChatComponent.MenuItem(
                title = title,
                payload = payload,
                icon = o.optString("icon").takeIf { it.isNotEmpty() },
            )
        }
        return ChatComponent.Menu(items)
    }

    private fun parseRadio(obj: JSONObject): ChatComponent.Radio {
        val data = obj.optJSONArray("data")
        val options = (0 until (data?.length() ?: 0)).mapNotNull { i ->
            val o = data?.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title")
            val payload = o.optString("payload")
            if (title.isEmpty() || payload.isEmpty()) return@mapNotNull null
            ChatComponent.Option(
                title = title,
                subtitle = o.optString("subtitle").takeIf { it.isNotEmpty() },
                description = o.optString("description").takeIf { it.isNotEmpty() },
                payload = payload,
            )
        }
        return ChatComponent.Radio(
            position = obj.optString("position", "vertical"),
            selected = if (obj.isNull("selected")) null else obj.optString("selected"),
            options = options,
        )
    }
}
