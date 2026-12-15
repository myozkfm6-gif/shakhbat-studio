package com.vibetoon.domain.paint

import com.vibetoon.domain.project.MiniJson

/**
 * 0.8.17: библиотека кистей в меню - «Недавние» и группы (папки) для тех, у кого сотни своих кистей. Хранится в
 * настройках «vt_app» (попадает в резервную копию настроек), в проект не пишется. Чистая логика без Android.
 *
 *  - недавние: id кистей и ластиков в порядке использования, без повторов, не больше [MAX_RECENT];
 *  - группы: имя и порядок групп, у кисти - не больше одной группы ([Groups.assign]: id кисти -> id группы);
 *  - удалённая кисть или группа просто пропадает из списков (данные кисти не трогаются).
 */
object BrushLibrary {
    const val PREF_RECENT = "brush_recent"
    const val PREF_GROUPS = "brush_groups"
    const val MAX_RECENT = 8
    const val MAX_GROUPS = 60
    const val MAX_NAME = 40
    /** Фильтр меню: все кисти (с разделом «Недавние» сверху). */
    const val ALL = ""

    data class Group(val id: String, val name: String)
    data class Groups(val groups: List<Group> = emptyList(), val assign: Map<String, String> = emptyMap()) {
        fun groupOf(brushId: String): Group? = assign[brushId]?.let { g -> groups.firstOrNull { it.id == g } }
        fun count(groupId: String): Int = assign.count { it.value == groupId }
    }

    // ---- недавние ----

    fun pushRecent(list: List<String>, id: String, max: Int = MAX_RECENT): List<String> =
        if (id.isBlank()) list else (listOf(id) + list.filter { it != id }).take(max.coerceAtLeast(1))

    fun encodeRecent(list: List<String>): String = MiniJson.stringify(list.take(MAX_RECENT), pretty = false)

    fun decodeRecent(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val v = runCatching { MiniJson.parse(text) }.getOrNull() as? List<*> ?: return emptyList()
        return v.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() && s.length <= 64 } }.distinct().take(MAX_RECENT)
    }

    /** Недавние, которые есть в списке меню (кисть удалили - её нет), по порядку использования. */
    fun recentIn(recent: List<String>, presets: List<BrushPreset>): List<BrushPreset> {
        val byId = presets.associateBy { it.id }
        return recent.mapNotNull { byId[it] }
    }

    /** Строка меню кистей: заголовок раздела ([header]) или кисть ([preset]); [key] уникален в списке. */
    data class Entry(val key: String, val header: String? = null, val preset: BrushPreset? = null)

    /**
     * Строки меню: при фильтре [ALL] - «Недавние» (если есть) и «Все кисти»; в группе - только кисти группы (пустая
     * группа - подсказка). Кисть из «Недавних» есть и в общем списке (ключи разные).
     */
    fun menu(presets: List<BrushPreset>, recent: List<String>, g: Groups, groupId: String): List<Entry> {
        val out = ArrayList<Entry>()
        if (groupId == ALL || g.groups.none { it.id == groupId }) {
            val rec = recentIn(recent, presets)
            if (rec.isNotEmpty()) {
                out += Entry("h:recent", header = RECENT)
                rec.forEach { out += Entry("r:${it.id}", preset = it) }
                out += Entry("h:all", header = ALL_BRUSHES)
            }
            presets.forEach { out += Entry("a:${it.id}", preset = it) }
        } else {
            val list = inGroup(presets, g, groupId)
            if (list.isEmpty()) out += Entry("h:empty", header = EMPTY_GROUP)
            list.forEach { out += Entry("a:${it.id}", preset = it) }
        }
        return out
    }
    const val RECENT = "Недавние"
    const val ALL_BRUSHES = "Все кисти"
    const val EMPTY_GROUP = "В группе пока нет кистей: «папка» у кисти → выберите группу"

    // ---- группы ----

    fun cleanName(name: String, fallback: String): String =
        name.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(MAX_NAME).ifEmpty { fallback }

    /** Новая группа: id не повторяется, имя по умолчанию «Группа N» без повторов. null - групп уже [MAX_GROUPS]. */
    fun addGroup(g: Groups, name: String? = null): Pair<Groups, Group>? {
        if (g.groups.size >= MAX_GROUPS) return null
        var n = g.groups.size + 1
        val taken = g.groups.map { it.name.lowercase() }.toSet()
        while ("Группа $n".lowercase() in taken) n++
        var k = g.groups.size + 1
        val ids = g.groups.map { it.id }.toSet()
        while ("g$k" in ids) k++
        val group = Group("g$k", cleanName(name ?: "", "Группа $n"))
        return g.copy(groups = g.groups + group) to group
    }

    fun rename(g: Groups, id: String, name: String): Groups =
        g.copy(groups = g.groups.map { if (it.id == id) it.copy(name = cleanName(name, it.name)) else it })

    /** Удалить группу: кисти остаются, просто без группы. */
    fun removeGroup(g: Groups, id: String): Groups =
        Groups(g.groups.filter { it.id != id }, g.assign.filterValues { it != id })

    /** Положить кисть в группу ([groupId] null - убрать из группы). Несуществующая группа - без изменений. */
    fun assign(g: Groups, brushId: String, groupId: String?): Groups = when {
        groupId == null -> g.copy(assign = g.assign - brushId)
        g.groups.none { it.id == groupId } -> g
        else -> g.copy(assign = g.assign + (brushId to groupId))
    }

    /** Кисти меню под фильтром: [ALL] - все, иначе только кисти группы (по порядку списка меню). */
    fun inGroup(presets: List<BrushPreset>, g: Groups, groupId: String): List<BrushPreset> =
        if (groupId == ALL || g.groups.none { it.id == groupId }) presets else presets.filter { g.assign[it.id] == groupId }

    /** Убрать из назначений кисти, которых больше нет (после удаления своих кистей). */
    fun prune(g: Groups, existing: Set<String>): Groups = g.copy(assign = g.assign.filterKeys { it in existing })

    fun encodeGroups(g: Groups): String = MiniJson.stringify(linkedMapOf(
        "groups" to g.groups.map { linkedMapOf("id" to it.id, "name" to it.name) },
        "assign" to LinkedHashMap(g.assign)
    ), pretty = false)

    fun decodeGroups(text: String?): Groups {
        if (text.isNullOrBlank()) return Groups()
        val root = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return Groups()
        val groups = (root["groups"] as? List<*>).orEmpty().mapNotNull { o ->
            val m = o as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String)?.takeIf { it.isNotBlank() && it.length <= 16 } ?: return@mapNotNull null
            Group(id, cleanName(m["name"] as? String ?: "", "Группа"))
        }.distinctBy { it.id }.take(MAX_GROUPS)
        val ids = groups.map { it.id }.toSet()
        val assign = (root["assign"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) ->
            val b = k as? String ?: return@mapNotNull null
            val gid = v as? String ?: return@mapNotNull null
            if (gid in ids && b.isNotBlank() && b.length <= 64) b to gid else null
        }.toMap()
        return Groups(groups, assign)
    }

    /**
     * Повторяющиеся имена своих кистей (две «Своя кисть 1» - так было после удаления кисти до 0.8.17): вторая и следующие
     * получают свободный номер (BrushExchange.suggestName) или « (2)», « (3)»... Первая остаётся как была.
     */
    fun uniqueTitles(list: List<BrushPreset>): List<BrushPreset> {
        val out = ArrayList<BrushPreset>(list.size)
        val seen = HashSet<String>()
        for (b in list) {
            var t = b.title
            if (t.trim().lowercase() in seen) {
                val auto = listOf("Своя кисть", "Свой ластик", "Custom brush", "Custom eraser").any { Regex("^" + Regex.escape(it) + " \\d+$", RegexOption.IGNORE_CASE).matches(t.trim()) }
                t = if (auto) BrushExchange.suggestName(b.params, out + list.drop(out.size + 1)) else {
                    var k = 2
                    while ("${b.title.take(MAX_NAME - 5)} ($k)".lowercase() in seen) k++
                    "${b.title.take(MAX_NAME - 5)} ($k)"
                }
            }
            seen += t.trim().lowercase()
            out += if (t == b.title) b else b.copy(title = t)
        }
        return out
    }
}
