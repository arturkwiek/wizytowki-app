package com.wizytowki.ui.contact

import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.export.ContactExport
import com.wizytowki.data.export.ExportFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** #136: the save dialog gets each format's own MIME type, which Android maps back to the extension. */
@RunWith(AndroidJUnit4::class)
class ExportDocumentTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun saveDialogGetsTheFormatsType() {
        val expected = mapOf(ExportFormat.JSON to "application/json", ExportFormat.CSV to "text/csv", ExportFormat.VCARD to "text/vcard")
        ExportFormat.entries.forEach { format ->
            val intent = CreateTypedDocument().createIntent(context, ContactExport.fileName(format) to format.mimeType)
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
            assertEquals(expected.getValue(format), intent.type)
            assertEquals(ContactExport.fileName(format), intent.getStringExtra(Intent.EXTRA_TITLE))
            // The phone knows the extension of the type, so a second file becomes "name (1).ext".
            assertEquals(format.extension, MimeTypeMap.getSingleton().getExtensionFromMimeType(format.mimeType))
        }
    }
}
