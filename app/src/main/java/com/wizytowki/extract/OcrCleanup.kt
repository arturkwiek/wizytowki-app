package com.wizytowki.extract

import com.wizytowki.ocr.OcrBlock
import com.wizytowki.ocr.OcrPage

/**
 * Fixes typical OCR misreadings before the fields are extracted (found on the owner's real cards,
 * 2026-11-28). Each rule is narrow, so correct text is never changed:
 * - "Sp. z o.0." / "Sp. z O.0." – zero read instead of the letter o in the legal form;
 * - "Damian®silverlink.pl", "contact(@nursee.ai" – the at sign read as ® / © or with a bracket;
 * - "biuro@syscall. pl" – a space after the dot of an e-mail domain;
 * - "VAT PL7011303O09" – the letter O between digits on a NIP / VAT / REGON / KRS line;
 * - "IMariusz Nawrocki" – a vertical bar before the name read as I, l or |;
 * - "O 185 Kilińskiego Street" – an icon before an address number read as O or G (not ©, which
 *   precedes years: "© 2026 Acme").
 */
object OcrCleanup {

    fun clean(page: OcrPage): OcrPage = OcrPage(
        page.blocks.map { block -> OcrBlock(block.lines.map { it.copy(text = cleanLine(it.text)) }, block.language) },
    )

    fun cleanLine(text: String): String {
        var t = text
        t = LEGAL_FORM_ZERO.replace(t) { it.groupValues[1] + "o.o." }
        t = AT_SIGN.replace(t, "@")
        t = AT_BRACKET.replace(t, "@")
        t = SPACED_DOMAIN.replace(t) { it.groupValues[1] + "." + it.groupValues[2] }
        if (NUMBER_LABEL.containsMatchIn(t)) t = LETTER_O_IN_DIGITS.replace(t, "0")
        t = BAR_BEFORE_NAME.replace(t, "")
        t = ICON_BEFORE_NUMBER.replace(t, "")
        return t
    }

    /** "Sp. z o.0." → "Sp. z o.o.": the two letters of "o.o." in any mix of o, O and 0. */
    private val LEGAL_FORM_ZERO = Regex("(?i)(sp\\.?\\s*z\\s*)[o0]\\.?\\s*[o0]\\.?(?![\\p{L}\\d])")

    /** ® or © inside an e-mail address: letters before it, a domain with a dot after it. */
    private val AT_SIGN = Regex("(?<=[A-Za-z0-9._%+\\-])[®©](?=[A-Za-z0-9\\-]+\\.[A-Za-z])")

    /** "(@" or "@)" around the at sign. */
    private val AT_BRACKET = Regex("\\(@|@\\)")

    /** "@syscall. pl" → "@syscall.pl": only after an at sign, so sentences are not glued. */
    private val SPACED_DOMAIN = Regex("(@[A-Za-z0-9\\-.]+)\\.\\s+([A-Za-z]{2,6})\\b")

    private val NUMBER_LABEL = Regex("(?i)\\b(nip|vat|regon|krs)\\b")
    private val LETTER_O_IN_DIGITS = Regex("(?<=\\d)[Oo](?=\\d)")

    /** A bar glued to a capitalised word at the start of the line: "IMariusz", "lMariusz", "|Mariusz". */
    private val BAR_BEFORE_NAME = Regex("^\\s*[|Il](?=\\p{Lu}\\p{Ll})")

    /** A single-letter icon before a house number: "O 185 Kilińskiego Street". */
    private val ICON_BEFORE_NUMBER = Regex("^\\s*[OoG]\\s+(?=\\d)")
}
