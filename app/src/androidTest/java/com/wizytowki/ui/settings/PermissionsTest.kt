package com.wizytowki.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only the permissions the app needs, each with its purpose (WNF-04, #35). */
@RunWith(AndroidJUnit4::class)
class PermissionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun onlyApproximateLocationAndNoInternet() {
        @Suppress("DEPRECATION")
        val requested = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        // The second is Android's own, for receivers inside the app; the user never sees it.
        assertEquals(setOf(Manifest.permission.ACCESS_COARSE_LOCATION, "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"), requested)
    }

    private fun show(granted: Boolean, onOpen: () -> Unit = {}) = compose.setContent {
        Column(Modifier.verticalScroll(rememberScrollState())) { PermissionsCard(granted, onOpen) }
    }

    @Test
    fun explainsEveryPermissionAndOpensSettings() {
        var opened = 0
        show(granted = false) { opened++ }
        compose.onNodeWithText(context.getString(R.string.permission_location_off)).assertExists()
        listOf(R.string.permission_location_purpose, R.string.permission_camera_purpose, R.string.permission_microphone_purpose, R.string.permission_internet_purpose)
            .forEach { compose.onNodeWithText(context.getString(it)).performScrollTo() }
        compose.onNodeWithText(context.getString(R.string.permission_open_settings)).performScrollTo().performClick()
        assertEquals(1, opened)
    }

    @Test
    fun showsGrantedLocation() {
        show(granted = true)
        compose.onNodeWithText(context.getString(R.string.permission_location_on)).assertExists()
    }
}
