package com.example.familytracker.data.device

import android.content.Context
import android.location.Geocoder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Lightweight, zero-cost on-device reverse geocoder with ~110m grid caching so
 * family member cards show real street & town names instead of raw lat/lng coordinates.
 */
@Singleton
class PlaceNameResolver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cache = ConcurrentHashMap<String, String>()

    fun getCachedPlaceName(lat: Double, lng: Double): String? {
        if (lat == 0.0 && lng == 0.0) return null
        val key = "${(lat * 1000).roundToInt()}_${(lng * 1000).roundToInt()}"
        return cache[key]
    }

    suspend fun resolvePlaceName(lat: Double, lng: Double): String? {
        if (lat == 0.0 && lng == 0.0) return null
        val key = "${(lat * 1000).roundToInt()}_${(lng * 1000).roundToInt()}"
        cache[key]?.let { return it }

        if (!Geocoder.isPresent()) return null

        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(lat, lng, 1) { addresses ->
                            val first = addresses.firstOrNull()
                            val label = formatAddress(first)
                            if (cont.isActive) cont.resume(label)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val first = geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                    formatAddress(first)
                }
            }.getOrNull()
        }

        if (!resolved.isNullOrBlank()) {
            cache[key] = resolved
        }
        return resolved
    }

    private fun formatAddress(address: android.location.Address?): String? {
        if (address == null) return null
        val street = address.thoroughfare?.takeIf { it.isNotBlank() }
        val area = address.subLocality?.takeIf { it.isNotBlank() }
            ?: address.locality?.takeIf { it.isNotBlank() }
            ?: address.subAdminArea?.takeIf { it.isNotBlank() }

        return when {
            street != null && area != null -> "$street, $area"
            street != null -> street
            area != null -> area
            else -> address.getAddressLine(0)?.split(",")?.take(2)?.joinToString(",")?.trim()
        }
    }
}
