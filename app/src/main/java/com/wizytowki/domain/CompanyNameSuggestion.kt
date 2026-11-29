package com.wizytowki.domain

/**
 * A company name when the card gave none (#135): a position, department, address or NIP without a
 * company name used to create a company without a name. The preview fills in the domain of an
 * e-mail address – never of a public mailbox like gmail.com – or else of the website, and marks the
 * field "Sprawdź" so the user can type the real name. The e-mail goes first: OCR of a website line
 * is less sure (an icon read as a letter gave "ghrpcare.com" for "hrpcare.com.pl").
 */
object CompanyNameSuggestion {
    fun suggest(draft: ContactDraft): String? {
        if (draft.company.isNotBlank() || !draft.hasCompanyData) return null
        val fromEmail = draft.emails.map { it.substringAfter('@', "").trim().lowercase() }.firstOrNull { usable(it) }
        if (fromEmail != null) return fromEmail
        return draft.websites.map { CompanyMatcher.domain(it) }.firstOrNull { usable(it) }
    }

    private fun usable(domain: String) = '.' in domain && !CompanyMatcher.isPublicMail(domain)
}
