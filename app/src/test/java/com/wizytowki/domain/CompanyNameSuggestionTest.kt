package com.wizytowki.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #135: no company without a name – the domain is proposed instead. */
class CompanyNameSuggestionTest {
    @Test
    fun `e-mail domain first, then website domain`() {
        assertEquals("visionrd.pl", CompanyNameSuggestion.suggest(ContactDraft(positionEn = "Founder", websites = listOf("https://www.VisionRD.pl/kontakt"))))
        assertEquals("hrp.com.pl", CompanyNameSuggestion.suggest(ContactDraft(positionEn = "Coordinator", emails = listOf("j.k@HRP.com.pl"))))
        // Different domains: the e-mail wins over a doubtful website line ("ghrpcare.com").
        assertEquals(
            "hrp.com.pl",
            CompanyNameSuggestion.suggest(ContactDraft(positionEn = "Coordinator", emails = listOf("j.k@hrp.com.pl"), websites = listOf("ghrpcare.com"))),
        )
        // A public mailbox does not count; the website is used.
        assertEquals("acme.pl", CompanyNameSuggestion.suggest(ContactDraft(positionPl = "Prezes", emails = listOf("jan@gmail.com"), websites = listOf("acme.pl"))))
    }

    @Test
    fun `public mailboxes are never a company`() {
        assertNull(CompanyNameSuggestion.suggest(ContactDraft(positionPl = "Prezes", emails = listOf("jan.kowalski@gmail.com", "jk@wp.pl"))))
        assertEquals("acme.pl", CompanyNameSuggestion.suggest(ContactDraft(positionPl = "Prezes", emails = listOf("jan@gmail.com", "jan@acme.pl"))))
    }

    @Test
    fun `nothing when there is a name or no company data`() {
        assertNull(CompanyNameSuggestion.suggest(ContactDraft(company = "ACME S.A.", positionPl = "Prezes", websites = listOf("acme.pl"))))
        // Only a person with an e-mail: no company is created, so nothing to name.
        assertNull(CompanyNameSuggestion.suggest(ContactDraft(firstName = "Jan", emails = listOf("jan@acme.pl"))))
        assertNull(CompanyNameSuggestion.suggest(ContactDraft(positionPl = "Prezes")))
    }
}
