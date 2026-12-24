package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog

data class VehicleMileageSummary(
    val vehicleName: String,
    val unit: String,
    val totalFuelCost: Double,
    val totalFuelQty: Double,
    val totalMaintenanceCost: Double,
    val totalTrackedKm: Double,
    /** Accurate tank-to-tank mileage strictly between consecutive Full Tank fills */
    val tankToTankMileage: Double?,
    /** Map of FuelLog.id -> computed tank-to-tank mileage ending at that full-tank log */
    val mileageByFullTankLogId: Map<String, Double>,
    /** Running cost combining fuel + maintenance per km */
    val totalRunningCostPerKm: Double?,
    val fuelCostPerKm: Double?,
    val maintenanceCostPerKm: Double?,
    val fullTankCount: Int
)

/**
 * Pure calculator for Tank-to-Tank mileage and Total Running Cost (₹ / km).
 * Partial fills accumulate fuel quantity until the next Full Tank fill so mileage
 * never shows misleading spikes from partial top-ups.
 */
object VehicleMileageCalculator {

    fun calculateForVehicle(
        vehicleName: String,
        fuelLogs: List<FuelLog>,
        maintenanceLogs: List<VehicleMaintenanceLog>
    ): VehicleMileageSummary {
        val vFuel = fuelLogs
            .filter { it.vehicleName.trim().equals(vehicleName.trim(), ignoreCase = true) }
            .sortedWith(compareBy<FuelLog> { it.odometerKm }.thenBy { it.date }.thenBy { it.timestamp })
        val vMaint = maintenanceLogs
            .filter { it.vehicleName.trim().equals(vehicleName.trim(), ignoreCase = true) }

        val unit = vFuel.lastOrNull()?.unit ?: "L"
        val totalFuelCost = vFuel.sumOf { it.amount }
        val totalFuelQty = vFuel.sumOf { it.fuelQuantity }
        val totalMaintCost = vMaint.sumOf { it.cost }

        val mileageMap = mutableMapOf<String, Double>()
        var lastFullTankOdo: Double? = null
        var accumulatedFuelQty = 0.0
        var totalFullTankDistance = 0.0
        var totalFullTankFuel = 0.0
        var fullTankCount = 0

        for (log in vFuel) {
            if (log.isFullTank) {
                fullTankCount++
                val prevOdo = lastFullTankOdo
                if (prevOdo != null && log.odometerKm > prevOdo) {
                    val dist = log.odometerKm - prevOdo
                    val cycleFuel = accumulatedFuelQty + log.fuelQuantity
                    if (cycleFuel > 0.0) {
                        val m = dist / cycleFuel
                        mileageMap[log.id] = m
                        totalFullTankDistance += dist
                        totalFullTankFuel += cycleFuel
                    }
                }
                lastFullTankOdo = log.odometerKm
                accumulatedFuelQty = 0.0
            } else {
                // Partial fill: only accumulate after an initial full-tank baseline exists
                if (lastFullTankOdo != null) {
                    accumulatedFuelQty += log.fuelQuantity
                }
            }
        }

        val allOdos = buildList {
            vFuel.map { it.odometerKm }.filter { it > 0.0 }.forEach { add(it) }
            vFuel.map { it.previousOdometerKm }.filter { it > 0.0 }.forEach { add(it) }
            vMaint.map { it.odometerKm }.filter { it > 0.0 }.forEach { add(it) }
        }
        val totalTrackedKm = if (allOdos.size >= 2) {
            (allOdos.max() - allOdos.min()).coerceAtLeast(0.0)
        } else {
            totalFullTankDistance
        }

        val tankToTankMileage = if (totalFullTankFuel > 0.0 && totalFullTankDistance > 0.0) {
            totalFullTankDistance / totalFullTankFuel
        } else null

        val fuelCostPerKm = if (totalTrackedKm > 0.0) totalFuelCost / totalTrackedKm else null
        val maintCostPerKm = if (totalTrackedKm > 0.0) totalMaintCost / totalTrackedKm else null
        val totalCostPerKm = if (totalTrackedKm > 0.0) (totalFuelCost + totalMaintCost) / totalTrackedKm else null

        return VehicleMileageSummary(
            vehicleName = vehicleName,
            unit = unit,
            totalFuelCost = totalFuelCost,
            totalFuelQty = totalFuelQty,
            totalMaintenanceCost = totalMaintCost,
            totalTrackedKm = totalTrackedKm,
            tankToTankMileage = tankToTankMileage,
            mileageByFullTankLogId = mileageMap,
            totalRunningCostPerKm = totalCostPerKm,
            fuelCostPerKm = fuelCostPerKm,
            maintenanceCostPerKm = maintCostPerKm,
            fullTankCount = fullTankCount
        )
    }

    fun calculateAll(
        fuelLogs: List<FuelLog>,
        maintenanceLogs: List<VehicleMaintenanceLog>
    ): List<VehicleMileageSummary> {
        val names = (fuelLogs.map { it.vehicleName.trim() } + maintenanceLogs.map { it.vehicleName.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
        return names.map { calculateForVehicle(it, fuelLogs, maintenanceLogs) }
    }
}
