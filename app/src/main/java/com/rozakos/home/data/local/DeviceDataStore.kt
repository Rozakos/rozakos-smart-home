package com.rozakos.home.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rozakos.home.domain.model.Device
import com.rozakos.home.domain.model.DeviceCategory
import com.rozakos.home.domain.model.DeviceTypeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.deviceStore: DataStore<Preferences> by preferencesDataStore(name = "devices")

class DeviceDataStore internal constructor(
    private val store: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.deviceStore)

    val devices: Flow<List<Device>> = store.data.map { preferences ->
        decodeDevices(preferences[DevicesKey].orEmpty()).devices
    }

    /**
     * Read, change and write as one step. The dashboard updates every card at the same time, so a
     * separate read and save would let one update throw away another (a rename, a new device).
     */
    suspend fun update(change: (List<Device>) -> List<Device>) {
        store.edit { preferences ->
            val raw = preferences[DevicesKey].orEmpty()
            val stored = decodeDevices(raw)
            // Never lose what could not be read: keep the original text next to the new list.
            if (!stored.complete) preferences[UnreadableKey] = raw
            preferences[DevicesKey] = encodeDevices(change(stored.devices))
        }
    }

    private fun encodeDevices(devices: List<Device>): String {
        val array = JSONArray()
        devices.forEach { device ->
            array.put(
                JSONObject()
                    .put("id", device.id)
                    .put("customName", device.customName)
                    .put("category", device.category.id)
                    .put("type", device.type.id)
                    .put("ipAddress", device.ipAddress)
                    .put("room", device.room)
                    .put("lastSeenEpochMillis", device.lastSeenEpochMillis ?: JSONObject.NULL)
                    .put("uid", device.uid ?: JSONObject.NULL)
                    .put("firmware", device.firmware ?: JSONObject.NULL),
            )
        }
        return array.toString()
    }

    private class Decoded(val devices: List<Device>, val complete: Boolean)

    /** One entry that cannot be read is skipped; it must not hide the other devices. */
    private fun decodeDevices(raw: String): Decoded {
        if (raw.isBlank()) return Decoded(emptyList(), complete = true)
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return Decoded(emptyList(), complete = false)
        val devices = (0 until array.length()).mapNotNull { index ->
            runCatching { decodeDevice(array.getJSONObject(index)) }.getOrNull()
        }
        return Decoded(devices, complete = devices.size == array.length())
    }

    private fun decodeDevice(json: JSONObject) = Device(
        id = json.getString("id"),
        customName = json.getString("customName"),
        category = DeviceCategory.fromId(json.getString("category")),
        type = DeviceTypeId.fromId(json.getString("type")),
        ipAddress = json.getString("ipAddress"),
        room = json.optString("room").takeIf { it.isNotBlank() && it != "null" },
        lastSeenEpochMillis = json.optLong("lastSeenEpochMillis")
            .takeIf { !json.isNull("lastSeenEpochMillis") },
        uid = json.optString("uid").takeIf { it.isNotBlank() && it != "null" },
        firmware = json.optString("firmware").takeIf { it.isNotBlank() && it != "null" },
    )

    internal companion object {
        val DevicesKey = stringPreferencesKey("saved_devices_json")
        val UnreadableKey = stringPreferencesKey("saved_devices_unreadable")
    }
}
