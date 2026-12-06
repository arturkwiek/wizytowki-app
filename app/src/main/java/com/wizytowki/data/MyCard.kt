package com.wizytowki.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Moja wizytówka" (#151): the owner's own scanned card, shown at fairs as a photo or a QR code.
 * At most one card is marked; kept on the phone between launches.
 */
interface MyCardStore {
    val cardId: StateFlow<Long?>

    /** Marks [cardId] as the owner's card; an earlier mark moves to it. */
    fun mark(cardId: Long)

    fun clear()
}

@Singleton
class PrefsMyCardStore @Inject constructor(@ApplicationContext context: Context) : MyCardStore {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(prefs.getLong(KEY, NONE).takeIf { it != NONE })
    override val cardId: StateFlow<Long?> = state.asStateFlow()

    override fun mark(cardId: Long) {
        prefs.edit { putLong(KEY, cardId) }
        state.value = cardId
    }

    override fun clear() {
        prefs.edit { remove(KEY) }
        state.value = null
    }

    companion object {
        /** Also written by a restored backup (#146) at start, before this store exists. */
        const val PREFS = "my_card"
        const val KEY = "card_id"
        private const val NONE = -1L
    }
}
