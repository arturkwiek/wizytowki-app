package com.wizytowki.ui.mycard

import com.wizytowki.data.CompanyDetails
import com.wizytowki.data.CompanySummary
import com.wizytowki.data.ContactDetails
import com.wizytowki.data.ContactQueries
import com.wizytowki.data.ContactSummary
import com.wizytowki.data.db.entities.BusinessCardEntity
import com.wizytowki.domain.ContactDraft
import com.wizytowki.ui.contact.FakeMyCardStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MyCardViewModelTest {
    private val cards = MutableStateFlow(
        mapOf(5L to BusinessCardEntity(id = 5, personId = 7, frontPhotoPath = "/front.jpg", backPhotoPath = "/back.jpg")),
    )
    private val person = MutableStateFlow<ContactDetails?>(
        ContactDetails(7, null, ContactDraft(firstName = "Jan", lastName = "Kowalski", company = "Przykład R&D", comment = "prywatne"), emptyList()),
    )

    private val queries = object : ContactQueries {
        override fun recentContacts(limit: Int): Flow<List<ContactSummary>> = flowOf(emptyList())
        override fun allContacts(): Flow<List<ContactSummary>> = flowOf(emptyList())
        override fun companies(): Flow<List<CompanySummary>> = flowOf(emptyList())
        override fun contact(personId: Long): Flow<ContactDetails?> = if (personId == 7L) person else flowOf(null)
        override fun company(companyId: Long): Flow<CompanyDetails?> = flowOf(null)
        // Follows deletions like the Room query does.
        override fun card(cardId: Long): Flow<BusinessCardEntity?> = cards.map { it[cardId] }
    }

    private val store = FakeMyCardStore()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun MyCardViewModel.settled() = state.first { it != MyCardState.Loading }

    @Test
    fun `no card marked`() = runTest {
        assertEquals(MyCardState.NotSet, MyCardViewModel(store, queries).settled())
    }

    @Test
    fun `marked card shows its photos and a vCard without the private note`() = runTest {
        store.mark(5)
        val ready = MyCardViewModel(store, queries).settled() as MyCardState.Ready

        assertEquals(listOf("/front.jpg", "/back.jpg"), ready.photos)
        assertTrue(ready.vCard.contains("FN:Jan Kowalski"))
        assertTrue(ready.vCard.contains("ORG:Przykład R&D"))
        assertTrue("prywatne" !in ready.vCard)
        assertTrue(ready.qr.size >= 21)
    }

    @Test
    fun `edited contact data reaches the QR code`() = runTest {
        store.mark(5)
        val vm = MyCardViewModel(store, queries)
        vm.settled()

        person.value = person.value!!.copy(contact = person.value!!.contact.copy(phones = listOf("+48600100200")))

        val ready = vm.state.first { it is MyCardState.Ready && "+48600100200" in it.vCard } as MyCardState.Ready
        assertTrue(ready.vCard.contains("TEL;TYPE=VOICE:+48600100200"))
    }

    @Test
    fun `deleted card or unmarking shows the hint again`() = runTest {
        store.mark(5)
        val vm = MyCardViewModel(store, queries)
        assertTrue(vm.settled() is MyCardState.Ready)

        cards.value = emptyMap()
        assertEquals(MyCardState.NotSet, vm.state.first { it !is MyCardState.Ready })

        cards.value = mapOf(5L to BusinessCardEntity(id = 5, personId = 7, frontPhotoPath = "/front.jpg"))
        vm.state.first { it is MyCardState.Ready }
        store.clear()
        assertEquals(MyCardState.NotSet, vm.state.first { it !is MyCardState.Ready })
    }
}
