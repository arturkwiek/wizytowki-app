package com.wizytowki.ui.preview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.ui.test.onNodeWithContentDescription
import com.wizytowki.data.EventSummary

/** Scan date, event and optional place (WF-24, WF-37). */
@RunWith(AndroidJUnit4::class)
class MeetingSectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val targi = EventSummary(5, "Targi w Łodzi", cards = 2)

    /** WF-37: the event is chosen from the list (or created), not typed; the place is explained before asking. */
    @Test
    fun eventIsChosenAndPlaceExplainedBeforeAsking() {
        var eventId by mutableStateOf<Long?>(null)
        var created = ""
        compose.setContent {
            MeetingSection(
                event = if (eventId == 5L) targi else null,
                events = listOf(targi),
                location = "",
                enabled = true,
                onChooseEvent = { eventId = it },
                onCreateEvent = { created = it },
                onLocation = {},
            )
        }

        compose.onNodeWithText(context.getString(R.string.event_none)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.event_pick)).performClick()
        compose.onNodeWithText("Targi w Łodzi").performClick()
        assertEquals(5L, eventId)

        compose.onNodeWithContentDescription(context.getString(R.string.event_unassign)).performClick()
        assertEquals(null, eventId)

        compose.onNodeWithText(context.getString(R.string.event_pick)).performClick()
        compose.onNodeWithText(context.getString(R.string.event_new_name)).performTextInput("Meetup")
        compose.onNodeWithText(context.getString(R.string.event_create)).performClick()
        assertEquals("Meetup", created)

        compose.onNodeWithText(context.getString(R.string.meeting_location_purpose)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.meeting_add_location)).assertIsDisplayed()
    }

    @Test
    fun placeCanBeRemoved() {
        var location by mutableStateOf("52.40640, 16.92520")
        compose.setContent {
            MeetingSection(null, emptyList(), location, enabled = true, onChooseEvent = {}, onCreateEvent = {}, onLocation = { location = it })
        }

        compose.onNodeWithText("52.40640, 16.92520").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.meeting_remove_location)).performClick()
        assertEquals("", location)
    }
}
