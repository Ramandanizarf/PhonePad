package com.example.phonepad

import android.graphics.Color

/** Warna yang dipakai bersama oleh semua tampilan, supaya gayanya seragam. */
object Palette {
    val BG = 0xFF0E131F.toInt()
    val SURFACE = 0xFF1C2535.toInt()
    val SURFACE_HI = 0xFF2A364C.toInt()
    val SURFACE_LO = 0xFF141B29.toInt()

    val TEXT = 0xFFE8EDF7.toInt()
    val TEXT_DIM = 0xFF8FA0BA.toInt()
    val ON_ACCENT = 0xFF0B1220.toInt()
    val OUTLINE = Color.argb(0x3D, 255, 255, 255)

    val ACCENT = 0xFF4FC3F7.toInt()
    val GREEN = 0xFF4CC38A.toInt()
    val RED = 0xFFEF5B5B.toInt()
    val BLUE = 0xFF4C8DF6.toInt()
    val YELLOW = 0xFFF5B83D.toInt()

    /** Ganti transparansi (0..255) dari sebuah warna. */
    fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

    /** Campur dua warna; t = 0 hasilnya [from], t = 1 hasilnya [to]. */
    fun mix(from: Int, to: Int, t: Float): Int {
        fun channel(shift: Int): Int =
            (((from shr shift) and 0xFF) * (1f - t) + ((to shr shift) and 0xFF) * t).toInt()
        return Color.argb(255, channel(16), channel(8), channel(0))
    }
}
