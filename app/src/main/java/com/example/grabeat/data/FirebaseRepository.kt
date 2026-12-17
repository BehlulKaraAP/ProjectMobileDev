package com.example.grabeat.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import com.example.grabeat.data.local.ReservationDao
import com.example.grabeat.data.local.ReservationEntity
import kotlinx.coroutines.launch
import com.google.firebase.firestore.FieldValue
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FirebaseRepository {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    suspend fun register(name: String, email: String, password: String, role: String): Result<String> {
        return try {
            val result = auth.createUserWithEmailAndPassword(
                email.trim(),
                password
            ).await()

            val uid = result.user?.uid
                ?: throw Exception("User ID not found")

            val userData = hashMapOf(
                "name" to name.trim(),
                "email" to email.trim(),
                "role" to role
            )

            db.collection("users")
                .document(uid)
                .set(userData)
                .await()

            Result.success(uid)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun login( email: String, password: String): Result<String> {
        return try {
            val result = auth.signInWithEmailAndPassword(
                email.trim(),
                password
            ).await()

            val uid = result.user?.uid
                ?: throw Exception("User ID not found")

            Result.success(uid)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun logout() {
        auth.signOut()
    }

    fun currentUser() = auth.currentUser

    suspend fun getUserRole(uid: String): Result<String> {
        return try{
            val document = db.collection("users").document(uid).get().await()
            val role = document.getString("role") ?: "customer"
            Result.success(role)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addShop(
        ownerId: String,
        name: String,
        category: String,
        address: String,
        city: String,
        latitude: Double,
        longitude: Double
    ): Result<String> {
        return try {
            val shopData = hashMapOf(
                "ownerId" to ownerId,
                "name" to name,
                "category" to category,
                "address" to address,
                "city" to city,
                "location" to GeoPoint(latitude, longitude)
            )

            val document = db.collection("stores").add(shopData).await()
            Result.success(document.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class MerchantStore(
        val id: String,
        val name: String
    )

    suspend fun getStoresForOwner(ownerId: String): Result<List<MerchantStore>>{
        return try {
            val snapshot = db.collection("stores")
                .whereEqualTo("ownerId", ownerId)
                .get()
                .await()

            val stores = snapshot.documents.map { doc ->
                MerchantStore(
                    id = doc.id,
                    name = doc.getString("name") ?: "Onbekende winkel"
                )
            }
            Result.success(stores)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addPackage(
        ownerId: String,
        storeId: String,
        storeName: String,
        title: String,
        description: String,
        price: Double,
        originalValue: Double,
        quantity: Int,
        pickupStart: Timestamp,
        pickupEnd: Timestamp,
        imageBase64: String
    ): Result<String> {
        return try {
            val packageData = hashMapOf(
                "ownerId" to ownerId,
                "storeId" to storeId,
                "storeName" to storeName,
                "title" to title.trim(),
                "description" to description.trim(),
                "price" to price,
                "originalValue" to originalValue,
                "quantity" to quantity,
                "pickupStart" to pickupStart,
                "pickupEnd" to pickupEnd,
                "imageBase64" to imageBase64,
                "createdAt" to System.currentTimeMillis()
            )

            val document = db.collection("bags").add(packageData).await()
            Result.success(document.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class MerchantPackage(
        val id: String,
        val storeId: String,
        val storeName: String,
        val title: String,
        val description: String,
        val price: Double,
        val originalValue: Double,
        val quantity: Int,
        val pickupWindow: String,
        val imageBase64: String,
        val createdAt: Long
    )

    suspend fun getPackagesForOwner(ownerId: String) : Result<List<MerchantPackage>>{
        return try {
            val snapshot = db.collection("bags")
                .whereEqualTo("ownerId", ownerId)
                .get()
                .await()

            val packages = snapshot.documents.map { doc ->
                MerchantPackage(
                    id = doc.id,
                    storeId = doc.getString("storeId") ?: "",
                    storeName = doc.getString("storeName") ?: "Onbekende winkel",
                    title = doc.getString("title") ?: "",
                    description = doc.getString("description") ?: "",
                    price = doc.getDouble("price") ?: 0.0,
                    originalValue = doc.getDouble("originalValue") ?: 0.0,
                    quantity = doc.getLong("quantity")?.toInt() ?: 0,
                    pickupWindow = formatPickupTimestamps(doc),
                    imageBase64 = doc.getString("imageBase64") ?: "",
                    createdAt = doc.getLong("createdAt") ?: 0L
                )
            }.sortedByDescending { it.createdAt }

            Result.success(packages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class MerchantReservation(
        val id: String,
        val bagId: String,
        val bagTitle: String,
        val storeId: String,
        val storeName: String,
        val customerId: String,
        val customerName: String,
        val pickupCode: String,
        val quantity: Int,
        val totalPrice: Double,
        val pickupWindow: String,
        val status: String,
        val createdAt: Long
    )

    suspend fun getReservationsForOwner(ownerId: String): Result<List<MerchantReservation>> {
        return try {
            val storesSnapshot = db.collection("stores")
                .whereEqualTo("ownerId", ownerId)
                .get()
                .await()

            val storeMap = storesSnapshot.documents.associate { doc ->
                doc.id to (doc.getString("name") ?: "Onbekende winkel")
            }

            if (storeMap.isEmpty()) {
                return Result.success(emptyList())
            }

            val reservationsSnapshot = db.collection("reservations")
                .whereIn("storeId", storeMap.keys.take(30))
                .get()
                .await()

            if (reservationsSnapshot.isEmpty) {
                return Result.success(emptyList())
            }

            val bagsSnapshot = db.collection("bags")
                .whereEqualTo("ownerId", ownerId)
                .get()
                .await()

            val bagMap = bagsSnapshot.documents.associateBy { it.id }

            val customerCache = mutableMapOf<String, String>()

            val reservations = reservationsSnapshot.documents.map { doc ->
                val storeId = doc.getString("storeId") ?: ""
                val bagId = doc.getString("bagId") ?: ""
                val customerId = doc.getString("customerId") ?: ""
                val quantity = doc.getLong("quantity")?.toInt() ?: 1

                val bagDoc = bagMap[bagId]
                val bagTitle = bagDoc?.getString("title") ?: "Verrassingspakket"
                val unitPrice = bagDoc?.getDouble("price") ?: 0.0
                val pickupWindow = bagDoc?.let {formatPickupTimestamps(it)} ?: "Niet opgegeven"

                val customerName = if (customerId.isNotBlank()) {
                    customerCache.getOrPut(customerId) {
                        try {
                            val userDoc = db.collection("users").document(customerId).get().await()
                            userDoc.getString("name")
                                ?: userDoc.getString("email")
                                ?: "Klant"
                        } catch (e: Exception) {
                            "Klant"
                        }
                    }
                } else {
                    "Klant"
                }

                val createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time
                    ?: doc.getLong("createdAt")
                    ?: 0L

                MerchantReservation(
                    id = doc.id,
                    bagId = bagId,
                    bagTitle = bagTitle,
                    storeId = storeId,
                    storeName = storeMap[storeId] ?: "Onbekende winkel",
                    customerId = customerId,
                    customerName = customerName,
                    pickupCode = doc.getString("pickupCode") ?: "-",
                    quantity = quantity,
                    totalPrice = unitPrice * quantity,
                    pickupWindow = pickupWindow,
                    status = doc.getString("status") ?: "reserved",
                    createdAt = createdAtMillis
                )
            }.sortedByDescending { it.createdAt }

            Result.success(reservations)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class CustomerLocation(
        val latitude: Double,
        val longitude: Double,
        val city: String
    )

    data class CustomerPackageItem(
        val bagId: String,
        val storeId: String,
        val storeName: String,
        val storeCategory: String,
        val storeAddress: String,
        val storeLat: Double,
        val storeLon: Double,
        val title: String,
        val description: String,
        val price: Double,
        val originalValue: Double,
        val quantity: Int,
        val pickupWindow: String,
        val imageBase64: String,
        val distanceKm: Double = 0.0
    )

    suspend fun getCustomerSavedLocation(uid: String): Result<CustomerLocation?> {
        return try {
            val doc = db.collection("users").document(uid).get().await()
            val geoPoint = doc.getGeoPoint("location")
            val city = doc.getString("city") ?: ""
            if (geoPoint != null && city.isNotBlank()) {
                Result.success(CustomerLocation(geoPoint.latitude, geoPoint.longitude, city))
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveCustomerLocation(
        uid: String,
        latitude: Double,
        longitude: Double,
        city: String
    ): Result<Unit> {
        return try {
            val updates = mapOf(
                "location" to com.google.firebase.firestore.GeoPoint(latitude, longitude),
                "city" to city
            )
            db.collection("users").document(uid).set(
                updates,
                com.google.firebase.firestore.SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAvailablePackagesWithStores(): Result<List<CustomerPackageItem>> {
        return try {
            // 1. Haal alle pakketten op waarvan nog voorraad is
            val bagsSnapshot = db.collection("bags")
                .whereGreaterThan("quantity", 0)
                .get()
                .await()

            if (bagsSnapshot.isEmpty) {
                return Result.success(emptyList())
            }

            // 2. Haal alle winkels op zodat we de locatie (GeoPoint) per winkel kennen
            val storesSnapshot = db.collection("stores").get().await()
            val storeDocs = storesSnapshot.documents.associateBy { it.id }

            val items = bagsSnapshot.documents.mapNotNull { bagDoc ->
                if (isBagExpired(bagDoc)) return@mapNotNull null
                val storeId = bagDoc.getString("storeId") ?: return@mapNotNull null
                val storeDoc = storeDocs[storeId]
                val geoPoint = storeDoc?.getGeoPoint("location")

                CustomerPackageItem(
                    bagId = bagDoc.id,
                    storeId = storeId,
                    storeName = bagDoc.getString("storeName")
                        ?: storeDoc?.getString("name")
                        ?: "Onbekende winkel",
                    storeCategory = storeDoc?.getString("category") ?: "",
                    storeAddress = storeDoc?.getString("address") ?: "",
                    storeLat = geoPoint?.latitude ?: 0.0,
                    storeLon = geoPoint?.longitude ?: 0.0,
                    title = bagDoc.getString("title") ?: "Verrassingspakket",
                    description = bagDoc.getString("description") ?: "",
                    price = bagDoc.getDouble("price") ?: 0.0,
                    originalValue = bagDoc.getDouble("originalValue") ?: 0.0,
                    quantity = bagDoc.getLong("quantity")?.toInt() ?: 0,
                    pickupWindow = formatPickupTimestamps(bagDoc)   ,
                    imageBase64 = bagDoc.getString("imageBase64") ?: ""
                )
            }

            Result.success(items)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class StoreWithPackages(
        val storeId: String,
        val name: String,
        val category: String,
        val address: String,
        val latitude: Double,
        val longitude: Double,
        val distanceKm: Double = 0.0,
        val availablePackages: List<CustomerPackageItem> = emptyList()
    )

    suspend fun getStoresWithAvailablePackages(): Result<List<StoreWithPackages>> {
        return try {
            val storesSnapshot = db.collection("stores").get().await()
            val bagsSnapshot = db.collection("bags")
                .whereGreaterThan("quantity", 0)
                .get()
                .await()

            val storeDocs = storesSnapshot.documents.associateBy { it.id }

            val packagesByStore = bagsSnapshot.documents.mapNotNull { bagDoc ->
                if (isBagExpired(bagDoc)) return@mapNotNull null
                val storeId = bagDoc.getString("storeId") ?: return@mapNotNull null
                val storeDoc = storeDocs[storeId]
                val geoPoint = storeDoc?.getGeoPoint("location")

                CustomerPackageItem(
                    bagId = bagDoc.id,
                    storeId = storeId,
                    storeName = bagDoc.getString("storeName")
                        ?: storeDoc?.getString("name")
                        ?: "Onbekende winkel",
                    storeCategory = storeDoc?.getString("category") ?: "",
                    storeAddress = storeDoc?.getString("address") ?: "",
                    storeLat = geoPoint?.latitude ?: 0.0,
                    storeLon = geoPoint?.longitude ?: 0.0,
                    title = bagDoc.getString("title") ?: "Verrassingspakket",
                    description = bagDoc.getString("description") ?: "",
                    price = bagDoc.getDouble("price") ?: 0.0,
                    originalValue = bagDoc.getDouble("originalValue") ?: 0.0,
                    quantity = bagDoc.getLong("quantity")?.toInt() ?: 0,
                    pickupWindow = formatPickupTimestamps(bagDoc),
                    imageBase64 = bagDoc.getString("imageBase64") ?: ""
                )
            }.groupBy { it.storeId }

            val storesWithPackages = storesSnapshot.documents.mapNotNull { storeDoc ->
                val geoPoint = storeDoc.getGeoPoint("location") ?: return@mapNotNull null
                StoreWithPackages(
                    storeId = storeDoc.id,
                    name = storeDoc.getString("name") ?: "Onbekende winkel",
                    category = storeDoc.getString("category") ?: "",
                    address = storeDoc.getString("address") ?: "",
                    latitude = geoPoint.latitude,
                    longitude = geoPoint.longitude,
                    availablePackages = packagesByStore[storeDoc.id] ?: emptyList()
                )
            }

            Result.success(storesWithPackages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reservePackage(
        bagId: String,
        storeId: String,
        customerId: String,
        quantity: Int
    ): Result<String> {
        return try {
            val bagRef = db.collection("bags").document(bagId)
            val newReservationRef = db.collection("reservations").document()
            val pickupCode = "GE-${(1000..9999).random()}"

            db.runTransaction { transaction ->
                val snapshot = transaction.get(bagRef)
                val currentQuantity = snapshot.getLong("quantity")?.toInt() ?: 0

                if (currentQuantity < quantity) {
                    throw Exception("Niet genoeg pakketten meer beschikbaar.")
                }

                transaction.update(bagRef, "quantity", currentQuantity - quantity)

                val reservationData = hashMapOf(
                    "bagId" to bagId,
                    "storeId" to storeId,
                    "customerId" to customerId,
                    "pickupCode" to pickupCode,
                    "quantity" to quantity,
                    "status" to "Gereserveerd",
                    "createdAt" to com.google.firebase.Timestamp.now()
                )
                transaction.set(newReservationRef, reservationData)
            }.await()

            Result.success(pickupCode)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    private fun observeStoreDocuments(): Flow<Result<List<DocumentSnapshot>>> = callbackFlow {
        val listener = db.collection("stores")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(Result.success(snapshot.documents))
                }
            }
        awaitClose { listener.remove() }
    }

    private fun observeAvailableBagDocuments(): Flow<Result<List<DocumentSnapshot>>> = callbackFlow {
        val listener = db.collection("bags")
            .whereGreaterThan("quantity", 0)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(Result.success(snapshot.documents))
                }
            }
        awaitClose { listener.remove() }
    }

    // Live stream voor het startscherm (alle beschikbare pakketten)
    fun observeAvailablePackagesWithStores(): Flow<Result<List<CustomerPackageItem>>> {
        return combine(observeStoreDocuments(), observeAvailableBagDocuments()) { storesRes, bagsRes ->
            val storeDocsList = storesRes.getOrElse { return@combine Result.failure(it) }
            val bagDocsList = bagsRes.getOrElse { return@combine Result.failure(it) }

            val storeDocs = storeDocsList.associateBy { it.id }

            val items = bagDocsList.mapNotNull { bagDoc ->
                if (isBagExpired(bagDoc)) return@mapNotNull null
                val storeId = bagDoc.getString("storeId") ?: return@mapNotNull null
                val storeDoc = storeDocs[storeId]
                val geoPoint = storeDoc?.getGeoPoint("location")

                CustomerPackageItem(
                    bagId = bagDoc.id,
                    storeId = storeId,
                    storeName = bagDoc.getString("storeName")
                        ?: storeDoc?.getString("name")
                        ?: "Onbekende winkel",
                    storeCategory = storeDoc?.getString("category") ?: "",
                    storeAddress = storeDoc?.getString("address") ?: "",
                    storeLat = geoPoint?.latitude ?: 0.0,
                    storeLon = geoPoint?.longitude ?: 0.0,
                    title = bagDoc.getString("title") ?: "Verrassingspakket",
                    description = bagDoc.getString("description") ?: "",
                    price = bagDoc.getDouble("price") ?: 0.0,
                    originalValue = bagDoc.getDouble("originalValue") ?: 0.0,
                    quantity = bagDoc.getLong("quantity")?.toInt() ?: 0,
                    pickupWindow = formatPickupTimestamps(bagDoc),
                    imageBase64 = bagDoc.getString("imageBase64") ?: ""
                )
            }
            Result.success(items)
        }
    }

    // Live stream voor het kaartscherm (winkels + hun actuele pakketten)
    fun observeStoresWithAvailablePackages(): Flow<Result<List<StoreWithPackages>>> {
        return combine(observeStoreDocuments(), observeAvailableBagDocuments()) { storesRes, bagsRes ->
            val storeDocsList = storesRes.getOrElse { return@combine Result.failure(it) }
            val bagDocsList = bagsRes.getOrElse { return@combine Result.failure(it) }

            val storeDocs = storeDocsList.associateBy { it.id }

            val packagesByStore = bagDocsList.mapNotNull { bagDoc ->
                if (isBagExpired(bagDoc)) return@mapNotNull null
                val storeId = bagDoc.getString("storeId") ?: return@mapNotNull null
                val storeDoc = storeDocs[storeId]
                val geoPoint = storeDoc?.getGeoPoint("location")

                CustomerPackageItem(
                    bagId = bagDoc.id,
                    storeId = storeId,
                    storeName = bagDoc.getString("storeName")
                        ?: storeDoc?.getString("name")
                        ?: "Onbekende winkel",
                    storeCategory = storeDoc?.getString("category") ?: "",
                    storeAddress = storeDoc?.getString("address") ?: "",
                    storeLat = geoPoint?.latitude ?: 0.0,
                    storeLon = geoPoint?.longitude ?: 0.0,
                    title = bagDoc.getString("title") ?: "Verrassingspakket",
                    description = bagDoc.getString("description") ?: "",
                    price = bagDoc.getDouble("price") ?: 0.0,
                    originalValue = bagDoc.getDouble("originalValue") ?: 0.0,
                    quantity = bagDoc.getLong("quantity")?.toInt() ?: 0,
                    pickupWindow = formatPickupTimestamps(bagDoc),
                    imageBase64 = bagDoc.getString("imageBase64") ?: ""
                )
            }.groupBy { it.storeId }

            val storesWithPackages = storeDocsList.mapNotNull { storeDoc ->
                val geoPoint = storeDoc.getGeoPoint("location") ?: return@mapNotNull null
                StoreWithPackages(
                    storeId = storeDoc.id,
                    name = storeDoc.getString("name") ?: "Onbekende winkel",
                    category = storeDoc.getString("category") ?: "",
                    address = storeDoc.getString("address") ?: "",
                    latitude = geoPoint.latitude,
                    longitude = geoPoint.longitude,
                    availablePackages = packagesByStore[storeDoc.id] ?: emptyList()
                )
            }
            Result.success(storesWithPackages)
        }
    }

    fun observeCustomerReservationsOfflineFirst(
        customerId: String,
        reservationDao: ReservationDao
    ): Flow<List<ReservationEntity>> = callbackFlow {
        val roomJob = launch {
            reservationDao.observeReservationsForCustomer(customerId).collect { cachedList ->
                trySend(cachedList)
            }
        }

        val firestoreListener = db.collection("reservations")
            .whereEqualTo("customerId", customerId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener

                launch {
                    val bagIds = snapshot.documents.mapNotNull { it.getString("bagId") }.distinct()
                    val storeIds = snapshot.documents.mapNotNull { it.getString("storeId") }.distinct()

                    val bagMap = try {
                        if (bagIds.isEmpty()) emptyMap()
                        else db.collection("bags").get().await().documents.associateBy { it.id }
                    } catch (e: Exception) {
                        emptyMap()
                    }

                    val storeMap = try {
                        if (storeIds.isEmpty()) emptyMap()
                        else db.collection("stores").get().await().documents.associateBy { it.id }
                    } catch (e: Exception) {
                        emptyMap()
                    }

                    val entities = snapshot.documents.map { doc ->
                        val bagId = doc.getString("bagId") ?: ""
                        val storeId = doc.getString("storeId") ?: ""
                        val quantity = doc.getLong("quantity")?.toInt() ?: 1

                        val bagDoc = bagMap[bagId]
                        val storeDoc = storeMap[storeId]

                        val unitPrice = bagDoc?.getDouble("price") ?: 0.0
                        val createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time
                            ?: doc.getLong("createdAt")
                            ?: 0L

                        ReservationEntity(
                            id = doc.id,
                            customerId = customerId,
                            bagTitle = bagDoc?.getString("title") ?: "Verrassingspakket",
                            storeName = storeDoc?.getString("name")
                                ?: bagDoc?.getString("storeName")
                                ?: "Onbekende winkel",
                            storeAddress = storeDoc?.getString("address") ?: "",
                            pickupCode = doc.getString("pickupCode") ?: "-",
                            quantity = quantity,
                            totalPrice = unitPrice * quantity,
                            pickupWindow = bagDoc?.let { formatPickupTimestamps(it) } ?: "Niet opgegeven",
                            status = normalizeReservationStatus(doc.getString("status")),
                            createdAt = createdAtMillis
                        )
                    }

                    reservationDao.syncReservations(customerId, entities)
                }
            }

        awaitClose {
            roomJob.cancel()
            firestoreListener.remove()
        }
    }

    private fun normalizeReservationStatus(rawStatus: String?): String {
        return when (rawStatus?.trim()?.lowercase()) {
            "opgehaald", "picked_up", "completed" -> "Opgehaald"
            "geannuleerd", "cancelled", "canceled" -> "Geannuleerd"
            else -> "Gereserveerd"
        }
    }

    fun observeReservationsForOwner(ownerId: String): Flow<Result<List<MerchantReservation>>> = callbackFlow {
        var reservationsListener: com.google.firebase.firestore.ListenerRegistration? = null

        val storesListener = db.collection("stores")
            .whereEqualTo("ownerId", ownerId)
            .addSnapshotListener { storesSnapshot, storeError ->
                if (storeError != null) {
                    trySend(Result.failure(storeError))
                    return@addSnapshotListener
                }
                if (storesSnapshot == null) return@addSnapshotListener

                val storeMap = storesSnapshot.documents.associate { doc ->
                    doc.id to (doc.getString("name") ?: "Onbekende winkel")
                }

                reservationsListener?.remove()

                if (storeMap.isEmpty()) {
                    trySend(Result.success(emptyList()))
                    return@addSnapshotListener
                }

                reservationsListener = db.collection("reservations")
                    .whereIn("storeId", storeMap.keys.take(30))
                    .addSnapshotListener { resSnapshot, resError ->
                        if (resError != null) {
                            trySend(Result.failure(resError))
                            return@addSnapshotListener
                        }
                        if (resSnapshot == null) return@addSnapshotListener

                        launch {
                            try {
                                val bagsSnapshot = db.collection("bags")
                                    .whereEqualTo("ownerId", ownerId)
                                    .get()
                                    .await()
                                val bagMap = bagsSnapshot.documents.associateBy { it.id }
                                val customerCache = mutableMapOf<String, String>()

                                val reservations = resSnapshot.documents.map { doc ->
                                    val storeId = doc.getString("storeId") ?: ""
                                    val bagId = doc.getString("bagId") ?: ""
                                    val customerId = doc.getString("customerId") ?: ""
                                    val quantity = doc.getLong("quantity")?.toInt() ?: 1

                                    val bagDoc = bagMap[bagId]
                                    val bagTitle = bagDoc?.getString("title") ?: "Verrassingspakket"
                                    val unitPrice = bagDoc?.getDouble("price") ?: 0.0
                                    val pickupWindow = bagDoc?.let { formatPickupTimestamps(it) } ?: "Niet opgegeven"

                                    val customerName = if (customerId.isNotBlank()) {
                                        customerCache.getOrPut(customerId) {
                                            try {
                                                val userDoc = db.collection("users").document(customerId).get().await()
                                                userDoc.getString("name")
                                                    ?: userDoc.getString("email")
                                                    ?: "Klant"
                                            } catch (e: Exception) {
                                                "Klant"
                                            }
                                        }
                                    } else {
                                        "Klant"
                                    }

                                    val createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time
                                        ?: doc.getLong("createdAt")
                                        ?: 0L

                                    MerchantReservation(
                                        id = doc.id,
                                        bagId = bagId,
                                        bagTitle = bagTitle,
                                        storeId = storeId,
                                        storeName = storeMap[storeId] ?: "Onbekende winkel",
                                        customerId = customerId,
                                        customerName = customerName,
                                        pickupCode = doc.getString("pickupCode") ?: "-",
                                        quantity = quantity,
                                        totalPrice = unitPrice * quantity,
                                        pickupWindow = pickupWindow,
                                        status = normalizeReservationStatus(doc.getString("status")),
                                        createdAt = createdAtMillis
                                    )
                                }.sortedByDescending { it.createdAt }

                                trySend(Result.success(reservations))
                            } catch (e: Exception) {
                                trySend(Result.failure(e))
                            }
                        }
                    }
            }

        awaitClose {
            reservationsListener?.remove()
            storesListener.remove()
        }
    }

    suspend fun updateReservationStatus(
        reservationId: String,
        bagId: String,
        quantity: Int,
        newStatus: String
    ): Result<Unit> {
        return try {
            val resRef = db.collection("reservations").document(reservationId)

            if (newStatus == "Geannuleerd" && bagId.isNotBlank()) {
                val bagRef = db.collection("bags").document(bagId)

                db.runTransaction { transaction ->
                    val resSnap = transaction.get(resRef)
                    val bagSnap = transaction.get(bagRef)

                    val currentStatus = normalizeReservationStatus(resSnap.getString("status"))
                    if (currentStatus != "Gereserveerd") {
                        throw Exception("Deze reservatie is al afgehandeld.")
                    }

                    transaction.update(resRef, "status", "Geannuleerd")

                    if (bagSnap.exists()) {
                        val currentQty = bagSnap.getLong("quantity")?.toInt() ?: 0
                        transaction.update(bagRef, "quantity", currentQty + quantity)
                    }
                }.await()
            } else {
                resRef.update("status", newStatus).await()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPackageById(bagId: String): CustomerPackageItem? {
        return try {
            val bagDoc = db.collection("bags").document(bagId).get().await()
            if (!bagDoc.exists()) return null

            val storeId = bagDoc.getString("storeId") ?: return null
            val storeDoc = db.collection("stores").document(storeId).get().await()
            val geoPoint = storeDoc.getGeoPoint("location")

            CustomerPackageItem(
                bagId = bagDoc.id,
                storeId = storeId,
                storeName = bagDoc.getString("storeName")
                    ?: storeDoc.getString("name")
                    ?: "Onbekende winkel",
                storeCategory = storeDoc.getString("category") ?: "",
                storeAddress = storeDoc.getString("address") ?: "",
                storeLat = geoPoint?.latitude ?: 0.0,
                storeLon = geoPoint?.longitude ?: 0.0,
                title = bagDoc.getString("title") ?: "Verrassingspakket",
                description = bagDoc.getString("description") ?: "",
                price = bagDoc.getDouble("price") ?: 0.0,
                originalValue = bagDoc.getDouble("originalValue") ?: 0.0,
                quantity = bagDoc.getLong("quantity")?.toInt() ?: 0,
                pickupWindow = formatPickupTimestamps(bagDoc),
                imageBase64 = bagDoc.getString("imageBase64") ?: ""
            )
        } catch (e: Exception) {
            null
        }
    }

    // 1. Live stream van alle favoriete winkel-ID's van de klant
    fun observeFavoriteStoreIds(uid: String): Flow<Set<String>> = callbackFlow {
        val listener = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val rawList = snapshot.get("favoriteStoreIds") as? List<*>
                val ids = rawList?.mapNotNull { it as? String }?.toSet() ?: emptySet()
                trySend(ids)
            }
        awaitClose { listener.remove() }
    }

    // 2. Winkel toevoegen aan of verwijderen uit favorieten
    suspend fun toggleFavoriteStore(
        uid: String,
        storeId: String,
        isCurrentlyFavorite: Boolean
    ): Result<Unit> {
        return try {
            val updateValue = if (isCurrentlyFavorite) {
                FieldValue.arrayRemove(storeId)
            } else {
                FieldValue.arrayUnion(storeId)
            }

            db.collection("users").document(uid)
                .set(
                    mapOf("favoriteStoreIds" to updateValue),
                    com.google.firebase.firestore.SetOptions.merge()
                )
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // 3. Combineer favoriete ID's met winkels + hun actuele pakketten
    fun observeFavoriteStores(uid: String): Flow<Result<List<StoreWithPackages>>> {
        return combine(
            observeFavoriteStoreIds(uid),
            observeStoresWithAvailablePackages()
        ) { favIds, storesResult ->
            val allStores = storesResult.getOrElse { return@combine Result.failure(it) }
            val favoriteStores = allStores.filter { it.storeId in favIds }
            Result.success(favoriteStores)
        }
    }

    private fun formatPickupTimestamps(doc: DocumentSnapshot): String {
        val start = doc.getTimestamp("pickupStart")?.toDate() ?: return "Niet opgegeven"
        val end = doc.getTimestamp("pickupEnd")?.toDate() ?: return "Niet opgegeven"

        val dateFormat = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        return "${dateFormat.format(start)} (${timeFormat.format(start)} - ${timeFormat.format(end)})"
    }

    private fun isBagExpired(doc: DocumentSnapshot): Boolean {
        val end = doc.getTimestamp("pickupEnd")?.toDate() ?: return false
        return end.before(Date())
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            if (email.trim().isBlank()) {
                return Result.failure(Exception("Vul een geldig e-mailadres in."))
            }
            auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

