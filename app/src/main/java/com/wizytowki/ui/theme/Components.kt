package com.wizytowki.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Up to two initials: first letters of the first two words ("Jan Kowalski" → "JK", "ACME S.A." → "AS"). */
fun initials(name: String): String =
    name.split(' ', '-').filter { w -> w.any { it.isLetterOrDigit() } }
        .take(2)
        .joinToString("") { w -> w.first { it.isLetterOrDigit() }.uppercase() }

/**
 * A round avatar with initials (docs/UI_REDESIGN.md, section 1). The colour pair is chosen from
 * the name, so a person keeps the same colour on every screen. An entry without a name is amber.
 */
@Composable
fun Avatar(name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val text = initials(name)
    val colors = WizytowkiTheme.colors
    val (background, foreground) = if (text.isEmpty()) {
        colors.warningContainerStrong to colors.warningOutline
    } else {
        colors.avatars[abs(name.lowercase().hashCode() % colors.avatars.size)]
    }
    Box(modifier.size(size).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Text(
            text.ifEmpty { "?" },
            color = foreground,
            fontWeight = FontWeight.Bold,
            // In the circle's own scale: a large system font must not push the initials out of it.
            fontSize = with(LocalDensity.current) { (size * 0.36f).toSp() },
        )
    }
}

/** A screen title or section heading for TalkBack: it can be jumped to by headings (#33). */
fun Modifier.asHeading(): Modifier = semantics { heading() }

/** Section heading: 13 sp bold, capitals, light blue (docs/UI_REDESIGN.md, section 1). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        // Read as written, not spelt out in capitals, and reachable by TalkBack's heading navigation.
        modifier = modifier.semantics {
            heading()
            contentDescription = text
        },
        style = MaterialTheme.typography.labelLarge,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = WizytowkiTheme.colors.sectionHeader,
    )
}
