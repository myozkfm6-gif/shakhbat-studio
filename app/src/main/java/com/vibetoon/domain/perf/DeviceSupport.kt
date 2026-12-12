package com.vibetoon.domain.perf

/**
 * Спринт 66: жёсткие требования к устройству (см. docs/BUILD_AND_RELEASE_RU.md, раздел «Старые устройства»).
 *  - Android 8.0+ (minSdk 26);
 *  - OpenGL ES 3.0: шейдеры `#version 300 es`, glTexStorage2D с mip, PBO-чтения с fence, glBlitFramebuffer, GL_MAX для
 *    кисти, instanced-штампы. Перевод холста на ES 2.0 потребовал бы второй рендерер с потерей точности (highp во
 *    фрагментном шейдере в ES 2.0 необязателен), без GL_MAX и асинхронного чтения - этого не делаем;
 *  - ABI: arm64-v8a, armeabi-v7a (32-битные старые телефоны), x86_64 (эмуляторы).
 */
object DeviceSupport {
    const val MIN_GLES = 0x00030000

    /** Версия ES, которую сообщает устройство (ConfigurationInfo.reqGlEsVersion); 0 - неизвестно, не блокируем. */
    fun glesSupported(reqGlEsVersion: Int): Boolean = reqGlEsVersion == 0 || reqGlEsVersion >= MIN_GLES

    /** Человекочитаемая версия «3.2» из 0x00030002. */
    fun glesLabel(reqGlEsVersion: Int): String = "${reqGlEsVersion ushr 16}.${reqGlEsVersion and 0xFFFF}"
}
