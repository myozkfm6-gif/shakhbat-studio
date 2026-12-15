package com.vibetoon.domain.render

/**
 * Пакет 29: память GPU под текстуры слоёв.
 *
 * Раньше бюджет был жёстким - 192 МБ на любом устройстве (слой 4K с mip-уровнями занимает ~44 МБ, т. е. влезало около
 * четырёх таких слоёв), а при переполнении новая текстура молча не создавалась. Теперь бюджет считается по памяти
 * устройства, давно не показанные текстуры вытесняются (и восстанавливаются, когда снова нужны), а если места нет
 * совсем, пользователь видит предупреждение. Здесь - чистая логика (без Android и GL), её проверяют JVM-тесты.
 */
object TextureBudget {
    const val MIB = 1024L * 1024L
    /** Прежний жёсткий бюджет: до расчёта и при неизвестной памяти. */
    const val DEFAULT = 192L * MIB
    const val MIN = 128L * MIB
    const val MAX = 1024L * MIB

    /**
     * Бюджет текстур: ~12 % всей памяти устройства, но не больше половины свободной на момент запуска; на устройствах
     * с малым объёмом памяти (isLowRamDevice) - не больше 160 МБ; при слабом GPU (GL_MAX_TEXTURE_SIZE < 4096) - не
     * больше 256 МБ. Итог в пределах [MIN, MAX]. Примеры: 4 ГБ -> ~490 МБ, 8 ГБ -> ~980 МБ, 3 ГБ -> ~370 МБ.
     */
    fun compute(totalMem: Long, availMem: Long, lowRam: Boolean, maxTextureSize: Int, is64Bit: Boolean = true): Long {
        if (totalMem <= 0L) return DEFAULT
        var b = totalMem / 100L * 12L
        if (availMem > 0L) b = minOf(b, availMem / 2L)
        if (lowRam) b = minOf(b, 160L * MIB)
        if (maxTextureSize in 1..4095) b = minOf(b, 256L * MIB)
        // спринт 67: 32-битный процесс (armeabi-v7a, спринт 66) - адресное пространство ~3-4 ГБ на всё приложение,
        // драйвер GL отображает текстуры в него же: даже на устройстве с 8 ГБ бюджет не выше MAX_32BIT
        if (!is64Bit) b = minOf(b, MAX_32BIT)
        return b.coerceIn(MIN, MAX)
    }

    /** Спринт 67: потолок бюджета текстур для 32-битного процесса. */
    const val MAX_32BIT = 384L * MIB

    /**
     * 0.7.7 (Honor Pad 10, Adreno): потолок, до которого бюджет может подниматься во время работы ([grow]). Стартовый
     * бюджет ([compute]) считается по свободной памяти в момент создания GL-контекста - на планшетах с MagicOS/MIUI она
     * в этот момент занята кэшем других приложений, и предел срабатывал рано, хотя система потом отдавала память.
     * 64-битный процесс: до четверти всей памяти, но не больше [ELASTIC_MAX] (8 ГБ -> ~1.8 ГБ, 6 ГБ -> 1.5 ГБ);
     * isLowRamDevice, слабый GPU и 32-битный процесс - прежние пределы.
     */
    const val ELASTIC_MAX = 2048L * MIB

    fun ceiling(totalMem: Long, lowRam: Boolean, maxTextureSize: Int, is64Bit: Boolean = true): Long {
        if (totalMem <= 0L) return DEFAULT
        var c = minOf(totalMem / 4L, ELASTIC_MAX)
        if (lowRam) c = minOf(c, 160L * MIB)
        if (maxTextureSize in 1..4095) c = minOf(c, 256L * MIB)
        if (!is64Bit) c = minOf(c, MAX_32BIT)
        return maxOf(c, MIN)
    }

    /** Запас свободной памяти системы, который бюджет текстур никогда не занимает (сверх порога нехватки памяти). */
    fun reserve(totalMem: Long): Long = maxOf(512L * MIB, totalMem / 10L)

    /**
     * 0.7.7: загрузка отклонена по бюджету, а у устройства СЕЙЧАС есть свободная память - бюджет поднимается (до
     * [ceiling]) на половину свободной памяти сверх порога системы ([threshold], MemoryInfo.threshold) и запаса
     * [reserve]. При lowMemory (система уже выгружает приложения) не растёт. Возвращает новый бюджет (или [current]).
     */
    fun grow(current: Long, totalMem: Long, availMem: Long, threshold: Long, lowMemory: Boolean, lowRam: Boolean,
             maxTextureSize: Int, is64Bit: Boolean = true): Long {
        if (lowMemory || totalMem <= 0L || availMem <= 0L) return current
        val cap = ceiling(totalMem, lowRam, maxTextureSize, is64Bit)
        if (current >= cap) return current
        val spare = availMem - maxOf(0L, threshold) - reserve(totalMem)
        if (spare < 32L * MIB) return current
        return minOf(cap, current + spare / 2L)
    }

    /** Доля бюджета под готовые формы символов (раньше 72 из 192 МБ - та же доля 3/8). */
    fun formBudget(textureBudget: Long): Long = (textureBudget / 8L * 3L).coerceIn(48L * MIB, 384L * MIB)

    fun mb(bytes: Long): Long = (bytes + MIB / 2) / MIB
}

/** События памяти текстур от рендерера (RenderNative.takeTextureEvents): пары [вид, id]. */
object TextureEvents {
    const val EVICTED = 1
    const val REJECTED_BUDGET = 2
    const val REJECTED_SIZE = 3

    data class Event(val kind: Int, val id: Int)

    fun decode(raw: IntArray?): List<Event> {
        if (raw == null || raw.size < 2) return emptyList()
        val out = ArrayList<Event>(raw.size / 2)
        var i = 0
        while (i + 1 < raw.size) {
            val k = raw[i]
            if (k == EVICTED || k == REJECTED_BUDGET || k == REJECTED_SIZE) out += Event(k, raw[i + 1])
            i += 2
        }
        return out
    }
}

/**
 * Какие текстуры рендереру разрешено вытеснять: только те, что ViewModel точно умеет восстановить без потерь.
 * - формы символов (снимаются заново), кадры видео, текст (рисуется из свойств);
 * - картинки и покадровые слои, которые в этой сессии НИ РАЗУ не правились кистью/Liquify/выделением ([everEdited]):
 *   их содержимое совпадает с файлом проекта. Правленые слои (содержимое может быть только в GPU, ещё не сохранено)
 *   не вытесняются никогда - это защита от потери рисунка;
 * - остальное (группы, слои PSD, векторные слои, камера) - нет.
 */
object TextureEviction {
    enum class Source { VIDEO, TEXT, IMAGE_FILE, CELLS, OTHER }

    fun evictable(items: List<Pair<Int, Source>>, everEdited: Set<Int>, formTextures: Collection<Int>, pinnedForms: Set<Int> = emptySet()): IntArray {
        val out = ArrayList<Int>(items.size + formTextures.size)
        for ((id, src) in items) {
            val ok = when (src) {
                Source.VIDEO, Source.TEXT -> true
                Source.IMAGE_FILE, Source.CELLS -> id !in everEdited
                Source.OTHER -> false
            }
            if (ok) out += id
        }
        for (t in formTextures) if (t !in pinnedForms) out += t
        out.sort()
        return out.toIntArray()
    }
}

/**
 * Учёт текстур, которых сейчас нет в GPU (вытеснены или отклонены), и предупреждений.
 * - вытесненная: восстанавливается, как только снова появится в сцене ([toReload]);
 * - отклонённая по бюджету: повтор не раньше чем через [retryMs] (иначе каждый кадр Play декодировал бы её зря);
 * - отклонённая по размеру (больше предела GPU): автоматически не повторяется - тот же файл не поместится;
 * - предупреждение пользователю - не чаще раза в [warnEveryMs].
 * Только главный поток.
 */
class TextureResidency(private val retryMs: Long = 5_000L, private val warnEveryMs: Long = 20_000L) {
    data class Warning(val layerId: Int, val tooLarge: Boolean)
    data class Outcome(val evicted: List<Int>, val rejected: List<Int>, val warning: Warning?)

    private val missing = HashMap<Int, Long>()   // id -> не раньше какого времени восстанавливать
    /** 0.7.7: отклонённые по бюджету (ждут места) - их можно повторить сразу, как только память освободится. */
    private val budgetRejected = HashSet<Int>()
    private var lastWarnAt = Long.MIN_VALUE
    /** Отклонения за время экспорта (для строки в итоге). */
    var rejectedSinceMark = 0
        private set

    val nonResident: Set<Int> get() = missing.keys

    fun onEvents(events: List<TextureEvents.Event>, now: Long): Outcome {
        if (events.isEmpty()) return Outcome(emptyList(), emptyList(), null)
        val ev = ArrayList<Int>(); val rej = ArrayList<Int>()
        var warn: Warning? = null
        for (e in events) when (e.kind) {
            TextureEvents.EVICTED -> { missing[e.id] = 0L; budgetRejected -= e.id; ev += e.id }
            TextureEvents.REJECTED_BUDGET, TextureEvents.REJECTED_SIZE -> {
                val big = e.kind == TextureEvents.REJECTED_SIZE
                missing[e.id] = if (big) Long.MAX_VALUE else now + retryMs
                if (big) budgetRejected -= e.id else budgetRejected += e.id
                rej += e.id
                rejectedSinceMark++
                if (warn == null && (lastWarnAt == Long.MIN_VALUE || now - lastWarnAt >= warnEveryMs)) warn = Warning(e.id, big)
            }
        }
        if (warn != null) lastWarnAt = now
        return Outcome(ev, rej, warn)
    }

    /** Текстуры сцены, которые пора восстановить; они перестают считаться отсутствующими (новый отказ вернёт их). */
    fun toReload(sceneIds: IntArray, now: Long): List<Int> {
        if (missing.isEmpty()) return emptyList()
        val out = ArrayList<Int>()
        for (id in sceneIds) {
            val at = missing[id] ?: continue
            if (at <= now) { out += id; missing.remove(id); budgetRejected -= id }
        }
        return out
    }

    /** Текстуру загрузили заново другим путём (правка, замена файла): больше не отсутствует. */
    fun forget(id: Int) { missing.remove(id); budgetRejected -= id }

    /** 0.7.7: есть текстуры, которые не загрузились из-за нехватки бюджета и ждут места. */
    val waitingForRoom: Boolean get() = budgetRejected.isNotEmpty()

    /**
     * 0.7.7: память GPU освободилась (скрыли слой, плашка ушла далеко от кадра, бюджет вырос): отклонённые по бюджету
     * текстуры повторяются СРАЗУ, без ожидания [retryMs] (раньше повтор ждал таймера и новой сборки сцены - показ
     * восстанавливался только после перезапуска).
     * Отклонённые по размеру не трогаются (тот же файл не поместится). true - что-то стало готово к повтору.
     * Частота предупреждения не сбрасывается: если места всё ещё мало, второе предупреждение не появится сразу же.
     */
    fun freed(): Boolean {
        if (budgetRejected.isEmpty()) return false
        for (id in budgetRejected) if (id in missing) missing[id] = 0L
        return true
    }

    /**
     * 0.7.7: ближайшее время повтора отклонённых по бюджету текстур ИЗ [sceneIds] (null - повторять нечего): таймер
     * повтора, когда новая сцена не собирается (кадр стоит). Текстуры вне сцены не учитываются - таймер не крутится зря.
     */
    fun nextRetryAt(sceneIds: IntArray): Long? {
        if (budgetRejected.isEmpty()) return null
        var best: Long? = null
        for (id in sceneIds) {
            if (id !in budgetRejected) continue
            val at = missing[id] ?: continue
            if (best == null || at < best) best = at
        }
        return best
    }

    /** Начало экспорта: считать отклонения заново. */
    fun mark() { rejectedSinceMark = 0 }

    fun clear() { missing.clear(); budgetRejected.clear(); rejectedSinceMark = 0; lastWarnAt = Long.MIN_VALUE }
}
