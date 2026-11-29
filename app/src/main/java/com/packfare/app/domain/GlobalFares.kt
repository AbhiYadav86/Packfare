package com.packfare.app.domain

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Fare and time estimates for any trip that touches somewhere outside India. Same idea as the Indian
 * estimator: distance-based planning numbers in rupees, scaled by how pricey the countries are
 * ([Destination.costFactor]). Always shown as "≈"; the booking sites show today's price.
 */
object GlobalFares {

    private const val MIN_FLIGHT_KM = 250.0

    /** A stand-in airport at the town's coordinates (the real distance is [Destination.airportKm]). */
    fun airportOf(d: Destination): Airport? =
        d.airport?.takeIf { it.isNotBlank() }?.let { Airport(it, d.name, d.lat, d.lon, regional = false) }

    private fun km(a: Destination, b: Destination) = FareEstimator.haversineKm(a.lat, a.lon, b.lat, b.lon)

    private fun group(d: Destination) = World.country(d.iso)?.group

    /** One-way economy fare (paise), booked about two weeks ahead. Long haul costs more per km. */
    fun airPaise(distanceKm: Double, a: Destination, b: Destination): Long {
        val level = ((a.costFactor + b.costFactor) / 2).pow(0.25)
        val base = 3_000_00.0 + minOf(distanceKm, 4_000.0) * 2_40 + max(distanceKm - 4_000.0, 0.0) * 6_00
        return FareEstimator.roundToTen((base * level).roundToLong())
    }

    /** (cost, hours, km) between a town and its airport. */
    private fun transfer(town: Destination, airport: Airport): Triple<Long, Double, Int> {
        if (town.isIndia) return FareEstimator.transfer(town, airport)
        val km = town.airportKm ?: 15
        if (km < 3) return Triple(0L, 0.0, 0)
        val f = town.costFactor.pow(0.8)
        val cost = max(30_000.0 * f, km * 20_00.0 * f).roundToLong()
        return Triple(FareEstimator.roundToTen(cost), km / 40.0, km)
    }

    private fun airports(d: Destination): List<Airport> =
        if (d.isIndia) FlightPlanner.candidatesFor(d).take(2) else listOfNotNull(airportOf(d))

    fun flightPlans(from: Destination, to: Destination): List<FlightPlan> {
        if (from.lat.isNaN() || to.lat.isNaN()) return emptyList()
        val plans = mutableListOf<FlightPlan>()
        for (a in airports(from)) for (b in airports(to)) {
            if (a.code == b.code) continue
            val t1 = transfer(from, a)
            val t2 = transfer(to, b)
            val airKm = FareEstimator.haversineKm(a.lat, a.lon, b.lat, b.lon)
            val connection = if (airKm > 5_500) 2.5 else 0.0
            plans += FlightPlan(
                from = a, to = b, via = null,
                airPaise = airPaise(airKm, from, to),
                transferFromPaise = t1.first, transferToPaise = t2.first,
                transferFromKm = t1.third, transferToKm = t2.third,
                hours = 2.0 + airKm / 780.0 + connection + t1.second + t2.second,
                airKm = airKm.toInt(),
            )
        }
        return plans.sortedBy { it.totalPaise + (it.hours * 12_000).roundToLong() }
    }

    /** Land and sea options for places outside India (and across a border), plus the flight. */
    fun options(from: Destination, to: Destination): List<RouteOption> {
        if (listOf(from.lat, from.lon, to.lat, to.lon).any { it.isNaN() } || from.name == to.name) return emptyList()
        val straight = km(from, to)
        val result = mutableListOf<RouteOption>()
        val water = from.separatedByWater(to)
        val sameGroup = group(from) != null && group(from) == group(to)
        val landOk = !water && straight <= (if (from.iso == to.iso) 1_500.0 else 800.0) && (from.iso == to.iso || sameGroup)
        if (landOk) {
            val hills = from.hills || to.hills
            val roadKm = if (hills) max(straight * 1.35, straight + 40) else straight * 1.25
            val level = ((from.costFactor + to.costFactor) / 2).pow(0.9)
            val fastRail = group(to) == "EUROPE" || group(to) == "EASIA"
            if (from.rail && to.rail && straight <= 1_200) {
                val railKm = straight * 1.2
                val fare = max(30_000.0 * level, railKm * 1_65 * level).roundToLong()
                val hours = railKm / (if (fastRail) 95.0 else 55.0)
                result += RouteOption(TransportMode.TRAIN_AC, railKm.toInt(), FareEstimator.roundToTen(fare), FareEstimator.round1(hours), overnight = hours >= 7)
            }
            if (roadKm <= 1_100) {
                val fare = max(25_000.0 * level, roadKm * 2_50 * level).roundToLong()
                val hours = roadKm / if (hills) 32.0 else 55.0
                result += RouteOption(TransportMode.BUS_AC_SLEEPER, roadKm.toInt(), FareEstimator.roundToTen(fare), FareEstimator.round1(hours), overnight = hours >= 7)
            }
        }
        if (straight >= MIN_FLIGHT_KM || water) {
            FlightPlanner.plans(from, to).firstOrNull()?.let { result += it.toOption() }
        }
        return result
    }
}
