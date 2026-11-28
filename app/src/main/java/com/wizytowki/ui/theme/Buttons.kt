package com.wizytowki.ui.theme

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.TextButton as M3TextButton

/*
 * Text and outlined buttons write in the light link blue (docs/UI_REDESIGN.md, section 1): the
 * brand blue #2F5BEA of filled buttons is too dark for text on the dark background (contrast 3.4:1).
 * Screens import these instead of the Material 3 ones; behaviour is the same.
 */

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(contentColor = WizytowkiTheme.colors.link),
    content: @Composable RowScope.() -> Unit,
) = M3TextButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, content = content)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(contentColor = WizytowkiTheme.colors.link),
    content: @Composable RowScope.() -> Unit,
) = M3OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, colors = colors, content = content)
