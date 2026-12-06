package com.wizytowki.di

import android.content.Context
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.ContactRepository
import com.wizytowki.data.RoomContactQueries
import com.wizytowki.ui.contact.ContentResolverExportTarget
import com.wizytowki.ui.contact.ExportTarget
import com.wizytowki.data.RoomContactRepository
import com.wizytowki.data.db.DatabaseKeyProvider
import com.wizytowki.data.db.WizytowkiDatabase
import com.wizytowki.data.db.dao.BusinessCardDao
import com.wizytowki.data.db.dao.CompanyDao
import com.wizytowki.data.db.dao.EmploymentHistoryDao
import com.wizytowki.data.db.dao.PersonDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.wizytowki.data.db.dao.EventDao
import com.wizytowki.data.ActiveEventStore
import com.wizytowki.data.EventQueries
import com.wizytowki.data.PrefsActiveEventStore
import com.wizytowki.data.MyCardStore
import com.wizytowki.data.PrefsMyCardStore
import com.wizytowki.data.RoomEventQueries
import com.wizytowki.data.backup.BackupManager
import com.wizytowki.data.backup.Backups

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Singleton
    @Provides
    fun provideDatabase(
        @ApplicationContext context: Context
    ): WizytowkiDatabase {
        return WizytowkiDatabase.getInstance(context, DatabaseKeyProvider(context).getPassphrase())
    }

    @Provides
    fun providePersonDao(db: WizytowkiDatabase): PersonDao = db.personDao()

    @Provides
    fun provideCompanyDao(db: WizytowkiDatabase): CompanyDao = db.companyDao()

    @Provides
    fun provideEventDao(db: WizytowkiDatabase): EventDao = db.eventDao()

    @Provides
    fun provideEmploymentHistoryDao(db: WizytowkiDatabase): EmploymentHistoryDao = db.employmentHistoryDao()

    @Provides
    fun provideBusinessCardDao(db: WizytowkiDatabase): BusinessCardDao = db.businessCardDao()

    @Provides
    fun provideContactRepository(repository: RoomContactRepository): ContactRepository = repository

    @Provides
    fun provideContactQueries(queries: RoomContactQueries): ContactQueries = queries

    @Provides
    fun provideExportTarget(target: ContentResolverExportTarget): ExportTarget = target

    @Provides
    fun provideEventQueries(queries: RoomEventQueries): EventQueries = queries

    @Provides
    fun provideActiveEventStore(store: PrefsActiveEventStore): ActiveEventStore = store

    @Provides
    fun provideMyCardStore(store: PrefsMyCardStore): MyCardStore = store

    @Provides
    fun provideBackups(manager: BackupManager): Backups = manager
}
