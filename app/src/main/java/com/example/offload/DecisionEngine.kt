package com.example.offload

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
