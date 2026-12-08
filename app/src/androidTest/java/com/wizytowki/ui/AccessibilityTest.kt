package com.wizytowki.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wizytowki.data.ContactDetails
import com.wizytowki.domain.CardMerger
import com.wizytowki.domain.ContactDraft
import com.wizytowki.ui.contact.ContactCard
import com.wizytowki.ui.preview.ContactForm
import com.wizytowki.ui.theme.SectionHeader
import com.wizytowki.ui.theme.WizytowkiAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Accessibility (#33, UI-11): every touch target at least 48 dp, also with the largest system
 * font; screen titles and section headings are headings for TalkBack.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    private val details = ContactDetails(
        1, 42,
        ContactDraft(
            firstName = "Łukasz", lastName = "Żółkiewski", phones = listOf("+48 600 100 200"), emails = listOf("l.z@acme.pl"),
            company = "ACME S.A.", positionPl = "Prezes", positionEn = "CEO",
        ),
        emptyList(),
    )

    private fun show(fontScale: Float = 1f, content: @Composable () -> Unit) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            WizytowkiAppTheme(useDarkTheme = false) { Column(Modifier.verticalScroll(rememberScrollState())) { content() } }
        }
    }

    /** Every clickable element is at least 48 × 48 dp. */
    private fun assertTouchTargets() {
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("no clickable elements", nodes.isNotEmpty())
        val small = nodes.filter { node ->
            with(compose.density) { node.size.width.toDp() < 48.dp || node.size.height.toDp() < 48.dp }
        }.map { node ->
            val label = node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString() +
                node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.joinToString()
            "'$label' ${with(compose.density) { "${node.size.width.toDp()} × ${node.size.height.toDp()}" }}"
        }
        assertTrue("too small: $small", small.isEmpty())
    }

    @Test
    fun contactCardTouchTargets() {
        show { ContactCard(details, onOpenCompany = {}) }
        assertTouchTargets()
    }

    @Test
    fun contactCardTouchTargetsWithLargestFont() {
        show(fontScale = 2f) { ContactCard(details, onOpenCompany = {}) }
        assertTouchTargets()
    }

    @Test
    fun contactFormTouchTargets() {
        show { ContactForm(details.contact, CardMerger.merge(emptyList()), emptySet(), enabled = true) { _, _ -> } }
        assertTouchTargets()
    }

    @Test
    fun namesAndSectionsAreHeadings() {
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        show {
            ContactCard(details, onOpenCompany = {})
            SectionHeader("Wydarzenia")
        }
        compose.onNodeWithText("Łukasz Żółkiewski").assert(heading)
        // Read as written, not spelt out letter by letter in capitals.
        compose.onNode(heading and SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Wydarzenia"))).assertExists()
    }
}
