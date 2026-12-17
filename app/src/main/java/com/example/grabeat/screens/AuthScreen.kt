package com.example.grabeat.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.grabeat.data.FirebaseRepository
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(repository: FirebaseRepository, onLoginSuccess: () -> Unit){
    var isRegistering by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var role by rememberSaveable { mutableStateOf("customer") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading: Boolean by remember { mutableStateOf(false) }

    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    Column( modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ){
        Text(
            text = "Grab&Eat",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (isRegistering) "Maak een account aan" else "Welkom terug!",
            style = MaterialTheme.typography.titleMedium
        )

        Spacer(modifier = Modifier.height(24.dp))

        if (isRegistering){
            Text(
                text = "Ik wil Grab&Eat gebruiken als:",
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Naam") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = role == "customer",
                    onClick = { role = "customer"}
                )
                Text("Klant")

                Spacer(modifier = Modifier.width(16.dp))

                RadioButton(
                    selected = role == "merchant",
                    onClick = { role = "merchant"}
                )
                Text("Handelaar")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("E-mail") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Wachtwoord") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        if (!isRegistering) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                TextButton(
                    onClick = {
                        errorMessage = ""
                        infoMessage = ""
                        showResetDialog = true
                    }
                ) {
                    Text("Wachtwoord vergeten?")
                }
            }
        } else {
            Spacer(modifier = Modifier.height(20.dp))
        }

        if (infoMessage.isNotBlank()) {
            Text(
                text = infoMessage,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (errorMessage.isNotBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))
        }

        Button(
            onClick = {
                errorMessage = ""
                infoMessage = ""

                if (email.trim().isEmpty() || password.isEmpty()) {
                    errorMessage = "Vul je e-mail en wachtwoord in."
                }else if(isRegistering && name.trim().isEmpty()) {
                    errorMessage = "Vul je naam in."
                } else if (isRegistering && password.length < 6) {
                    errorMessage = "Je wachtwoord moet minstens 6 tekens bevatten."
                } else {
                    scope.launch {
                        isLoading = true

                        val result = if (isRegistering) {
                            repository.register(name, email, password, role)
                        } else {
                            repository.login(email, password)
                        }

                        isLoading = false

                        result.onSuccess {
                            onLoginSuccess()
                        }.onFailure { error ->
                            errorMessage = when (error){
                                is FirebaseAuthUserCollisionException -> "Dit e-mailadres is al in gebruik door een ander account!"
                                is FirebaseAuthInvalidCredentialsException -> "Het ingevoerde e-mailadres of wachtwoord is onjuist."
                                is FirebaseAuthInvalidUserException -> "Er is geen account gevonden met dit e-mailadres."
                                else -> "Er is iets misgegaan."
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            if (isLoading){
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text(if (isRegistering) "Registreren" else "Inloggen")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(
            onClick = {
                isRegistering = !isRegistering
                errorMessage = ""
                infoMessage = ""
            }
        ) {
            Text(
                if (isRegistering) {
                    "heb je al een account? Log in"
                } else {
                    "Nog geen account? Registreer"
                }
            )
        }
    }

    if (showResetDialog) {
        var resetEmail by rememberSaveable { mutableStateOf(email) }
        var isSendingReset by remember { mutableStateOf(false) }
        var dialogError by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = {
                if (!isSendingReset) showResetDialog = false
            },
            title = { Text("Wachtwoord herstellen") },
            text = {
                Column {
                    Text(
                        text = "Vul je e-mailadres in. We sturen je een link om een nieuw wachtwoord in te stellen.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            dialogError = ""
                        },
                        label = { Text("E-mailadres") },
                        singleLine = true,
                        enabled = !isSendingReset,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (dialogError.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = dialogError,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSendingReset,
                    onClick = {
                        val trimmed = resetEmail.trim()
                        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
                            dialogError = "Vul een geldig e-mailadres in."
                            return@TextButton
                        }

                        isSendingReset = true
                        scope.launch {
                            val result = repository.sendPasswordResetEmail(trimmed)
                            isSendingReset = false

                            result.onSuccess {
                                email = trimmed
                                showResetDialog = false
                                infoMessage = "Er is een herstellink verstuurd. Controleer ook je spamfolder."
                            }.onFailure { error ->
                                dialogError = error.localizedMessage ?: "Versturen mislukt."
                            }
                        }
                    }
                ) {
                    if (isSendingReset) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Verstuur link")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSendingReset,
                    onClick = { showResetDialog = false }
                ) {
                    Text("Annuleren")
                }
            }
        )
    }

}