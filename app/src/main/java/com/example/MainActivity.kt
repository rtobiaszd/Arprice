package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.navigation.NfceRoute
import com.example.ui.navigation.RadarRoute
import com.example.ui.navigation.RulesRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.nfce.NfceImportScreen
import com.example.ui.radar.PriceRadarScreen
import com.example.ui.rules.GuardrailsConfigScreen
import com.example.ui.scanner.ScannerScreen
import com.example.ui.theme.HudObsidian
import com.example.ui.theme.HudSlateSurface
import com.example.ui.theme.PrecosAoVivoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PrecosAoVivoTheme(darkTheme = true, dynamicColor = false) {
                PrecosAoVivoRoot()
            }
        }
    }
}

private data class NavTabItem(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val route: Any,
    val testTag: String,
    val matches: (androidx.navigation.NavDestination?) -> Boolean
)

@Composable
fun PrecosAoVivoRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val tabs = listOf(
        NavTabItem(
            labelRes = R.string.nav_hud,
            selectedIcon = Icons.Filled.CenterFocusStrong,
            unselectedIcon = Icons.Outlined.CenterFocusStrong,
            route = ScannerRoute,
            testTag = "nav_hud_tab",
            matches = { it?.hasRoute<ScannerRoute>() == true }
        ),
        NavTabItem(
            labelRes = R.string.nav_radar,
            selectedIcon = Icons.Filled.Insights,
            unselectedIcon = Icons.Outlined.Insights,
            route = RadarRoute,
            testTag = "nav_radar_tab",
            matches = { it?.hasRoute<RadarRoute>() == true }
        ),
        NavTabItem(
            labelRes = R.string.nav_nfce,
            selectedIcon = Icons.Filled.QrCodeScanner,
            unselectedIcon = Icons.Outlined.QrCodeScanner,
            route = NfceRoute(initialUrl = null),
            testTag = "nav_nfce_tab",
            matches = { it?.hasRoute<NfceRoute>() == true }
        ),
        NavTabItem(
            labelRes = R.string.nav_rules,
            selectedIcon = Icons.Filled.Tune,
            unselectedIcon = Icons.Outlined.Tune,
            route = RulesRoute,
            testTag = "nav_rules_tab",
            matches = { it?.hasRoute<RulesRoute>() == true }
        )
    )

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = HudObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useNavigationRail) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = 0.5.dp,
                            color = com.example.ui.theme.HudHairline
                        )
                        NavigationBar(
                            containerColor = HudSlateSurface,
                            tonalElevation = 0.dp
                        ) {
                            tabs.forEach { tab ->
                                val selected = tab.matches(currentDestination)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                        selectedIconColor = com.example.ui.theme.BestValueEmerald,
                                        selectedTextColor = com.example.ui.theme.DarkTextPrimary,
                                        indicatorColor = com.example.ui.theme.BestValueContainer,
                                        unselectedIconColor = com.example.ui.theme.DarkTextSecondary,
                                        unselectedTextColor = com.example.ui.theme.DarkTextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = HudSlateSurface,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        tabs.forEach { tab ->
                            val selected = tab.matches(currentDestination)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ScannerRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<ScannerRoute> {
                        ScannerScreen(
                            onOpenNfceWithUrl = { qrUrl ->
                                navController.navigate(NfceRoute(initialUrl = qrUrl)) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                    composable<RadarRoute> {
                        PriceRadarScreen(
                            modifier = Modifier.statusBarsPadding()
                        )
                    }
                    composable<NfceRoute> { entry ->
                        val args = entry.toRoute<NfceRoute>()
                        NfceImportScreen(
                            initialUrl = args.initialUrl,
                            onOpenQrCamera = { navigateToTab(ScannerRoute) },
                            modifier = Modifier.statusBarsPadding()
                        )
                    }
                    composable<RulesRoute> {
                        GuardrailsConfigScreen(
                            modifier = Modifier.statusBarsPadding()
                        )
                    }
                }
            }
        }
    }
}
