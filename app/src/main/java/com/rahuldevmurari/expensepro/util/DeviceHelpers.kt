package com.rahuldevmurari.expensepro.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class PhoneContactItem(
    val name: String,
    val phone: String,
    val rawPhone: String
)

sealed class LocationDetectResult {
    data class Success(val locationText: String) : LocationDetectResult()
    data class Error(val message: String) : LocationDetectResult()
}

object DeviceHelpers {

    fun hasReadContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun normalizeToTenDigitMobile(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> digits
            digits.length > 10 && digits.startsWith("91") -> digits.takeLast(10)
            digits.length > 10 && digits.startsWith("0") -> digits.takeLast(10)
            digits.length > 10 -> digits.takeLast(10)
            else -> digits
        }
    }

    suspend fun loadPhoneContacts(context: Context): List<PhoneContactItem> = withContext(Dispatchers.IO) {
        if (!hasReadContactsPermission(context)) return@withContext emptyList()

        val result = mutableListOf<PhoneContactItem>()
        val seenKeys = mutableSetOf<String>()

        try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (cursor.moveToNext()) {
                    val name = if (nameIndex >= 0) cursor.getString(nameIndex)?.trim().orEmpty() else ""
                    val rawNumber = if (numberIndex >= 0) cursor.getString(numberIndex)?.trim().orEmpty() else ""
                    if (name.isBlank() || rawNumber.isBlank()) continue

                    val normalized = normalizeToTenDigitMobile(rawNumber)
                    if (normalized.isBlank()) continue

                    val dedupKey = "${name.lowercase(Locale.getDefault())}|$normalized"
                    if (seenKeys.add(dedupKey)) {
                        result.add(
                            PhoneContactItem(
                                name = name,
                                phone = normalized,
                                rawPhone = rawNumber
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        result
    }

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentAreaOrCity(context: Context): LocationDetectResult {
        if (!hasLocationPermission(context)) {
            return LocationDetectResult.Error("Location permission denied")
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationDetectResult.Error("Location service unavailable")

        val isGpsEnabled = runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        val isNetworkEnabled = runCatching {
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)

        // 1. Try fresh location first if a provider is enabled, then fall back to last known location
        var bestLocation: Location? = null

        if (isNetworkEnabled || isGpsEnabled) {
            val preferredProvider = if (isNetworkEnabled) {
                LocationManager.NETWORK_PROVIDER
            } else {
                LocationManager.GPS_PROVIDER
            }
            bestLocation = withTimeoutOrNull(6500L) {
                requestSingleLocationFix(context, locationManager, preferredProvider)
            }
            if (bestLocation == null && isGpsEnabled && preferredProvider != LocationManager.GPS_PROVIDER) {
                bestLocation = withTimeoutOrNull(5000L) {
                    requestSingleLocationFix(context, locationManager, LocationManager.GPS_PROVIDER)
                }
            }
        }

        if (bestLocation == null) {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var latest: Location? = null
            for (provider in providers) {
                val loc = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                if (loc != null && (latest == null || loc.time > latest.time)) {
                    latest = loc
                }
            }
            bestLocation = latest
        }

        val finalLoc = bestLocation ?: return LocationDetectResult.Error(
            if (!isGpsEnabled && !isNetworkEnabled) {
                "Please turn ON GPS / Location in phone settings"
            } else {
                "Could not get GPS fix yet. Try again or enter manually."
            }
        )

        val resolvedName = reverseGeocodeLocation(context, finalLoc.latitude, finalLoc.longitude)
        return LocationDetectResult.Success(resolvedName)
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocationFix(
        context: Context,
        locationManager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val cancellationSignal = CancellationSignal()
                cont.invokeOnCancellation { cancellationSignal.cancel() }
                locationManager.getCurrentLocation(
                    provider,
                    cancellationSignal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (cont.isActive) cont.resume(location)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        runCatching { locationManager.removeUpdates(this) }
                        if (cont.isActive) cont.resume(location)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                cont.invokeOnCancellation {
                    runCatching { locationManager.removeUpdates(listener) }
                }
                @Suppress("DEPRECATION")
                locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    private suspend fun reverseGeocodeLocation(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String = withContext(Dispatchers.IO) {
        val fallbackCoords = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
        if (!Geocoder.isPresent()) return@withContext fallbackCoords

        val geocoder = Geocoder(context, Locale.getDefault())
        val address: Address? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5000L) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        try {
                            geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        }

        if (address == null) return@withContext fallbackCoords

        val subLocality = address.subLocality?.trim().orEmpty()
        val locality = address.locality?.trim().orEmpty()
        val subAdmin = address.subAdminArea?.trim().orEmpty()
        val adminArea = address.adminArea?.trim().orEmpty()

        val parts = linkedSetOf<String>()
        if (subLocality.isNotBlank()) parts.add(subLocality)
        if (locality.isNotBlank()) parts.add(locality)
        if (parts.isEmpty() && subAdmin.isNotBlank()) parts.add(subAdmin)
        if (parts.size < 2 && adminArea.isNotBlank() && parts.none { it.equals(adminArea, ignoreCase = true) }) {
            if (parts.isEmpty()) parts.add(adminArea)
        }

        if (parts.isNotEmpty()) parts.joinToString(", ") else fallbackCoords
    }
}
