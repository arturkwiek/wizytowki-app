package com.wizytowki.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wizytowki.ui.theme.ActionScreen
import com.wizytowki.ui.theme.OutlinedButton
import com.wizytowki.ui.theme.WizytowkiAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One-handed use (UI-10, #34): the main buttons of a long form stay at the bottom of the screen,
 * shown without scrolling, also with the largest system font.
 */
@RunWith(AndroidJUnit4::class)
class OneHandTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float, onSave: () -> Unit = {}) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            WizytowkiAppTheme(useDarkTheme = false) {
                ActionScreen(
                    actions = {
                        OutlinedButton(onClick = {}, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Anuluj") }
                        Button(onClick = onSave, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Zapisz") }
                    },
                ) {
                    repeat(40) { Text("Pole formularza $it") }
                }
            }
        }
    }

    private fun assertAtTheBottom(fontScale: Float) {
        var saved = 0
        show(fontScale) { saved++ }
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val save = compose.onNodeWithText("Zapisz").assertIsDisplayed().getUnclippedBoundsInRoot()
        // In the lowest fifth of the screen, the thumb's area.
        assertTrue("save at ${save.top} of ${screen.bottom}", save.top > screen.bottom * 0.8f)
        compose.onNodeWithText("Anuluj").assertIsDisplayed()
        compose.onNodeWithText("Zapisz").performClick()
        assertEquals(1, saved)
    }

    @Test
    fun mainButtonsStayAtTheBottomOfALongForm() = assertAtTheBottom(1f)

    @Test
    fun mainButtonsStayAtTheBottomWithLargestFont() = assertAtTheBottom(2f)
}
