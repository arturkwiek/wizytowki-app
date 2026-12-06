package com.wizytowki.ui.settings

import com.wizytowki.data.backup.BackupException
import com.wizytowki.data.backup.BackupManifest
import com.wizytowki.data.backup.Backups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {
    private val manifest = BackupManifest(4, "2026-12-06T10:15", "test", persons = 7, cards = 14, photos = listOf("a.jpg"))

    private val calls = mutableListOf<String>()
    private var failure: Exception? = null
    private val passwords = mutableListOf<CharArray>()

    private val backups = object : Backups {
        override suspend fun create(uri: String, password: CharArray): BackupManifest {
            calls += "create $uri ${String(password)}"
            passwords += password
            failure?.let { throw it }
            return manifest
        }

        override suspend fun prepare(uri: String, password: CharArray): BackupManifest {
            calls += "prepare $uri ${String(password)}"
            passwords += password
            failure?.let { throw it }
            return manifest
        }

        override suspend fun stage(manifest: BackupManifest) {
            calls += "stage"
            failure?.let { throw it }
        }

        override suspend fun discard() {
            calls += "discard"
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `backup is written with the chosen password, which is then wiped`() {
        val vm = BackupViewModel(backups)
        vm.choosePassword("tajne hasło".toCharArray())
        vm.create("content://kopia")

        assertEquals(listOf("create content://kopia tajne hasło"), calls)
        assertEquals(BackupState.Created(manifest), vm.state.value)
        assertTrue(passwords.single().all { it == ' ' })
    }

    @Test
    fun `cancelled save dialog writes nothing`() {
        val vm = BackupViewModel(backups)
        vm.choosePassword("tajne hasło".toCharArray())
        vm.create(null)
        vm.create("content://później")

        assertTrue(calls.isEmpty())
        assertEquals(BackupState.Idle, vm.state.value)
    }

    @Test
    fun `failed backup is reported`() {
        failure = java.io.IOException("disk full")
        val vm = BackupViewModel(backups)
        vm.choosePassword("tajne hasło".toCharArray())
        vm.create("content://kopia")

        assertEquals(BackupState.Failed(BackupProblem.CREATE_FAILED), vm.state.value)
    }

    @Test
    fun `checked backup waits for confirmation, then restarts`() {
        val vm = BackupViewModel(backups)
        vm.check("content://kopia", "hasło".toCharArray())
        assertEquals(BackupState.Ready(manifest), vm.state.value)
        assertEquals(listOf("prepare content://kopia hasło"), calls)

        vm.restore()

        assertEquals(listOf("prepare content://kopia hasło", "stage"), calls)
        assertEquals(BackupState.Restarting, vm.state.value)
    }

    @Test
    fun `giving up a checked backup discards it`() {
        val vm = BackupViewModel(backups)
        vm.check("content://kopia", "hasło".toCharArray())
        vm.dismiss()

        assertEquals("discard", calls.last())
        assertEquals(BackupState.Idle, vm.state.value)
    }

    @Test
    fun `problems of a backup file are told apart`() {
        listOf(
            BackupException.WrongPassword() to BackupProblem.WRONG_PASSWORD,
            BackupException.NotABackup() to BackupProblem.NOT_A_BACKUP,
            BackupException.TooNew(1, 5) to BackupProblem.TOO_NEW,
            BackupException.Damaged("chunk 3") to BackupProblem.DAMAGED,
            java.io.IOException("cannot open") to BackupProblem.DAMAGED,
        ).forEach { (error, problem) ->
            failure = error
            val vm = BackupViewModel(backups)
            vm.check("content://kopia", "hasło".toCharArray())
            assertEquals(BackupState.Failed(problem), vm.state.value)
        }
    }

    @Test
    fun `failed staging discards the prepared backup`() {
        val vm = BackupViewModel(backups)
        vm.check("content://kopia", "hasło".toCharArray())
        failure = IllegalStateException("no space")
        vm.restore()

        assertEquals(listOf("prepare content://kopia hasło", "stage", "discard"), calls)
        assertEquals(BackupState.Failed(BackupProblem.DAMAGED), vm.state.value)
    }
}
