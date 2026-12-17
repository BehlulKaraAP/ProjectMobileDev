package com.example.grabeat.screens.merchant

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.grabeat.data.FirebaseRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPackageScreen(repository: FirebaseRepository) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var stores by remember { mutableStateOf<List<FirebaseRepository.MerchantStore>>(emptyList()) }
    var selectedStoreId by rememberSaveable { mutableStateOf<String?>(null)}
    val selectedStore = stores.find { it.id == selectedStoreId }
    var storeDropdownExpanded by remember { mutableStateOf(false) }
    var isLoadingStores by remember { mutableStateOf(true) }

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var priceText by rememberSaveable { mutableStateOf("") }
    var originalValueText by rememberSaveable { mutableStateOf("") }
    var quantityText by rememberSaveable { mutableStateOf("") }
    var selectedDate by rememberSaveable { mutableStateOf("") }

    var startHour by rememberSaveable { mutableIntStateOf(17) }
    var startMinute by rememberSaveable { mutableIntStateOf(0) }
    var endHour by rememberSaveable { mutableIntStateOf(18) }
    var endMinute by rememberSaveable { mutableIntStateOf(0) }
    var showStartTimePicker by rememberSaveable { mutableStateOf(false) }
    var showEndTimePicker by rememberSaveable { mutableStateOf(false) }
    val formattedTimeWindow =
        "${formatTime(startHour, startMinute)} - ${formatTime(endHour, endMinute)}"

    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageBase64 by remember { mutableStateOf("") }
    var isProcessingImage by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val uid = repository.currentUser()?.uid
        if (uid != null) {
            repository.getStoresForOwner(uid).onSuccess { fetchedStores ->
                stores = fetchedStores
                if (selectedStoreId == null && fetchedStores.isNotEmpty()) {
                    selectedStoreId = fetchedStores.first().id
                }
            }
        }
        isLoadingStores = false
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            isProcessingImage = true
            coroutineScope.launch {
                val result = encodeUriToCompressedBase64(context, it)
                if (result != null) {
                    previewBitmap = result.first
                    imageBase64 = result.second
                } else {
                    isError = true
                    statusMessage = "Kon de gekozen afbeelding niet verwerken."
                }
                isProcessingImage = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        bitmap?.let {
            isProcessingImage = true
            coroutineScope.launch {
                val result = encodeBitmapToCompressedBase64(it)
                previewBitmap = result.first
                imageBase64 = result.second
                isProcessingImage = false
            }
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            cameraLauncher.launch(null)
        } else {
            isError = true
            statusMessage = "Cameratoestemming is geweigerd. Sta dit toe in je instellingen."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Nieuw Pakket Toevoegen",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (isLoadingStores) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(16.dp))
        } else if (stores.isEmpty()) {
            Text(
                text = "Je hebt nog geen winkel toegevoegd. Voeg eerst een winkel toe voordat je een pakket plaatst.",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        } else {
            ExposedDropdownMenuBox(
                expanded = storeDropdownExpanded,
                onExpandedChange = { storeDropdownExpanded = !storeDropdownExpanded }
            ) {
                OutlinedTextField(
                    value = selectedStore?.name ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Winkel") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = storeDropdownExpanded) },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = storeDropdownExpanded,
                    onDismissRequest = { storeDropdownExpanded = false }
                ) {
                    stores.forEach { store ->
                        DropdownMenuItem(
                            text = { Text(store.name) },
                            onClick = {
                                selectedStoreId = store.id
                                storeDropdownExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Titel (bijv. Verrassingspakket Brood)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Beschrijving") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text("Prijs (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                singleLine = true
            )

            OutlinedTextField(
                value = originalValueText,
                onValueChange = { originalValueText = it },
                label = { Text("Originele waarde (€)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = quantityText,
            onValueChange = { quantityText = it },
            label = { Text("Aantal pakketten") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = selectedDate,
                onValueChange = {},
                readOnly = true,
                label = { Text("Ophaalvenster") },
                placeholder = { Text("Kies een datum uit de kalender") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { showDatePicker = true }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Starttijd
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = formatTime(startHour, startMinute),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Starttijd") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showStartTimePicker = true }
                    )
                }

                // Eindtijd
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = formatTime(endHour, endMinute),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Eindtijd") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showEndTimePicker = true }
                    )
                }
            }

            if (showStartTimePicker) {
                val startPickerState = rememberTimePickerState(
                    initialHour = startHour,
                    initialMinute = startMinute,
                    is24Hour = true
                )
                AlertDialog(
                    onDismissRequest = { showStartTimePicker = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                startHour = startPickerState.hour
                                startMinute = startPickerState.minute
                                if (endHour < startHour || (endHour == startHour && endMinute <= startMinute)) {
                                    endHour = (startHour + 1) % 24
                                    endMinute = startMinute
                                }
                                showStartTimePicker = false
                            }
                        ) {
                            Text("Bevestigen")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showStartTimePicker = false }) {
                            Text("Annuleren")
                        }
                    },
                    text = {
                        TimePicker(state = startPickerState)
                    }
                )
            }

            if (showEndTimePicker) {
                val endPickerState = rememberTimePickerState(
                    initialHour = endHour,
                    initialMinute = endMinute,
                    is24Hour = true
                )
                AlertDialog(
                    onDismissRequest = { showEndTimePicker = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                endHour = endPickerState.hour
                                endMinute = endPickerState.minute
                                showEndTimePicker = false
                            }
                        ) {
                            Text("Bevestigen")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showEndTimePicker = false }) {
                            Text("Annuleren")
                        }
                    },
                    text = {
                        TimePicker(state = endPickerState)
                    }
                )
            }

            if (showDatePicker) {
                DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                datePickerState.selectedDateMillis?.let { millis ->
                                    selectedDate = formatMillisToDate(millis)
                                }
                                showDatePicker = false
                            }
                        ) {
                            Text("Bevestigen")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePicker = false }) {
                            Text("Annuleren")
                        }
                    }
                ) {
                    DatePicker(state = datePickerState)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isProcessingImage
                ) {
                    Text("Galerij")
                }

                OutlinedButton(
                    onClick = {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED

                        if (hasPermission) {
                            cameraLauncher.launch(null)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isProcessingImage
                ) {
                    Text("Camera")
                }
            }

            if (isProcessingImage) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Foto verwerken...")
                }
            }

            previewBitmap?.let { bitmap ->
                Spacer(modifier = Modifier.height(12.dp))
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Gekozen pakketfoto",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (statusMessage.isNotBlank()) {
                Text(
                    text = statusMessage,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Button(
                onClick = {
                    statusMessage = ""
                    isError = false

                    val price = priceText.replace(",", ".").toDoubleOrNull()
                    val originalValue = originalValueText.replace(",", ".").toDoubleOrNull()
                    val quantity = quantityText.toIntOrNull()
                    val uid = repository.currentUser()?.uid
                    val store = selectedStore

                    if (uid == null || store == null) {
                        isError = true
                        statusMessage = "Selecteer eerst een geldige winkel."
                    } else if (price == null || originalValue == null || price <= 0 || originalValue <= 0) {
                        isError = true
                        statusMessage = "Vul geldige bedragen in voor prijs en originele waarde."
                    } else if (quantity == null || quantity <= 0) {
                        isError = true
                        statusMessage = "Vul een geldig aantal pakketten in (minstens 1)."
                    } else if (imageBase64.isBlank()) {
                        isError = true
                        statusMessage = "Kies eerst een foto voor het pakket."
                    } else {
                        val selectedDateMillis = datePickerState.selectedDateMillis
                        if (selectedDateMillis == null) {
                            isError = true
                            statusMessage = "Kies eerst een geldige datum."
                            return@Button
                        }

                        val pickupStart = combineDateAndTimeToTimestamp(selectedDateMillis, startHour, startMinute)
                        val pickupEnd = combineDateAndTimeToTimestamp(selectedDateMillis, endHour, endMinute)

                        if (!pickupEnd.toDate().after(pickupStart.toDate())) {
                            isError = true
                            statusMessage = "De eindtijd moet na de starttijd liggen."
                            return@Button
                        }

                        isSaving = true
                        coroutineScope.launch {
                            val result = repository.addPackage(
                                ownerId = uid,
                                storeId = store.id,
                                storeName = store.name,
                                title = title,
                                description = description,
                                price = price,
                                originalValue = originalValue,
                                quantity = quantity,
                                pickupStart = pickupStart,
                                pickupEnd = pickupEnd,
                                imageBase64 = imageBase64
                            )
                            isSaving = false

                            result.onSuccess {
                                isError = false
                                statusMessage = "Pakket succesvol opgeslagen!"
                                title = ""
                                description = ""
                                priceText = ""
                                originalValueText = ""
                                quantityText = ""
                                selectedDate = ""
                                datePickerState.selectedDateMillis = null
                                startHour = 17
                                startMinute = 0
                                endHour = 18
                                endMinute = 0
                                previewBitmap = null
                                imageBase64 = ""
                            }.onFailure { error ->
                                isError = true
                                statusMessage = "Fout bij opslaan: ${error.localizedMessage}"
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = selectedStore != null &&
                        title.isNotBlank() &&
                        description.isNotBlank() &&
                        priceText.isNotBlank() &&
                        originalValueText.isNotBlank() &&
                        quantityText.isNotBlank() &&
                        selectedDate.isNotBlank() &&
                        imageBase64.isNotBlank() &&
                        !isSaving &&
                        !isProcessingImage
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Pakket Opslaan")
                }
            }
        }
    }
}

suspend fun encodeUriToCompressedBase64(context: Context, uri: Uri): Pair<Bitmap, String>? {
    return withContext(Dispatchers.IO) {
        try {
            val inputStream =
                context.contentResolver.openInputStream(uri) ?: return@withContext null
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()

            if (originalBitmap == null) return@withContext null
            encodeBitmapToCompressedBase64(originalBitmap)
        } catch (e: Exception) {
            null
        }
    }
}

suspend fun encodeBitmapToCompressedBase64(originalBitmap: Bitmap): Pair<Bitmap, String> {
    return withContext(Dispatchers.IO) {
        val maxDimension = 600
        val ratio = minOf(
            maxDimension.toFloat() / originalBitmap.width,
            maxDimension.toFloat() / originalBitmap.height
        )
        val scaledBitmap = if (ratio < 1f) {
            Bitmap.createScaledBitmap(
                originalBitmap,
                (originalBitmap.width * ratio).toInt(),
                (originalBitmap.height * ratio).toInt(),
                true
            )
        } else {
            originalBitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
        val byteArray = outputStream.toByteArray()
        val base64String = Base64.encodeToString(byteArray, Base64.NO_WRAP)

        Pair(scaledBitmap, base64String)
    }
}
private fun formatMillisToDate(millis: Long): String {
    val formatter = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    return formatter.format(Date(millis))
}

private fun formatTime(hour: Int, minute: Int): String {
    return String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
}

private fun combineDateAndTimeToTimestamp(utcDateMillis: Long, hour: Int, minute: Int): Timestamp {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDateMillis
    }
    val localCal = Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return Timestamp(localCal.time)
}