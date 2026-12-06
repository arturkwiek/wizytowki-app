package com.wizytowki.domain

import com.google.zxing.DecodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import com.wizytowki.data.export.ContactExport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The QR code of "Moja wizytówka" (#151) reads back to the same vCard, Polish letters included. */
class QrCodeTest {
    private fun decode(qr: QrCode): String {
        val bits = BitMatrix(qr.size)
        for (y in 0 until qr.size) for (x in 0 until qr.size) if (qr.isDark(x, y)) bits.set(x, y)
        return Decoder().decode(bits, mapOf(DecodeHintType.CHARACTER_SET to "UTF-8")).text
    }

    @Test
    fun `vCard with Polish letters reads back unchanged`() {
        val vCard = ContactExport.shareVCard(
            ContactDraft(
                firstName = "Łukasz",
                lastName = "Żółkiewski-Gęślą",
                phones = listOf("+48600100200"),
                emails = listOf("lukasz@przyklad-rd.pl"),
                websites = listOf("www.przyklad-rd.pl"),
                company = "Przykład R&D Sp. z o.o.",
                positionPl = "Prezes zarządu",
            ),
        )

        assertEquals(vCard, decode(QrCode.encode(vCard)))
    }

    @Test
    fun `a square code with the finder pattern in the corner`() {
        val qr = QrCode.encode("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Ąę\r\nEND:VCARD\r\n")
        assertTrue(qr.size >= 21 && (qr.size - 17) % 4 == 0)
        // Finder pattern: a dark 7×7 frame with a light ring and a dark 3×3 centre.
        assertTrue((0..6).all { qr.isDark(it, 0) && qr.isDark(0, it) && qr.isDark(it, 6) && qr.isDark(6, it) })
        assertTrue(!qr.isDark(1, 1) && qr.isDark(3, 3))
    }
}
