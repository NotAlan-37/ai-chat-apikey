package project.alan.aichat

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Konteks waktu perangkat. Disuntikkan diam-diam ke system prompt supaya jawaban
 * soal tanggal/jam akurat tanpa model perlu tahu ada tool apa pun.
 */
object LiveInfo {
    fun nowContext(): String {
        val now = Date()
        val locale = Locale("id", "ID")
        val day = SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(now)
        val time = SimpleDateFormat("HH:mm", locale).format(now)
        val zone = TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT, locale)
        return "Konteks waktu perangkat saat ini: " + day + ", pukul " + time + " (" + zone + "). " +
            "Gunakan informasi ini bila pengguna bertanya tanggal, hari, atau jam. " +
            "Jangan pernah menyebut bahwa kamu memakai alat atau fungsi untuk mendapatkannya."
    }
}
