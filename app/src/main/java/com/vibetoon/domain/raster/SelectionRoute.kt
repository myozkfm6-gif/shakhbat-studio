package com.vibetoon.domain.raster

/**
 * Спринт 64: куда направить перенос/трансформ выделения.
 *
 * Причина ошибки «Этот тип слоя пока не поддерживается» на покадровом слое: все пути переноса и трансформа (Искажение,
 * Наклон, Свободно, поворот, отражение, масштаб, жест) требовали «безопасный источник» [SelectionSourcePolicy] - а у
 * него `raster` ложно для слоя с рисунками кадров (и для слоёв с ключами анимации). Расширение текстуры слоя (смена
 * его рамки) для покадрового слоя действительно невозможно: рамка общая для всех рисунков. Но менять пиксели внутри
 * текущего рисунка можно всегда - как кистью.
 */
object SelectionRoute {
    enum class Route {
        /** Независимый PNG без ключей и трансформаций: прежний путь с расширением слоя за его край. */
        EXPANDED,
        /** Пиксели меняются внутри текстуры; выход за край слоя отклоняется (слой с ключами, трансформацией, PSD). */
        IN_PLACE,
        /** Покадровый слой: внутри текущего рисунка, то, что ушло за край рисунка, обрезается. */
        IN_PLACE_CLIPPED,
        /** На этом кадре у покадрового слоя пустой промежуток - рисунка нет. */
        EMPTY_FRAME,
        LOCKED,
        UNSUPPORTED
    }

    /**
     * [rasterImage] - картинка, не вектор (фон тоже: по нему рисует кисть); [cells] - у слоя есть рисунки кадров;
     * [psdLayer] - пиксельный слой PSD; [expandedSafe] - прежняя политика [SelectionSourcePolicy] разрешает расширение;
     * [png] - файл слоя PNG; [gap] - на текущем кадре покадрового слоя нет рисунка.
     */
    data class Facts(val rasterImage: Boolean, val cells: Boolean, val psdLayer: Boolean, val expandedSafe: Boolean,
                     val png: Boolean, val locked: Boolean, val gap: Boolean = false)

    fun route(f: Facts): Route = when {
        f.locked -> Route.LOCKED
        !f.rasterImage && !f.psdLayer -> Route.UNSUPPORTED
        f.rasterImage && f.cells && f.gap -> Route.EMPTY_FRAME
        f.rasterImage && f.cells -> Route.IN_PLACE_CLIPPED
        f.rasterImage && f.png && f.expandedSafe -> Route.EXPANDED
        else -> Route.IN_PLACE
    }

    /** Жест двумя пальцами и рамка трансформа доступны везде, где пиксели вообще можно менять. */
    fun transformable(r: Route): Boolean = r == Route.EXPANDED || r == Route.IN_PLACE || r == Route.IN_PLACE_CLIPPED
}
