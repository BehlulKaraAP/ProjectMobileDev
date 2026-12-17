package com.example.grabeat.screens.customer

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.grabeat.R
import com.example.grabeat.data.DarkModeSettingCard
import com.example.grabeat.data.FirebaseRepository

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
    var selectedPackage by remember { mutableStateOf<FirebaseRepository.CustomerPackageItem?>(null) }
    var selectedPackageId by rememberSaveable { mutableStateOf<String?>(null) }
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
                CustomerHomeScreen(repository = repository, onPackageClick = {pkg ->
                    selectedPackage = pkg
                    navController.navigate("package_detail/${pkg.bagId}")
                })
            }
            composable(CustomerScreen.Map.route) {
                CustomerMapScreen(repository = repository, onPackageClick = {pkg ->
                    selectedPackage = pkg
                    navController.navigate("package_detail/${pkg.bagId}")
                })
            }
            composable("package_detail/{bagId}") { backStackEntry ->
                val bagId = backStackEntry.arguments?.getString("bagId") ?: return@composable

                var currentPkg by remember {
                    mutableStateOf(selectedPackage?.takeIf { it.bagId == bagId })
                }

                LaunchedEffect(bagId) {
                    if (currentPkg == null) {
                        currentPkg = repository.getPackageById(bagId)
                    }
                }

                selectedPackage?.let { pkg ->
                    PackageDetailScreen(
                        pkg = pkg,
                        repository = repository,
                        onNavigateBack = {
                            navController.popBackStack()
                        }
                    )
                }
            }
            composable(CustomerScreen.Reservations.route) {
                CustomerReservationsScreen(repository = repository)
            }
            composable(CustomerScreen.Profile.route) {
                ProfilePlaceholderScreen(repository = repository,
                    onNavigateToFavorites = {
                        navController.navigate("favorite_stores")
                    },
                    onLogout = onLogout)
            }
            composable("favorite_stores") {
                FavoriteStoresScreen(
                    repository = repository,
                    onNavigateBack = {
                        navController.popBackStack()
                    }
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
fun ProfilePlaceholderScreen(repository: FirebaseRepository,
                             onNavigateToFavorites: () -> Unit,
                             onLogout: () -> Unit
) {
    val email = repository.currentUser()?.email ?: ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "Mijn profiel",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        if (email.isNotBlank()) {
            Text(
                text = email,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            onClick = onNavigateToFavorites,
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.select_check_box),
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color(0xFFFFB300),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Favoriete winkels",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Bekijk je opgeslagen winkels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        DarkModeSettingCard()

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Uitloggen")
        }
    }
}