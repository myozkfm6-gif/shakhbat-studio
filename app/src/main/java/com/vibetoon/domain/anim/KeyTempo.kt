package com.vibetoon.domain.anim

/** 0.8.17: темп выделенных ключей (вкладка «Клип»): растянуть вдвое / сжать вдвое, нужно 2 и больше ключей. */
object KeyTempo {
    const val STRETCH = 2f
    const val COMPRESS = 0.5f
    fun canStretch(selected: Int): Boolean = selected >= 2
}
