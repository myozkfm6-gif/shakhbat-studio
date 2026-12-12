package com.vibetoon.domain.perf

/** 0.4.0: итог подмены рисунка покадрового слоя на пуле декодирования: размер рисунка и поставлен ли он в очередь GL. */
data class CellUpload(val width: Int, val height: Int, val uploaded: Boolean)
