package com.wizytowki.data

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wizytowki.data.db.WizytowkiDatabase
import com.wizytowki.domain.ContactDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Saving a scanned contact into the real Room schema (#98), in memory. */
@RunWith(AndroidJUnit4::class)
class ContactRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, WizytowkiDatabase::class.java).build()
    private val repository = RoomContactRepository(db, CardPhotoStore(context))

    @After
    fun tearDown() = db.close()

    private fun photo(name: String): String {
        val file = File(context.cacheDir, name).apply { writeText("jpeg $name") }
        return Uri.fromFile(file).toString()
    }

    @Test
    fun savesPersonCompanyPositionAndCard() = runBlocking {
        val contact = ContactDraft(
            firstName = "Łukasz",
            lastName = "Żółkiewski",
            phones = listOf("+48600100200", "+48221234567"),
            emails = listOf("l.zolkiewski@acme.pl"),
            company = "ACME Sp. z o.o.",
            nip = "5260250995",
            positionPl = "Dyrektor handlowy",
            positionEn = "Sales Director",
            addressPl = "ul. Długa 5, 00-001 Warszawa",
        )

        val id = repository.saveNew(contact, ScanRecord(photo("front.jpg"), photo("back.jpg"), "OCR text")).personId

        val person = db.personDao().getPersonById(id).first()!!
        assertEquals("Łukasz", person.firstName)
        assertEquals(listOf("+48600100200", "+48221234567"), person.phones.splitLines())
        val company = db.companyDao().getCompanyById(person.currentCompanyId!!).first()!!
        assertEquals("ACME Sp. z o.o.", company.name)
        assertEquals("acme.pl", company.emailDomain)
        val job = db.employmentHistoryDao().getHistoryByPerson(id).first().single()
        assertEquals("Sales Director", job.positionEn)
        val card = db.businessCardDao().getCardsByPerson(id).first().single()
        assertEquals("OCR text", card.rawOcrText)
        assertTrue(File(card.frontPhotoPath).readText() == "jpeg front.jpg")
        assertTrue(File(card.backPhotoPath).exists())
    }

    @Test
    fun savedContactReadsBackTheSameData() = runBlocking {
        val contact = ContactDraft(
            firstName = "Grażyna",
            lastName = "Wiśniewska",
            phones = listOf("+48600100200"),
            emails = listOf("g.wisniewska@nt.pl"),
            company = "Nowe Technologie S.A.",
            positionPl = "Księgowa",
            departmentEn = "Finance",
            addressEn = "5 Polna Street, 00-625 Warsaw",
        )
        val id = repository.saveNew(contact, ScanRecord(photo("f3.jpg"), null, "")).personId

        val saved = repository.savedContacts().single()
        assertEquals(id, saved.personId)
        assertEquals(contact, saved.contact)
    }

    @Test
    fun updateKeepsPersonAndAddsTheCard() = runBlocking {
        val first = ContactDraft(firstName = "Jan", lastName = "Kowalski", phones = listOf("+48600100200"), company = "ACME S.A.", positionPl = "Kierownik")
        val id = repository.saveNew(first, ScanRecord(photo("u1.jpg"), null, "1")).personId
        val saved = repository.savedContacts().single()

        val merged = first.copy(phones = listOf("+48600100200", "+48221234567"), company = "ACME s.a.", positionPl = "Dyrektor")
        repository.update(saved, merged, ScanRecord(photo("u2.jpg"), null, "2"))

        val after = repository.savedContacts().single()
        assertEquals(id, after.personId)
        assertEquals(saved.companyId, after.companyId)
        assertEquals(merged, after.contact)
        assertEquals(2, db.businessCardDao().getCardsByPerson(id).first().size)
        assertEquals(1, db.employmentHistoryDao().getHistoryByPerson(id).first().size)
    }

    @Test
    fun newCompanyEndsThePreviousJob() = runBlocking {
        val first = ContactDraft(firstName = "Anna", lastName = "Nowak", company = "Stara Firma Sp. z o.o.", positionPl = "Analityk")
        val id = repository.saveNew(first, ScanRecord(photo("j1.jpg"), null, "")).personId
        val saved = repository.savedContacts().single()

        repository.update(saved, first.copy(company = "Nowa Firma S.A.", positionPl = "Kierownik"), ScanRecord(photo("j2.jpg"), null, ""))

        val jobs = db.employmentHistoryDao().getHistoryByPerson(id).first()
        assertEquals(2, jobs.size)
        assertEquals("Analityk", jobs.single { !it.isCurrent }.positionPl)
        assertEquals("Kierownik", jobs.single { it.isCurrent }.positionPl)
        assertEquals("Nowa Firma S.A.", repository.savedContacts().single().contact.company)
    }

    @Test
    fun personWithoutCompanyAndBack() = runBlocking {
        val id = repository.saveNew(ContactDraft(firstName = "Anna", phones = listOf("+48600100200")), ScanRecord(photo("f2.jpg"), null, "")).personId

        val person = db.personDao().getPersonById(id).first()!!
        assertNull(person.currentCompanyId)
        assertEquals("", db.businessCardDao().getCardsByPerson(id).first().single().backPhotoPath)
    }

    @Test
    fun commentIsSavedAndLaterNotesAreAdded() = runBlocking {
        val first = ContactDraft(firstName = "Ewa", lastName = "Lis", comment = "Targi Poznań")
        val id = repository.saveNew(first, ScanRecord(photo("c1.jpg"), null, "")).personId
        repository.update(repository.savedContacts().single(), first.copy(comment = "Oferta wysłana"), ScanRecord(photo("c2.jpg"), null, ""))

        assertEquals("Targi Poznań\n\nOferta wysłana", db.personDao().getPersonById(id).first()!!.comment)
    }

    @Test
    fun eventAndPlaceAreStoredWithTheCard() = runBlocking {
        val eventId = RoomEventQueries(db).create("Targi Infosystem", null, null)
        val id = repository.saveNew(ContactDraft(firstName = "Ola"), ScanRecord(photo("e1.jpg"), null, "", "52.40640, 16.92520", eventId)).personId
        val card = db.businessCardDao().getCardsByPerson(id).first().single()
        assertEquals(eventId, card.eventId)
        assertEquals("52.40640, 16.92520", card.location)
    }

    /** #144: a position without a company name is kept, and no company without a name is created. */
    @Test
    fun positionWithoutCompanyNameCreatesNoCompany() = runBlocking {
        val change = repository.saveNew(
            ContactDraft(firstName = "Artur", positionEn = "Founder", websites = listOf("visionrd.pl")),
            ScanRecord(photo("p1.jpg"), null, ""),
        )
        assertTrue(db.companyDao().getAllCompanies().first().isEmpty())
        val job = db.employmentHistoryDao().getHistoryByPerson(change.personId).first().single()
        assertNull(job.companyId)
        assertEquals("Founder", job.positionEn)
        assertNull(db.personDao().getPersonById(change.personId).first()!!.currentCompanyId)

        // A later card with the same position and still no company: the same job, no new company.
        val saved = repository.savedContacts().single()
        repository.update(saved, ContactDraft(firstName = "Artur", positionEn = "Founder & CEO"), ScanRecord(photo("p2.jpg"), null, ""))
        assertTrue(db.companyDao().getAllCompanies().first().isEmpty())
        assertEquals(listOf("Founder & CEO"), db.employmentHistoryDao().getHistoryByPerson(change.personId).first().map { it.positionEn })

        // The company name given later: a named company and a new current job.
        repository.update(repository.savedContacts().single(), ContactDraft(firstName = "Artur", company = "VISION R&D", positionEn = "Founder"), ScanRecord(photo("p3.jpg"), null, ""))
        assertEquals(listOf("VISION R&D"), db.companyDao().getAllCompanies().first().map { it.name })
    }

    @Test
    fun undoOfNewContactRemovesEverything() = runBlocking {
        val change = repository.saveNew(ContactDraft(firstName = "Ewa", company = "ACME S.A.", positionPl = "Prezes"), ScanRecord(photo("x1.jpg"), photo("x2.jpg"), ""))
        val photos = change.cardPhotos
        assertEquals(2, photos.size)

        repository.undo(change)

        assertTrue(repository.savedContacts().isEmpty())
        assertTrue(db.companyDao().getAllCompanies().first().isEmpty())
        assertTrue(db.businessCardDao().getAllCards().first().isEmpty())
        assertTrue(photos.none { File(it).exists() })
    }

    @Test
    fun undoOfUpdateRestoresThePreviousContact() = runBlocking {
        val first = ContactDraft(firstName = "Anna", lastName = "Nowak", company = "Stara Firma Sp. z o.o.", positionPl = "Analityk", comment = "notatka")
        val id = repository.saveNew(first, ScanRecord(photo("y1.jpg"), null, "")).personId
        val before = repository.savedContacts().single()

        val change = repository.update(before, first.copy(company = "Nowa Firma S.A.", positionPl = "Kierownik", comment = "druga"), ScanRecord(photo("y2.jpg"), null, ""))
        repository.undo(change)

        val after = repository.savedContacts().single()
        assertEquals(before, after)
        assertEquals("notatka", db.personDao().getPersonById(id).first()!!.comment)
        assertEquals(1, db.businessCardDao().getCardsByPerson(id).first().size)
        assertEquals(listOf("Analityk"), db.employmentHistoryDao().getHistoryByPerson(id).first().map { it.positionPl })
        assertEquals(1, db.companyDao().getAllCompanies().first().size)
    }

    @Test
    fun peopleOfOneCompanyShareItsRecord() = runBlocking {
        val first = repository.saveNew(
            ContactDraft(firstName = "Jan", lastName = "Kowalski", emails = listOf("jan@acme.pl"), company = "ACME Sp. z o.o.", positionPl = "Prezes"),
            ScanRecord(photo("k1.jpg"), null, ""),
        )
        val second = repository.saveNew(
            ContactDraft(firstName = "Anna", lastName = "Nowak", emails = listOf("anna@acme.pl"), company = "Acme sp. z o. o.", nip = "5260250995", positionPl = "Księgowa"),
            ScanRecord(photo("k2.jpg"), null, ""),
        )

        val companies = db.companyDao().getAllCompanies().first()
        assertEquals(1, companies.size)
        assertEquals("ACME Sp. z o.o.", companies.single().name)
        assertEquals("5260250995", companies.single().nip)
        assertEquals(setOf(companies.single().id), repository.savedContacts().map { it.companyId }.toSet())

        // Undo of the second person keeps the shared company, without the NIP it brought.
        repository.undo(second)
        assertEquals("", db.companyDao().getAllCompanies().first().single().nip)
        assertEquals(first.personId, repository.savedContacts().single().personId)
    }

    @Test
    fun movingToAKnownCompanyLinksIt() = runBlocking {
        repository.saveNew(ContactDraft(firstName = "Jan", lastName = "Kowalski", company = "Nowa Firma S.A."), ScanRecord(photo("m1.jpg"), null, ""))
        val anna = ContactDraft(firstName = "Anna", lastName = "Nowak", company = "Stara Firma Sp. z o.o.")
        val id = repository.saveNew(anna, ScanRecord(photo("m2.jpg"), null, "")).personId
        val saved = repository.savedContacts().single { it.personId == id }

        repository.update(saved, anna.copy(company = "NOWA FIRMA SA"), ScanRecord(photo("m3.jpg"), null, ""))

        assertEquals(2, db.companyDao().getAllCompanies().first().size)
        val jan = repository.savedContacts().single { it.personId != id }
        assertEquals(jan.companyId, repository.savedContacts().single { it.personId == id }.companyId)
    }

    @Test
    fun mergeJoinsCardsHistoryAndComments() = runBlocking {
        val jan = repository.saveNew(
            ContactDraft(firstName = "Jan", lastName = "Kowalski", phones = listOf("+48600100200"), company = "ACME S.A.", positionPl = "Prezes", comment = "pierwszy"),
            ScanRecord(photo("g1.jpg"), null, ""),
        )
        val janek = repository.saveNew(
            ContactDraft(firstName = "Janek", lastName = "Kowalski", emails = listOf("jan@stara.pl"), company = "Stara Firma Sp. z o.o.", positionPl = "Analityk", comment = "drugi"),
            ScanRecord(photo("g2.jpg"), null, ""),
        )
        val keep = repository.savedContacts().single { it.personId == jan.personId }

        repository.mergePeople(keep, janek.personId, keep.contact.copy(emails = listOf("jan@stara.pl")))

        val people = repository.savedContacts()
        assertEquals(listOf(jan.personId), people.map { it.personId })
        assertEquals(listOf("jan@stara.pl"), people.single().contact.emails)
        assertEquals("ACME S.A.", people.single().contact.company)
        assertEquals(2, db.businessCardDao().getCardsByPerson(jan.personId).first().size)
        val jobs = db.employmentHistoryDao().getHistoryByPerson(jan.personId).first()
        assertEquals(setOf("Prezes" to true, "Analityk" to false), jobs.map { it.positionPl to it.isCurrent }.toSet())
        assertEquals("pierwszy\n\ndrugi", db.personDao().getPersonById(jan.personId).first()!!.comment)
    }

    @Test
    fun splitMovesTheCardToANewPerson() = runBlocking {
        val first = ContactDraft(firstName = "Jan", lastName = "Kowalski", company = "ACME S.A.")
        val jan = repository.saveNew(first, ScanRecord(photo("s1.jpg"), null, "jan")).personId
        repository.update(repository.savedContacts().single(), first, ScanRecord(photo("s2.jpg"), null, "anna"))
        val annaCard = db.businessCardDao().getCardsByPerson(jan).first().single { it.rawOcrText == "anna" }

        val anna = repository.splitCard(annaCard.id, ContactDraft(firstName = "Anna", lastName = "Nowak", company = "ACME SA", positionPl = "Księgowa"))

        assertEquals(listOf("jan"), db.businessCardDao().getCardsByPerson(jan).first().map { it.rawOcrText })
        assertEquals(listOf("anna"), db.businessCardDao().getCardsByPerson(anna).first().map { it.rawOcrText })
        val people = repository.savedContacts()
        assertEquals(2, people.size)
        assertEquals(1, people.map { it.companyId }.toSet().size)
        assertEquals("Księgowa", people.single { it.personId == anna }.contact.positionPl)
    }

    @Test
    fun editCorrectsDataWithoutHistoryAndNotesAreAdded() = runBlocking {
        val first = ContactDraft(firstName = "Lukasz", lastName = "Kowalski", company = "ACME S.A.", positionPl = "Kierownk", comment = "z targów")
        val id = repository.saveNew(first, ScanRecord(photo("e1.jpg"), null, "")).personId

        repository.editContact(id, first.copy(firstName = "Łukasz", positionPl = "Kierownik", addressPl = "ul. Długa 5, 00-001 Warszawa", comment = ""))
        repository.addNote(id, "Oddzwonić w piątek")

        val after = repository.savedContacts().single()
        assertEquals("Łukasz", after.contact.firstName)
        assertEquals("Kierownik", after.contact.positionPl)
        assertEquals("ul. Długa 5, 00-001 Warszawa", after.contact.addressPl)
        assertEquals(1, db.employmentHistoryDao().getHistoryByPerson(id).first().size)
        assertEquals("z targów\n\nOddzwonić w piątek", db.personDao().getPersonById(id).first()!!.comment)
    }

    @Test
    fun editToAnotherCompanyMovesTheCurrentJob() = runBlocking {
        val id = repository.saveNew(ContactDraft(firstName = "Ewa", company = "Akme"), ScanRecord(photo("e2.jpg"), null, "")).personId

        repository.editContact(id, ContactDraft(firstName = "Ewa", company = "Zupełnie Inna Sp. z o.o."))

        val jobs = db.employmentHistoryDao().getHistoryByPerson(id).first()
        assertEquals(1, jobs.size)
        assertEquals("Zupełnie Inna Sp. z o.o.", repository.savedContacts().single().contact.company)
    }

    @Test
    fun deletePersonRemovesCardsAndPhotosButKeepsTheCompany() = runBlocking {
        val jan = repository.saveNew(ContactDraft(firstName = "Jan", company = "ACME S.A."), ScanRecord(photo("d1.jpg"), photo("d2.jpg"), ""))
        val anna = repository.saveNew(ContactDraft(firstName = "Anna", company = "ACME S.A."), ScanRecord(photo("d3.jpg"), null, ""))
        val photos = jan.cardPhotos

        repository.deletePerson(jan.personId)

        assertEquals(listOf(anna.personId), repository.savedContacts().map { it.personId })
        assertTrue(db.businessCardDao().getCardsByPerson(jan.personId).first().isEmpty())
        assertTrue(db.employmentHistoryDao().getHistoryByPerson(jan.personId).first().isEmpty())
        assertTrue(photos.none { File(it).exists() })
        assertEquals(1, db.companyDao().getAllCompanies().first().size)
    }

    @Test
    fun deleteCardKeepsThePerson() = runBlocking {
        val first = ContactDraft(firstName = "Ola")
        val id = repository.saveNew(first, ScanRecord(photo("d4.jpg"), null, "1")).personId
        val second = repository.update(repository.savedContacts().single(), first, ScanRecord(photo("d5.jpg"), null, "2"))

        repository.deleteCard(second.cardId)

        assertEquals(listOf("1"), db.businessCardDao().getCardsByPerson(id).first().map { it.rawOcrText })
        assertTrue(second.cardPhotos.none { File(it).exists() })
        assertEquals("Ola", repository.savedContacts().single().contact.firstName)
    }

    @Test
    fun manualContactWithoutCard() = runBlocking {
        repository.saveNew(ContactDraft(firstName = "Jan", company = "ACME S.A."), ScanRecord(photo("m0.jpg"), null, ""))

        val id = repository.addContact(ContactDraft(firstName = "Łucja", lastName = "Wiśniewska", company = "Acme SA", positionPl = "Prezes", comment = "z rozmowy"))

        val saved = repository.savedContacts().single { it.personId == id }
        assertEquals("Prezes", saved.contact.positionPl)
        assertEquals(1, db.companyDao().getAllCompanies().first().size)
        assertTrue(db.businessCardDao().getCardsByPerson(id).first().isEmpty())
        assertEquals("z rozmowy", db.personDao().getPersonById(id).first()!!.comment)
    }

    @Test
    fun companyCardWithoutPersonAndItsUndo() = runBlocking {
        val queries = RoomContactQueries(db)
        val jan = repository.saveNew(ContactDraft(firstName = "Jan", company = "Nursee Sp. z o.o.", emails = listOf("jan@nursee.ai")), ScanRecord(photo("n1.jpg"), null, ""))
        val companyId = repository.savedContacts().single().companyId!!

        val change = repository.saveCompanyCard(
            ContactDraft(company = "NURSEE SP. Z O.O.", nip = "7011303009", phones = listOf("+48510002513"), emails = listOf("contact@nursee.ai")),
            ScanRecord(photo("n2.jpg"), photo("n3.jpg"), "Nursee"),
        )

        // Linked to the existing company, no new person.
        assertEquals(listOf(jan.personId), repository.savedContacts().map { it.personId })
        val details = queries.company(companyId).first()!!
        assertEquals("7011303009", details.company.nip)
        assertEquals("+48510002513", details.company.phones)
        assertEquals("contact@nursee.ai", details.company.emails)
        assertEquals(1, details.cards.size)
        assertEquals(1, details.people.size)
        assertTrue(db.businessCardDao().getCardsByPerson(jan.personId).first().none { it.companyId != null })

        repository.undo(change)
        val after = queries.company(companyId).first()!!
        assertEquals("", after.company.nip)
        assertEquals("", after.company.phones)
        assertTrue(after.cards.isEmpty())
        assertTrue(change.cardPhotos.none { File(it).exists() })
    }

    @Test
    fun companyCardCreatesANewCompany() = runBlocking {
        val change = repository.saveCompanyCard(ContactDraft(company = "Nursee Sp. z o.o.", phones = listOf("+48510002513")), ScanRecord(photo("n4.jpg"), null, ""))

        assertTrue(repository.savedContacts().isEmpty())
        assertEquals(listOf("Nursee Sp. z o.o."), db.companyDao().getAllCompanies().first().map { it.name })
        repository.undo(change)
        assertTrue(db.companyDao().getAllCompanies().first().isEmpty())
    }

    /** WF-36: undo removes the card, never the event – events are created on purpose (WF-37). */
    @Test
    fun undoKeepsTheEvent() = runBlocking {
        val eventId = RoomEventQueries(db).create("Targi Infosystem", null, null)
        val change = repository.saveNew(ContactDraft(firstName = "Jan"), ScanRecord(photo("e1.jpg"), null, "", eventId = eventId))
        repository.undo(change)
        assertEquals(listOf("Targi Infosystem"), db.eventDao().getAllEvents().first().map { it.name })

        val noEvent = repository.saveNew(ContactDraft(firstName = "Ola"), ScanRecord(photo("e4.jpg"), null, ""))
        assertNull(db.businessCardDao().getCardsByPerson(noEvent.personId).first().single().eventId)
    }

    /** WF-37: a chosen event is used as it is; the same name creates no second event; undo keeps it. */
    @Test
    fun chosenEventAndEventQueries() = runBlocking {
        val events = RoomEventQueries(db)
        val day = java.time.LocalDate.of(2026, 11, 28)
        val id = events.create("Targi Infosystem", day, day.plusDays(1), "Poznań")
        assertEquals(id, events.create("  targi  infosystem ", null, null))

        val change = repository.saveNew(ContactDraft(firstName = "Jan"), ScanRecord(photo("c1.jpg"), null, "", eventId = id))
        repository.saveNew(ContactDraft(firstName = "Ewa"), ScanRecord(photo("c2.jpg"), null, "", eventId = id))

        val summary = events.events().first().single()
        assertEquals("Targi Infosystem", summary.name)
        assertEquals("Poznań", summary.place)
        assertEquals(day.plusDays(1), summary.dateTo)
        assertEquals(2, summary.cards)

        repository.undo(change)
        assertEquals(1, events.event(id).first()!!.cards)
    }
}
