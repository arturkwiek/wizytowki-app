package com.wizytowki.ui.mycard

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wizytowki.R
import com.wizytowki.domain.QrCode
import com.wizytowki.ui.preview.decodeThumbnail
import com.wizytowki.ui.theme.OutlinedButton
import com.wizytowki.ui.theme.asHeading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Showing the owner's own card at a fair (#151): the photo on the whole screen (front and back) or
 * a vCard QR code to scan with any phone camera. The screen is at full brightness and stays on.
 */
@Composable
fun MyCardScreen(viewModel: MyCardViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    MyCardContent(state, onBack)
}

@Composable
fun MyCardContent(state: MyCardState, onBack: () -> Unit) {
    when (state) {
        MyCardState.Loading -> Unit
        MyCardState.NotSet -> NotSet(onBack)
        is MyCardState.Ready -> {
            ShowMode()
            Show(state, onBack)
        }
    }
}

private enum class Mode(val label: Int) { PHOTO(R.string.my_card_photo), QR(R.string.my_card_qr) }

@Composable
private fun Show(state: MyCardState.Ready, onBack: () -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(Mode.PHOTO.ordinal) }
    var side by rememberSaveable { mutableIntStateOf(0) }
    // A card always has a front photo; without one only the code can be shown.
    val qr = Mode.entries[mode] == Mode.QR || state.photos.isEmpty()
    Column(Modifier.fillMaxSize().background(if (qr) Color.White else Color.Black)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TabRow(selectedTabIndex = mode, modifier = Modifier.weight(1f)) {
                Mode.entries.forEach { m ->
                    Tab(
                        selected = mode == m.ordinal,
                        onClick = { mode = m.ordinal },
                        text = { Text(stringResource(m.label)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            FilledIconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.my_card_close))
            }
        }
        if (qr) {
            QrPanel(state, Modifier.weight(1f))
        } else {
            val photos = state.photos
            val shown = side.coerceAtMost(photos.lastIndex)
            // Tapping the photo turns the card over, like the button below.
            Photo(
                "file://${photos[shown]}",
                Modifier.weight(1f).fillMaxWidth().clickable(enabled = photos.size > 1, role = Role.Button) { side = 1 - shown },
            )
            if (photos.size > 1) {
                FilledTonalButton(
                    onClick = { side = 1 - shown },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (shown == 0) R.string.my_card_back else R.string.my_card_front))
                }
            }
        }
    }
}

@Composable
private fun Photo(uri: String, modifier: Modifier) {
    val bitmap by produceState<Bitmap?>(null, uri) { value = withContext(Dispatchers.IO) { decodeThumbnail(uri, target = 2048) } }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image == null) {
            CircularProgressIndicator()
        } else {
            Image(
                image.asImageBitmap(),
                contentDescription = stringResource(R.string.photo_full_screen),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Black modules on white, with the quiet zone of 4 modules the QR standard asks for. */
@Composable
private fun QrPanel(state: MyCardState.Ready, modifier: Modifier) {
    val description = stringResource(R.string.my_card_qr_description)
    Column(
        modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        QrImage(
            state.qr,
            Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1f).semantics { contentDescription = description },
        )
        val name = listOf(state.contact.firstName, state.contact.lastName).filter { it.isNotBlank() }.joinToString(" ")
        if (name.isNotEmpty()) Text(name, color = Color.Black, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (state.contact.company.isNotBlank()) Text(state.contact.company, color = Color.Black, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.my_card_qr_hint),
            color = Color.DarkGray,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QrImage(qr: QrCode, modifier: Modifier) {
    Canvas(modifier.background(Color.White)) {
        val modules = qr.size + 2 * QUIET_ZONE
        // Whole pixels per module, so all modules are the same size and the edges stay sharp.
        val cell = (size.minDimension / modules).toInt().coerceAtLeast(1).toFloat()
        val start = (size.minDimension - cell * modules) / 2 + cell * QUIET_ZONE
        for (y in 0 until qr.size) {
            for (x in 0 until qr.size) {
                if (qr.isDark(x, y)) drawRect(Color.Black, Offset(start + x * cell, start + y * cell), Size(cell, cell))
            }
        }
    }
}

@Composable
private fun NotSet(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.my_card_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.asHeading())
        Text(stringResource(R.string.my_card_not_set), style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_back))
        }
    }
}

/** Full brightness and the screen kept on while the card is shown; both are restored on leaving. */
@Composable
private fun ShowMode() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val before = window?.attributes?.screenBrightness
        window?.attributes = window?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            window?.attributes = window?.attributes?.apply {
                screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val QUIET_ZONE = 4
