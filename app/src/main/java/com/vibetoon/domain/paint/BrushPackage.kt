package com.vibetoon.domain.paint

import com.vibetoon.domain.project.MiniJson
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 0.3.0: пакет кистей «.vtbrush» - ZIP: `brushes.json` (формат [BrushExchange] версии 2 без встроенных текстур) и
 * `textures/<id>.png` (маски кончиков и узоров, оттенки серого; их можно править в любом редакторе). Импорт
 * принимает и пакет, и обычный JSON-файл кистей (версии 1 и 2). Защита: размер пакета, число и размер записей
 * (ZIP-бомба не распаковывается в память), пути только `brushes.json` и `textures/<id>.png`.
 */
object BrushPackage {
    const val EXT = "vtbrush"
    const val JSON_NAME = "brushes.json"
    const val TEX_DIR = "textures/"
    const val MAX_PACKAGE_BYTES = 8 shl 20
    const val MAX_ENTRIES = 300
    const val MAX_ENTRY_BYTES = 4 shl 20

    fun isZip(b: ByteArray): Boolean = b.size >= 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2].toInt() == 3 && b[3].toInt() == 4

    fun export(list: List<BrushPreset>, textures: Map<String, BrushTexture>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            z.putNextEntry(ZipEntry(JSON_NAME))
            z.write(BrushExchange.encode(list, embedBuiltins = false).toByteArray())   // текстуры - PNG рядом
            z.closeEntry()
            for (id in BrushExchange.referencedTextures(list).sorted()) {
                val t = textures[id] ?: BuiltinBrushTextures.byId(id) ?: continue   // 0.8.18: встроенный кончик - тоже PNG
                z.putNextEntry(ZipEntry("$TEX_DIR$id.png"))
                z.write(BrushTextures.encodePng(t))
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    /** Байты файла кистей (пакет или JSON) -> кисти и текстуры; ошибки - как у JSON-импорта. */
    fun read(bytes: ByteArray, existingIds: Set<String> = emptySet()): BrushExchange.BrushImport {
        fun fail(e: ExchangeError) = BrushExchange.BrushImport(emptyList(), emptyMap(), 0, 0, e)
        if (bytes.isEmpty()) return fail(ExchangeError.EMPTY)
        if (!isZip(bytes)) {
            if (bytes.size > BrushExchange.MAX_BYTES) return fail(ExchangeError.TOO_BIG)
            return BrushExchange.decodeFull(bytes.decodeToString().trimStart('\uFEFF'), existingIds)
        }
        if (bytes.size > MAX_PACKAGE_BYTES) return fail(ExchangeError.TOO_BIG)
        var json: String? = null
        val textures = LinkedHashMap<String, BrushTexture>()
        var entries = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) return fail(ExchangeError.TOO_BIG)
                    if (e.isDirectory) continue
                    val name = e.name.replace('\\', '/')
                    val isJson = name == JSON_NAME
                    val texId = if (name.startsWith(TEX_DIR) && name.endsWith(".png") && !name.contains("..")) name.removePrefix(TEX_DIR).removeSuffix(".png") else null
                    if (!isJson && texId == null) continue
                    val data = readCapped(z, if (isJson) BrushExchange.MAX_BYTES else MAX_ENTRY_BYTES) ?: return fail(ExchangeError.TOO_BIG)
                    if (isJson) json = data.decodeToString().trimStart('\uFEFF')
                    else if (texId != null && TextureId.valid(texId)) textureFromPackage(data)?.let { textures[texId] = it }
                }
            }
        } catch (t: java.util.zip.ZipException) {
            return fail(ExchangeError.NOT_BRUSHES)
        } catch (t: java.io.IOException) {
            return fail(ExchangeError.NOT_BRUSHES)
        }
        val text = json ?: return fail(ExchangeError.NOT_BRUSHES)
        val root = runCatching { MiniJson.parse(text) }.getOrNull() as? Map<*, *> ?: return fail(ExchangeError.NOT_JSON)
        return BrushExchange.decodeParsed(root, existingIds, textures)
    }

    /** PNG из пакета: своя серая маска - как есть, картинка, изменённая в редакторе (RGB/RGBA), - в маску. */
    fun textureFromPackage(png: ByteArray): BrushTexture? {
        val (img, _) = BrushTextures.decodePngRgba(png)
        if (img == null) return null
        var gray = !img.hasAlpha
        if (gray) for (i in 0 until img.w * img.h) { val o = i * 4; if (img.px[o] != img.px[o + 1] || img.px[o] != img.px[o + 2]) { gray = false; break } }
        if (gray) {
            val g = ByteArray(img.w * img.h) { img.px[it * 4] }
            return BrushTextures.resample(BrushTexture(img.w, img.h, g), BrushTextures.MAX_SIDE)
        }
        return BrushTextures.maskFromRgba(img.w, img.h, img.px, img.hasAlpha).texture
    }

    private fun readCapped(input: java.io.InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val k = input.read(buf)
            if (k < 0) break
            out.write(buf, 0, k)
            if (out.size() > max) return null
        }
        return out.toByteArray()
    }
}
