package com.wizytowki.domain

/**
 * A company name when the card gave none (#135): a position, department, address or NIP without a
 * company name used to create a company without a name. The preview fills in the domain of the
 * company's website, or else of an e-mail address – never of a public mailbox like gmail.com – and
 * marks the field "Sprawdź" so the user can type the real name.
 */
object CompanyNameSuggestion {
    fun suggest(draft: ContactDraft): String? {
        if (draft.company.isNotBlank() || !draft.hasCompanyData) return null
        val fromWebsite = draft.websites.map { CompanyMatcher.domain(it) }.firstOrNull { usable(it) }
        if (fromWebsite != null) return fromWebsite
        return draft.emails.map { it.substringAfter('@', "").trim().lowercase() }.firstOrNull { usable(it) }
    }

    private fun usable(domain: String) = '.' in domain && !CompanyMatcher.isPublicMail(domain)
}
