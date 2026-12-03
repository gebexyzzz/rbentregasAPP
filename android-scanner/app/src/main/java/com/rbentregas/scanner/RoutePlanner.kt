package com.rbentregas.scanner

import android.content.Context
import android.location.Geocoder
import android.location.Location
import java.text.Normalizer
import java.util.Locale

data class RouteSuggestion(
    val orderedIds: List<String>,
    val missingAddresses: List<String>,
    val coordinates: Map<String, Pair<Double, Double>> = emptyMap()
)

/** Estimates a visiting order by straight-line distance from the RB depot.
 * Call on a background thread. This is NOT a road/traffic/fastest-route optimizer.
 */
object RoutePlanner {
    fun suggest(context: Context, parcels: List<Parcel>): RouteSuggestion {
        if (parcels.isEmpty()) return RouteSuggestion(emptyList(), emptyList())
        if (!Geocoder.isPresent()) return RouteSuggestion(emptyList(), parcels.map { it.id })
        val geocoder = Geocoder(context, Locale("pt", "BR"))
        val found = mutableListOf<Triple<Parcel, Double, Double>>()
        val missing = mutableListOf<String>()
        for (parcel in parcels) {
            @Suppress("DEPRECATION")
            val match = try { geocoder.getFromLocationName(parcel.address, 1)?.firstOrNull() } catch (_: Exception) { null }
            // A geocoder may return a nearby address. Never silently accept a different
            // or missing house number, ZIP, city or street, even if the coordinates look close.
            val actualNumber = match?.subThoroughfare?.trim()
            val actualZip = match?.postalCode?.filter(Char::isDigit)
            val street = normalize(match?.thoroughfare.orEmpty())
            val requestedStreet = normalize(parcel.street.substringBeforeLast(parcel.houseNumber.orEmpty()).trim().trim(','))
            val city = normalize(match?.locality.orEmpty())
            val valid = match != null && actualNumber == parcel.houseNumber &&
                actualZip == parcel.cep.filter(Char::isDigit) &&
                city == normalize(parcel.city) && street.isNotBlank() && requestedStreet.contains(street)
            if (!valid) missing.add(parcel.id)
            else found.add(Triple(parcel, match!!.latitude, match.longitude))
        }
        // Never present a partial set of stops as a complete route.
        if (missing.isNotEmpty()) return RouteSuggestion(emptyList(), missing)
        var lat = -25.5293
        var lon = -49.2101
        val pending = found.toMutableList()
        val ids = mutableListOf<String>()
        while (pending.isNotEmpty()) {
            val nearest = pending.minBy { point ->
                val meters = FloatArray(1)
                Location.distanceBetween(lat, lon, point.second, point.third, meters)
                meters[0]
            }
            ids.add(nearest.first.id)
            lat = nearest.second; lon = nearest.third
            pending.remove(nearest)
        }
        return RouteSuggestion(ids, emptyList(), found.associate { it.first.id to (it.second to it.third) })
    }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").uppercase().replace(Regex("\\s+"), " ").trim()
}
