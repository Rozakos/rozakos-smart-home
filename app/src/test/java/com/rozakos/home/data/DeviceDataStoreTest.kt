package com.rozakos.home.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rozakos.home.data.device.LocalDeviceRepository
import com.rozakos.home.data.local.DeviceDataStore
import com.rozakos.home.domain.model.Device
import com.rozakos.home.domain.model.DeviceCategory
import com.rozakos.home.domain.model.DeviceTypeId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DeviceDataStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private lateinit var preferences: DataStore<Preferences>
    private lateinit var repository: LocalDeviceRepository

    @Before fun setUp() {
        preferences = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("devices.preferences_pb") }
        repository = LocalDeviceRepository(DeviceDataStore(preferences))
    }

    @After fun tearDown() = scope.cancel()

    private fun device(id: String) = Device(
        id = id, customName = "Ticker $id", category = DeviceCategory.StockTickers,
        type = DeviceTypeId.CydStockTicker, ipAddress = "192.0.2.$id",
    )

    @Test fun `changes made at the same time are all kept`() = runBlocking {
        (1..8).forEach { repository.addDevice(device("$it")) }

        val jobs = (1..8).map { launch(Dispatchers.Default) { repository.updateLastSeen("$it", it * 1_000L) } } +
            launch(Dispatchers.Default) { repository.renameDevice("3", "Kitchen") } +
            launch(Dispatchers.Default) { repository.updateRoom("4", " Office ") } +
            launch(Dispatchers.Default) { repository.addDevice(device("9")) }
        jobs.joinAll()

        val saved = repository.devices.first().associateBy { it.id }
        assertEquals((1..9).map { "$it" }.toSet(), saved.keys)
        (1..8).forEach { assertEquals(it * 1_000L, saved.getValue("$it").lastSeenEpochMillis) }
        assertEquals("Kitchen", saved.getValue("3").customName)
        assertEquals("Office", saved.getValue("4").room)
    }

    @Test fun `one unreadable entry does not hide or delete the others`() = runBlocking {
        repository.addDevice(device("1"))
        val good = preferences.data.first()[DeviceDataStore.DevicesKey]!!
        val broken = good.dropLast(1) + """,{"id":"2"}]"""
        preferences.edit { it[DeviceDataStore.DevicesKey] = broken }

        assertEquals(listOf("1"), repository.devices.first().map { it.id })
        repository.addDevice(device("3"))

        assertEquals(listOf("1", "3"), repository.devices.first().map { it.id })
        assertEquals(broken, preferences.data.first()[DeviceDataStore.UnreadableKey])
    }

    @Test fun `a list that cannot be read at all is set aside`() = runBlocking {
        preferences.edit { it[DeviceDataStore.DevicesKey] = "not json" }

        repository.addDevice(device("1"))

        assertEquals(listOf("1"), repository.devices.first().map { it.id })
        assertEquals("not json", preferences.data.first()[DeviceDataStore.UnreadableKey])
    }
}
