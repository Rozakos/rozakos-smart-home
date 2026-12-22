package com.rozakos.home.data

import com.rozakos.home.data.device.HttpDeviceStatusChecker
import com.rozakos.home.data.protocol.DeviceApi
import com.rozakos.home.data.protocol.DeviceInfo
import com.rozakos.home.domain.model.ConnectionStatus
import com.rozakos.home.domain.model.Device
import com.rozakos.home.domain.model.DeviceCategory
import com.rozakos.home.domain.model.DeviceTypeId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class HttpDeviceStatusCheckerTest {
    private class FakeApi(private val id: String?) : DeviceApi() {
        override suspend fun info(ip: String, connectTimeoutMs: Int): DeviceInfo {
            if (id == null) throw IOException("HTTP 404")
            return DeviceInfo(id, "Ticker", "cyd_stock_ticker", null, null, "/", emptySet())
        }
    }

    private val ticker = Device(
        id = "1", customName = "Desk", category = DeviceCategory.StockTickers,
        type = DeviceTypeId.CydStockTicker, ipAddress = "127.0.0.1", uid = "cyd-1",
    )

    private suspend fun status(answeringId: String?) =
        HttpDeviceStatusChecker(FakeApi(answeringId)).check(ticker).status

    @Test fun `the device itself is online`() = runTest {
        assertEquals(ConnectionStatus.Online, status("cyd-1"))
    }

    @Test fun `another device at the same address is offline`() = runTest {
        assertEquals(ConnectionStatus.Offline, status("cyd-2"))
    }

    @Test fun `something that does not know the protocol is offline`() = runTest {
        assertEquals(ConnectionStatus.Offline, status(null))
    }
}
