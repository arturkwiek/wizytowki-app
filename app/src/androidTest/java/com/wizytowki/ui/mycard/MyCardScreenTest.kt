package com.wizytowki.ui.mycard

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wizytowki.R
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.domain.ContactDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Showing "Moja wizytówka" at a fair (#151): photo front and back, QR code, bright screen kept on. */
@RunWith(AndroidJUnit4::class)
class MyCardScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val activity get() = compose.activity

    private fun photo(name: String): String {
        val file = File(activity.cacheDir, name)
        file.outputStream().use { Bitmap.createBitmap(90, 50, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return file.absolutePath
    }

    private fun ready(back: Boolean = true) = MyCardState.Ready(
        BusinessCardEntity(id = 5, personId = 7, frontPhotoPath = photo("front.jpg"), backPhotoPath = if (back) photo("back.jpg") else ""),
        ContactDraft(firstName = "Łukasz", lastName = "Żółkiewski", company = "Przykład R&D", emails = listOf("l@przyklad-rd.pl")),
    )

    @Test
    fun withoutAMarkedCardExplainsHowToMarkIt() {
        var back = false
        compose.setContent { MyCardContent(MyCardState.NotSet, onBack = { back = true }) }

        compose.onNodeWithText(activity.getString(R.string.my_card_not_set)).assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.action_back)).performClick()
        assertTrue(back)
    }

    @Test
    fun photoTurnsOverAndQrCodeShowsTheName() {
        var closed = false
        compose.setContent { MyCardContent(ready(), onBack = { closed = true }) }

        compose.onNodeWithText(activity.getString(R.string.my_card_back)).performClick()
        compose.onNodeWithText(activity.getString(R.string.my_card_front)).assertIsDisplayed()

        compose.onNodeWithText(activity.getString(R.string.my_card_qr)).performClick()
        compose.onNodeWithContentDescription(activity.getString(R.string.my_card_qr_description)).assertIsDisplayed()
        compose.onNodeWithText("Łukasz Żółkiewski").assertIsDisplayed()
        compose.onNodeWithText(activity.getString(R.string.my_card_qr_hint)).assertIsDisplayed()

        compose.onNodeWithContentDescription(activity.getString(R.string.my_card_close)).performClick()
        assertTrue(closed)
    }

    @Test
    fun cardWithoutBackHasNoTurnButton() {
        compose.setContent { MyCardContent(ready(back = false), onBack = {}) }

        compose.onNodeWithText(activity.getString(R.string.my_card_back)).assertDoesNotExist()
    }

    @Test
    fun screenIsBrightAndStaysOnOnlyWhileShowing() {
        var showing by mutableStateOf(true)
        val state = ready()
        compose.setContent { if (showing) MyCardContent(state, onBack = {}) }
        compose.waitForIdle()

        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL, activity.window.attributes.screenBrightness)
        assertTrue(keepsOn(activity.window.decorView))

        showing = false
        compose.waitForIdle()

        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, activity.window.attributes.screenBrightness)
        assertFalse(keepsOn(activity.window.decorView))
    }

    /** Whether [view] or any view inside it asks to keep the screen on. */
    private fun keepsOn(view: android.view.View): Boolean =
        view.keepScreenOn || (view is android.view.ViewGroup && (0 until view.childCount).any { keepsOn(view.getChildAt(it)) })
}
