package com.wizytowki.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wizytowki.data.backup.BackupException
import com.wizytowki.data.backup.BackupManifest
import com.wizytowki.data.backup.Backups
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why a backup could not be made or read (#146), as the screen explains it. */
enum class BackupProblem { WRONG_PASSWORD, NOT_A_BACKUP, TOO_NEW, DAMAGED, CREATE_FAILED }

sealed interface BackupState {
    data object Idle : BackupState

    /** Making the backup, checking it or building the restore. */
    data class Working(val task: Task) : BackupState

    data class Created(val manifest: BackupManifest) : BackupState

    /** The backup is complete and the password right; waiting for the user's confirmation. */
    data class Ready(val manifest: BackupManifest) : BackupState

    /** The restore is staged: the app starts again and puts it in place. */
    data object Restarting : BackupState

    data class Failed(val problem: BackupProblem) : BackupState

    enum class Task { CREATE, CHECK, RESTORE }
}

/** Encrypted backup and restore in Settings (#146). */
@HiltViewModel
class BackupViewModel @Inject constructor(private val backups: Backups) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    /** Password chosen before the system's save dialog; cleared as soon as it is used. */
    private var newPassword: CharArray? = null

    fun choosePassword(password: CharArray) {
        newPassword?.fill(' ')
        newPassword = password
    }

    /** The user picked where to save; [uri] null when the save dialog was cancelled. */
    fun create(uri: String?) {
        val password = newPassword ?: return
        newPassword = null
        if (uri == null) {
            password.fill(' ')
            return
        }
        run(BackupState.Task.CREATE, onFailure = { BackupProblem.CREATE_FAILED }) {
            try {
                BackupState.Created(backups.create(uri, password))
            } finally {
                password.fill(' ')
            }
        }
    }

    /** Checks the backup in [uri] with [password]; nothing is changed yet. */
    fun check(uri: String, password: CharArray) = run(BackupState.Task.CHECK, onFailure = ::problem) {
        try {
            BackupState.Ready(backups.prepare(uri, password))
        } finally {
            password.fill(' ')
        }
    }

    /** The user confirmed: the checked backup replaces the current data at the next start. */
    fun restore() {
        val ready = _state.value as? BackupState.Ready ?: return
        run(BackupState.Task.RESTORE, onFailure = { BackupProblem.DAMAGED }) {
            try {
                backups.stage(ready.manifest)
            } catch (e: Exception) {
                backups.discard()
                throw e
            }
            BackupState.Restarting
        }
    }

    /** Closes a message or gives up a checked backup. */
    fun dismiss() {
        if (_state.value is BackupState.Ready) viewModelScope.launch { backups.discard() }
        _state.value = BackupState.Idle
    }

    private fun run(task: BackupState.Task, onFailure: (Exception) -> BackupProblem, block: suspend () -> BackupState) {
        if (_state.value is BackupState.Working) return
        _state.value = BackupState.Working(task)
        viewModelScope.launch {
            _state.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackupState.Failed(onFailure(e))
            }
        }
    }

    private fun problem(e: Exception) = when (e) {
        is BackupException.WrongPassword -> BackupProblem.WRONG_PASSWORD
        is BackupException.NotABackup -> BackupProblem.NOT_A_BACKUP
        is BackupException.TooNew -> BackupProblem.TOO_NEW
        else -> BackupProblem.DAMAGED
    }

    override fun onCleared() {
        newPassword?.fill(' ')
    }

    companion object {
        /** Shorter passwords make a stolen backup easy to guess. */
        const val MIN_PASSWORD = 8
    }
}
