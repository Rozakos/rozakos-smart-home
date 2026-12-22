package com.rozakos.home.data.device

import com.rozakos.home.data.local.DeviceDataStore
import com.rozakos.home.domain.model.Device
import com.rozakos.home.domain.repository.DeviceRepository
import kotlinx.coroutines.flow.Flow

class LocalDeviceRepository(
    private val dataStore: DeviceDataStore,
) : DeviceRepository {
    override val devices: Flow<List<Device>> = dataStore.devices

    override suspend fun addDevice(device: Device) = dataStore.update { it + device }

    override suspend fun removeDevice(deviceId: String) =
        dataStore.update { devices -> devices.filterNot { it.id == deviceId } }

    override suspend fun renameDevice(deviceId: String, name: String) =
        change(deviceId) { it.copy(customName = name.trim()) }

    override suspend fun updateLastSeen(deviceId: String, epochMillis: Long) =
        change(deviceId) { it.copy(lastSeenEpochMillis = epochMillis) }

    override suspend fun updateIdentity(deviceId: String, ipAddress: String, uid: String?, firmware: String?) =
        change(deviceId) {
            it.copy(ipAddress = ipAddress, uid = uid ?: it.uid, firmware = firmware ?: it.firmware)
        }

    override suspend fun updateRoom(deviceId: String, room: String?) =
        change(deviceId) { it.copy(room = room?.trim()?.takeIf(String::isNotBlank)) }

    private suspend fun change(deviceId: String, edit: (Device) -> Device) =
        dataStore.update { devices -> devices.map { if (it.id == deviceId) edit(it) else it } }
}
