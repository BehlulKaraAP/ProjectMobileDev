package com.example.grabeat.screens.customer

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.grabeat.data.FirebaseRepository
import com.example.grabeat.R

sealed class CustomerScreen(val route: String, val title: String, val iconResId: Int) {
    object Home : CustomerScreen("customer_home", "Pakketten", R.drawable.home)
    object Map : CustomerScreen("customer_map", "Kaart", R.drawable.location_on)
    object Reservations : CustomerScreen("customer_reservations", "Reservaties", R.drawable.package_2)
    object Profile : CustomerScreen("customer_profile", "Profiel", R.drawable.account_circle)
}

@Composable
fun CustomerMainScreen(
    repository: FirebaseRepository,
    onLogout: () -> Unit
) {
    val navController = rememberNavController()
    val items = listOf(
        CustomerScreen.Home,
        CustomerScreen.Map,
        CustomerScreen.Reservations,
        CustomerScreen.Profile
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination

                items.forEach { screen ->
                    val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                    NavigationBarItem(
                        icon = { Icon(painter = painterResource(id = screen.iconResId),
                               contentDescription = screen.title)},
                        label = { Text(screen.title) },
                        selected = selected,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CustomerScreen.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(CustomerScreen.Home.route) {
                CustomerHomeScreen(repository = repository)
            }
            composable(CustomerScreen.Map.route) {
                CustomerPlaceholderScreen(title = "Winkels op de kaart")
            }
            composable(CustomerScreen.Reservations.route) {
                CustomerPlaceholderScreen(title = "Mijn reservaties")
            }
            composable(CustomerScreen.Profile.route) {
                CustomerProfilePlaceholder(
                    repository = repository,
                    onLogout = onLogout
                )
            }
        }
    }
}

@Composable
private fun CustomerPlaceholderScreen(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CustomerProfilePlaceholder(
    repository: FirebaseRepository,
    onLogout: () -> Unit
) {
    val email = repository.currentUser()?.email ?: "Klant"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Mijn Profiel",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = email,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onLogout,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error
            )
        ) {
            Text("Uitloggen")
        }
    }
}