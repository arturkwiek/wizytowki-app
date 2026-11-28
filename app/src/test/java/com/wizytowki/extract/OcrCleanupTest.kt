package com.wizytowki.extract

import com.wizytowki.ocr.OcrBlock
import com.wizytowki.ocr.OcrLine
import com.wizytowki.ocr.OcrPage
import org.junit.Assert.assertEquals
import org.junit.Test

/** OCR misreadings seen on real cards (2026-11-28), with made-up names and numbers. */
class OcrCleanupTest {

    @Test
    fun `zero in the legal form`() {
        assertEquals("Przykład Sp. z o.o.", OcrCleanup.cleanLine("Przykład Sp. z o.0."))
        assertEquals("Acme Sp. z o.o.", OcrCleanup.cleanLine("Acme Sp. z O.0."))
        assertEquals("Acme Polska Sp. z o.o. Sp. k.", OcrCleanup.cleanLine("Acme Polska Sp. z 0.o. Sp. k."))
        assertEquals("Acme sp. z o.o.", OcrCleanup.cleanLine("Acme sp. z o.o."))
    }

    @Test
    fun `at sign misread`() {
        assertEquals("E: jan@acme.pl", OcrCleanup.cleanLine("E: jan®acme.pl"))
        assertEquals("anna@acme.pl", OcrCleanup.cleanLine("anna©acme.pl"))
        assertEquals("e-mail: biuro@acme.ai", OcrCleanup.cleanLine("e-mail: biuro(@acme.ai"))
        assertEquals("biuro@acme.pl", OcrCleanup.cleanLine("biuro@acme. pl"))
        // A copyright sign in ordinary text stays.
        assertEquals("© 2026 Acme", OcrCleanup.cleanLine("© 2026 Acme"))
        // A sentence with ". " is not glued without an at sign before it.
        assertEquals("Razem. Dla Ciebie", OcrCleanup.cleanLine("Razem. Dla Ciebie"))
    }

    @Test
    fun `letter O between digits only on number lines`() {
        assertEquals("VAT PL5260250995", OcrCleanup.cleanLine("VAT PL526O25O995"))
        assertEquals("NIP 123-456-32-18", OcrCleanup.cleanLine("NIP 123-456-32-18"))
        assertEquals("KRS 0000123456", OcrCleanup.cleanLine("KRS 0O00123456"))
        assertEquals("Biuro 2O4", OcrCleanup.cleanLine("Biuro 2O4"))
    }

    @Test
    fun `bar glued to the name and icon before an address`() {
        assertEquals("Mariusz Nowak", OcrCleanup.cleanLine("IMariusz Nowak"))
        assertEquals("Mariusz Nowak", OcrCleanup.cleanLine("|Mariusz Nowak"))
        assertEquals("Ilona Nowak", OcrCleanup.cleanLine("Ilona Nowak"))
        assertEquals("185 Kilińskiego Street", OcrCleanup.cleanLine("O 185 Kilińskiego Street"))
        assertEquals("Obrońców 5", OcrCleanup.cleanLine("Obrońców 5"))
    }

    @Test
    fun `whole page is cleaned and extraction uses it`() {
        val page = OcrPage(
            listOf(
                OcrBlock(listOf(OcrLine("IMariusz Nowak", 1f), OcrLine("Brand Director", 1f))),
                OcrBlock(listOf(OcrLine("E: m.nowak®acme.pl", 1f), OcrLine("Acme Sp. z o.0.", 1f))),
            ),
        )
        assertEquals("Acme Sp. z o.o.", OcrCleanup.clean(page).blocks[1].lines[1].text)

        val found = EntityExtractor().extract(page, Side.FRONT)
        assertEquals("Mariusz", found.single { it.type == EntityType.FIRST_NAME }.value)
        assertEquals("m.nowak@acme.pl", found.single { it.type == EntityType.EMAIL }.value)
        assertEquals("Acme Sp. z o.o.", found.single { it.type == EntityType.COMPANY }.value)
    }
}
