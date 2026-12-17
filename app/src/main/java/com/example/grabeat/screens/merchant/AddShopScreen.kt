package com.example.grabeat.screens.merchant

import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.grabeat.data.FirebaseRepository
import com.example.grabeat.data.local.GrabEatDatabase
import com.example.grabeat.data.remote.NominatimRepository
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddShopScreen(repository: FirebaseRepository) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val nominatimRepository = remember {
        NominatimRepository(GrabEatDatabase.getDatabase(context).cachedAddressDao())
    }

    var shopName by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }

    var categoryExpanded by remember { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableStateOf("") }
    val categories = listOf("Bakker", "Supermarkt", "Restaurant", "Slager")

    var selectedPoint by rememberSaveable { mutableStateOf<GeoPoint?>(null) }
    var isGeocoding by rememberSaveable { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var saveMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Nieuwe Winkel Toevoegen",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        OutlinedTextField(
            value = shopName,
            onValueChange = { shopName = it },
            label = { Text("Naam van de winkel") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        ExposedDropdownMenuBox(
            expanded = categoryExpanded,
            onExpandedChange = { categoryExpanded = !categoryExpanded }
        ) {
            OutlinedTextField(
                value = selectedCategory,
                onValueChange = {},
                readOnly = true,
                label = { Text("Categorie") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false }
            ) {
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category) },
                        onClick = {
                            selectedCategory = category
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text("Selecteer de locatie op de kaart:")
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
        ) {
            AndroidView(
                factory = { ctx ->
                    // Basisconfiguratie voor osmdroid vereist door het beleid van OpenStreetMap
//                    Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
//                    Configuration.getInstance().userAgentValue = ctx.packageName

                    MapView(ctx).apply {
//                        setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
                        setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.OpenTopo)
                        setMultiTouchControls(true)
                        controller.setZoom(15.0)
                        // Standaard startpunt (bijv. Antwerpen)
                        val startPoint = GeoPoint(51.2194, 4.4025)
                        controller.setCenter(startPoint)

                        setOnTouchListener { v, event ->
                            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                            false
                        }

                        val marker = Marker(this)

                        val mapEventsReceiver = object : MapEventsReceiver {
                            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                p?.let { geoPoint ->
                                    selectedPoint = geoPoint

                                    marker.position = geoPoint
                                    marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                    if (!overlays.contains(marker)) {
                                        overlays.add(marker)
                                    }
                                    invalidate() // Herteken de kaart

                                    isGeocoding = true
                                    coroutineScope.launch {
                                        nominatimRepository.reverseGeocodeBuilding(
                                            lat = geoPoint.latitude,
                                            lon = geoPoint.longitude
                                        ).onSuccess { cached ->
                                            address = cached.streetAndNumber.ifBlank { "Adres niet gevonden" }
                                            city = cached.city
                                        }.onFailure {
                                            address = "Kon adres niet ophalen"
                                            city = ""
                                        }
                                        isGeocoding = false
                                    }
                                }
                                return true
                            }

                            override fun longPressHelper(p: GeoPoint?): Boolean = false
                        }

                        overlays.add(MapEventsOverlay(mapEventsReceiver))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(if (isGeocoding) "Adres aan het ophalen..." else "Adres (automatisch ingevuld)") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            label = { Text(if (isGeocoding) "Stad aan het ophalen..." else "Stad/Gemeente") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val uid = repository.currentUser()?.uid
                if (uid != null && selectedPoint != null) {
                    isSaving = true
                    coroutineScope.launch {
                        val result = repository.addShop(
                            ownerId = uid,
                            name = shopName,
                            category = selectedCategory,
                            address = address,
                            city = city,
                            latitude = selectedPoint!!.latitude,
                            longitude = selectedPoint!!.longitude
                        )
                        isSaving = false
                        result.onSuccess {
                            saveMessage = "Winkel succesvol opgeslagen!"
                            shopName = ""
                            address = ""
                            city = ""
                            selectedCategory = ""
                        }.onFailure { error ->
                            saveMessage = "Fout bij opslaan: ${error.localizedMessage}"
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = shopName.isNotBlank() && selectedCategory.isNotBlank() && address.isNotBlank() && city.isNotBlank() && selectedPoint != null && !isSaving
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Winkel Opslaan")
            }
        }
    }
}