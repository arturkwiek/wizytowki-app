package com.wizytowki.data

import com.wizytowki.data.db.WizytowkiDatabase
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.data.db.entities.CompanyEntity
import com.wizytowki.data.db.entities.EmploymentHistoryEntity
import com.wizytowki.data.db.entities.PersonEntity
import com.wizytowki.domain.ContactDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.flowOf

/** One row of a contact list: who, where and as what. */
data class ContactSummary(
    val personId: Long,
    val firstName: String,
    val lastName: String,
    val company: String,
    val position: String,
    /** Phones and e-mails, so a list can be searched by them too (#112). */
    val contactData: List<String> = emptyList(),
    /** When the person was added (date on the home list "Ostatnio dodane"). */
    val createdAt: LocalDateTime? = null,
) {
    val name: String get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
}

/** One row of the company list: the company and how many people work there (#112). */
data class CompanySummary(val companyId: Long, val name: String, val nip: String, val people: Int)

/** One job in the person's history (WF-34): company, position and dates; [dateTo] null while current. */
data class JobHistoryItem(
    /** Null: a position without a company (#144). */
    val companyId: Long?,
    val company: String,
    val position: String,
    val department: String,
    val dateFrom: LocalDateTime?,
    val dateTo: LocalDateTime?,
    val current: Boolean,
)

/**
 * Everything the person card shows (REQUIREMENTS 8a, screen 7; WF-34): current data, the job
 * history (newest first) and all scanned cards (newest first).
 */
data class ContactDetails(
    val personId: Long,
    val companyId: Long?,
    val contact: ContactDraft,
    val cards: List<BusinessCardEntity>,
    val jobs: List<JobHistoryItem> = emptyList(),
    /** Names of the events of [cards], by event id (WF-36). */
    val events: Map<Long, String> = emptyMap(),
) {
    /** The event name of one of [cards], or "". */
    fun eventOf(card: BusinessCardEntity): String = card.eventId?.let { events[it] }.orEmpty()
}

/**
 * Everything the company card shows (REQUIREMENTS 8a, screen 8): the company, its people and the
 * cards of the company itself (#126).
 */
data class CompanyDetails(
    val company: CompanyEntity,
    val people: List<ContactSummary>,
    val cards: List<BusinessCardEntity> = emptyList(),
)

/** Reading saved contacts for the screens; saving goes through [ContactRepository]. */
interface ContactQueries {
    fun recentContacts(limit: Int = 20): Flow<List<ContactSummary>>

    /** Newest by the date of adding, for "Ostatnio dodane" on the home screen. */
    fun newestContacts(limit: Int = 20): Flow<List<ContactSummary>> = recentContacts(limit)

    /** People met at the event (WF-38), alphabetically. */
    fun contactsAtEvent(eventId: Long): Flow<List<ContactSummary>> = flowOf(emptyList())

    /** One scanned card, e.g. "Moja wizytówka" (#151); null when it was deleted. */
    fun card(cardId: Long): Flow<BusinessCardEntity?> = flowOf(null)

    /** Everyone, alphabetically by last name (REQUIREMENTS 8a, screen 1: the database of people). */
    fun allContacts(): Flow<List<ContactSummary>>

    /** Companies with a name (a nameless record only holds someone's position), for the company list. */
    fun companies(): Flow<List<CompanySummary>>

    fun contact(personId: Long): Flow<ContactDetails?>

    fun company(companyId: Long): Flow<CompanyDetails?>
}

class RoomContactQueries @Inject constructor(private val db: WizytowkiDatabase) : ContactQueries {

    override fun recentContacts(limit: Int): Flow<List<ContactSummary>> = summaries(db.personDao().recentPersons(limit))

    override fun newestContacts(limit: Int): Flow<List<ContactSummary>> = summaries(db.personDao().newestPersons(limit))

    override fun contactsAtEvent(eventId: Long): Flow<List<ContactSummary>> = summaries(db.personDao().personsAtEvent(eventId))

    override fun allContacts(): Flow<List<ContactSummary>> = summaries(db.personDao().getAllPersons())

    override fun companies(): Flow<List<CompanySummary>> = combine(
        db.companyDao().getAllCompanies(),
        db.personDao().getAllPersons(),
    ) { companies, persons ->
        val people = persons.groupingBy { it.currentCompanyId }.eachCount()
        companies.map { CompanySummary(it.id, it.name, it.nip, people[it.id] ?: 0) }
            .filter { it.name.isNotBlank() }
    }

    private fun summaries(personsFlow: Flow<List<PersonEntity>>): Flow<List<ContactSummary>> = combine(
        personsFlow,
        db.companyDao().getAllCompanies(),
        db.employmentHistoryDao().currentJobs(),
    ) { persons, companies, jobs ->
        val companyNames = companies.associate { it.id to it.name }
        val jobByPerson = jobs.associateBy { it.personId }
        persons.map { person ->
            val job = jobByPerson[person.id]
            ContactSummary(
                personId = person.id,
                firstName = person.firstName,
                lastName = person.lastName,
                company = person.currentCompanyId?.let { companyNames[it] }.orEmpty(),
                position = job?.positionPl?.ifBlank { job.positionEn }.orEmpty(),
                contactData = person.phones.splitLines() + person.emails.splitLines(),
                createdAt = person.createdAt,
            )
        }
    }

    override fun card(cardId: Long): Flow<BusinessCardEntity?> = db.businessCardDao().getCardById(cardId)

    override fun contact(personId: Long): Flow<ContactDetails?> = combine(
        db.personDao().getPersonById(personId),
        db.companyDao().getAllCompanies(),
        db.employmentHistoryDao().getHistoryByPerson(personId),
        db.businessCardDao().getCardsByPerson(personId),
        db.eventDao().getAllEvents(),
    ) { person, companies, jobs, cards, events ->
        person ?: return@combine null
        val company = person.currentCompanyId?.let { id -> companies.firstOrNull { it.id == id } }
        val job = jobs.firstOrNull { it.isCurrent }
        val names = companies.associate { it.id to it.name }
        val history = jobs
            .sortedWith(compareByDescending<EmploymentHistoryEntity> { it.isCurrent }.thenByDescending { it.dateFrom })
            .map {
                JobHistoryItem(
                    companyId = it.companyId,
                    company = it.companyId?.let { id -> names[id] }.orEmpty(),
                    position = it.positionPl.ifBlank { it.positionEn },
                    department = it.departmentPl.ifBlank { it.departmentEn },
                    dateFrom = it.dateFrom,
                    dateTo = it.dateTo,
                    current = it.isCurrent,
                )
            }
        val cardEvents = cards.mapNotNull { it.eventId }.toSet()
        ContactDetails(
            person.id,
            company?.id,
            contactOf(person, company, job).copy(comment = person.comment),
            cards,
            history,
            events.filter { it.id in cardEvents }.associate { it.id to it.name },
        )
    }

    override fun company(companyId: Long): Flow<CompanyDetails?> = combine(
        db.companyDao().getCompanyById(companyId),
        db.personDao().personsOfCompany(companyId),
        db.employmentHistoryDao().currentJobs(),
        db.businessCardDao().getCardsByCompany(companyId),
    ) { company, persons, jobs, cards ->
        company ?: return@combine null
        val jobByPerson = jobs.associateBy { it.personId }
        CompanyDetails(
            company,
            persons.map { person ->
                val job = jobByPerson[person.id]
                ContactSummary(person.id, person.firstName, person.lastName, company.name, job?.positionPl?.ifBlank { job.positionEn }.orEmpty())
            },
            cards,
        )
    }
}
