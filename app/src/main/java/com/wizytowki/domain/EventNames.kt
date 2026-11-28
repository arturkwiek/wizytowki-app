package com.wizytowki.domain

import java.util.Locale

/**
 * Names of events (WF-36): "Targi  Infosystem" and "targi infosystem" are the same event, so
 * names are compared without case and extra spaces.
 */
object EventNames {
    private val spaces = Regex("\\s+")

    /** The name as shown and saved: trimmed, single spaces. */
    fun clean(name: String): String = name.trim().replace(spaces, " ")

    /** Comparison key: [clean] and lower case. */
    fun key(name: String): String = clean(name).lowercase(Locale.ROOT)
}
