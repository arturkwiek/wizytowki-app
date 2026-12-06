package com.wizytowki.domain

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/**
 * A QR code as a square of modules (#151), made offline by ZXing core. [dark] is read row by row,
 * without the quiet zone – the screen draws the white margin around it.
 */
class QrCode private constructor(val size: Int, private val dark: BooleanArray) {
    fun isDark(x: Int, y: Int): Boolean = dark[y * size + x]

    companion object {
        /**
         * [text] in UTF-8 (Polish letters, with the ECI mark of UTF-8), error correction M:
         * readable from a phone screen even with a glare, and still small for a vCard.
         */
        fun encode(text: String): QrCode {
            val matrix = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to Charsets.UTF_8.name())).matrix
            val size = matrix.width
            return QrCode(size, BooleanArray(size * size) { matrix.get(it % size, it / size) == 1.toByte() })
        }
    }
}
