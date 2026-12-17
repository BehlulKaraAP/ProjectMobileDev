package com.example.grabeat.data.remote

import com.example.grabeat.data.local.CachedAddress
import com.example.grabeat.data.local.CachedAddressDao
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import kotlin.math.round

data class NominatimResponse(
    @SerializedName("display_name") val displayName: String?,
    @SerializedName("address") val address: NominatimAddress?
)

data class NominatimAddress(
    @SerializedName("road") val road: String?,
    @SerializedName("house_number") val houseNumber: String?,
    @SerializedName("postcode") val postcode: String?,
    @SerializedName("city") val city: String?,
    @SerializedName("town") val town: String?,
    @SerializedName("village") val village: String?,
    @SerializedName("municipality") val municipality: String?
)

data class NominatimSearchResponse(
    @SerializedName("lat") val lat: String?,
    @SerializedName("lon") val lon: String?,
    @SerializedName("display_name") val displayName: String?
)

interface NominatimApi {
    @GET("reverse")
    suspend fun reverseGeocode(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "json",
        @Query("zoom") zoom: Int,
        @Query("addressdetails") addressDetails: Int = 1
    ): NominatimResponse

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 1
    ): List<NominatimSearchResponse>
}

class NominatimRepository(
    private val cachedAddressDao: CachedAddressDao
) {
    companion object {
        private const val BASE_URL = "https://nominatim.openstreetmap.org/"
        private const val USER_AGENT = "GrabEat-Android-App/1.0"
        private val rateLimitMutex = Mutex()
        private var lastRequestTimeMillis = 0L
        private val okHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val requestWithUserAgent = chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .build()
                    chain.proceed(requestWithUserAgent)
                }
                .build()
        }

        private val api: NominatimApi by lazy {
            Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(NominatimApi::class.java)
        }
    }

   //Voor handelaar om winkel aan te maken met gekozen adres
    suspend fun reverseGeocodeBuilding(lat: Double, lon: Double): Result<CachedAddress> {
        return reverseGeocodeCached(lat = lat, lon = lon, zoom = 18)
    }

    //Voor klant om locatie te kiezen op map
    suspend fun reverseGeocodeCity(lat: Double, lon: Double): Result<CachedAddress> {
        return reverseGeocodeCached(lat = lat, lon = lon, zoom = 10)
    }

    //Voor klant om te zoeken op plaatsnaam (Forward Geocoding via Nominatim)
    suspend fun searchPlace(query: String): Result<Pair<Double, Double>?> {
        return try {
            rateLimitMutex.withLock {
                val now = System.currentTimeMillis()
                val elapsed = now - lastRequestTimeMillis
                if (elapsed < 1000L) {
                    delay(1000L - elapsed)
                }
                lastRequestTimeMillis = System.currentTimeMillis()

                val response = api.search(query = query, limit = 1)
                val firstResult = response.firstOrNull()
                if (firstResult != null) {
                    val lat = firstResult.lat?.toDoubleOrNull()
                    val lon = firstResult.lon?.toDoubleOrNull()
                    if (lat != null && lon != null) {
                        Result.success(Pair(lat, lon))
                    } else {
                        Result.success(null)
                    }
                } else {
                    Result.success(null)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun reverseGeocodeCached(
        lat: Double,
        lon: Double,
        zoom: Int
    ): Result<CachedAddress> {
        return try {
            val roundedLat = roundTo4Decimals(lat)
            val roundedLon = roundTo4Decimals(lon)
            val cacheKey = String.format(Locale.US, "%.4f_%.4f_%d", roundedLat, roundedLon, zoom)

            cachedAddressDao.getByKey(cacheKey)?.let { cached ->
                return Result.success(cached)
            }

            rateLimitMutex.withLock {
                cachedAddressDao.getByKey(cacheKey)?.let { cached ->
                    return Result.success(cached)
                }

                val now = System.currentTimeMillis()
                val elapsed = now - lastRequestTimeMillis
                if (elapsed < 1000L) {
                    delay(1000L - elapsed)
                }
                lastRequestTimeMillis = System.currentTimeMillis()

                val response = api.reverseGeocode(
                    lat = roundedLat,
                    lon = roundedLon,
                    zoom = zoom
                )

                val addr = response.address
                val streetAndNumber = listOfNotNull(addr?.road, addr?.houseNumber)
                    .joinToString(" ")
                    .trim()

                val municipality = addr?.city
                    ?: addr?.town
                    ?: addr?.village
                    ?: addr?.municipality
                    ?: ""

                val entity = CachedAddress(
                    cacheKey = cacheKey,
                    roundedLat = roundedLat,
                    roundedLon = roundedLon,
                    zoom = zoom,
                    streetAndNumber = streetAndNumber,
                    postcode = addr?.postcode ?: "",
                    city = municipality,
                    displayName = response.displayName ?: ""
                )

                cachedAddressDao.insert(entity)
                Result.success(entity)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun roundTo4Decimals(value: Double): Double {
        return round(value * 10000.0) / 10000.0
    }
}