package com.wizytowki

import android.app.Application
import com.wizytowki.data.backup.BackupManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WizytowkiApplication : Application() {
    override fun onCreate() {
        // A restored backup (#146) is put in place before Hilt creates anything that opens the database.
        BackupManager.applyPendingRestore(this)
        super.onCreate()
    }
}
