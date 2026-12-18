package com.example.offload.engine
import com.example.offload.R

import com.example.offload.ui.main.*
import com.example.offload.ui.adapter.*
import com.example.offload.viewmodel.*
import com.example.offload.model.*
import com.example.offload.data.local.*
import com.example.offload.data.remote.*
import com.example.offload.engine.*



enum class NetworkType { WIFI, MOBILE, OFFLINE }
enum class ExecutionRoute { LOCAL, HUB, CLOUD }

class DecisionEngine {
    fun decide(
        dataSizeMB: Double,
        batteryPercent: Int,
        networkType: NetworkType,
        isCloudBackupNeeded: Boolean = false,
        manualRoute: ExecutionRoute? = null
    ): ExecutionRoute {
        if (manualRoute != null) return manualRoute
        if (batteryPercent <= 5 || networkType == NetworkType.OFFLINE) return ExecutionRoute.LOCAL
        if (networkType == NetworkType.MOBILE && dataSizeMB > 50.0) return ExecutionRoute.LOCAL
        if (networkType == NetworkType.WIFI && isCloudBackupNeeded) return ExecutionRoute.CLOUD
        return ExecutionRoute.HUB
    }
}
