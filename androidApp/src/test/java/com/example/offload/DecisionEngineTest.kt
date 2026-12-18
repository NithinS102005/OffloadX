package com.example.offload

import com.example.offload.engine.DecisionEngine
import com.example.offload.engine.ExecutionRoute
import com.example.offload.engine.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Test

class DecisionEngineTest {
    private val engine = DecisionEngine()

    @Test
    fun autoProtectsBatteryOfflineUseAndMobileBandwidth() {
        assertEquals(ExecutionRoute.LOCAL, engine.decide(10.0, 5, NetworkType.WIFI))
        assertEquals(ExecutionRoute.LOCAL, engine.decide(10.0, 80, NetworkType.OFFLINE))
        assertEquals(ExecutionRoute.LOCAL, engine.decide(60.0, 80, NetworkType.MOBILE))
        assertEquals(ExecutionRoute.HUB, engine.decide(50.0, 80, NetworkType.MOBILE))
        assertEquals(ExecutionRoute.HUB, engine.decide(60.0, 80, NetworkType.WIFI))
    }

    @Test
    fun manualRoutingPreservesTheExplicitTarget() {
        assertEquals(ExecutionRoute.LOCAL, engine.decide(10.0, 80, NetworkType.WIFI, manualRoute = ExecutionRoute.LOCAL))
        assertEquals(ExecutionRoute.HUB, engine.decide(60.0, 5, NetworkType.MOBILE, manualRoute = ExecutionRoute.HUB))
    }
}
