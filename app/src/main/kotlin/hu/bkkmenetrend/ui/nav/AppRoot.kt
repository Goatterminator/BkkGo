package hu.bkkmenetrend.ui.nav

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import hu.bkkmenetrend.data.Settings
import hu.bkkmenetrend.ui.screens.AboutScreen
import hu.bkkmenetrend.ui.screens.FavoritesScreen
import hu.bkkmenetrend.ui.screens.HomeScreen
import hu.bkkmenetrend.ui.screens.JourneyDetailScreen
import hu.bkkmenetrend.ui.screens.MapScreen
import hu.bkkmenetrend.ui.screens.NearbyScreen
import hu.bkkmenetrend.ui.screens.NewsScreen
import hu.bkkmenetrend.ui.screens.OfflineScreen
import hu.bkkmenetrend.ui.screens.OnboardingScreen
import hu.bkkmenetrend.ui.screens.PlaceField
import hu.bkkmenetrend.ui.screens.PlacePickerScreen
import hu.bkkmenetrend.ui.screens.PlannerScreen
import hu.bkkmenetrend.ui.screens.PlannerViewModel
import hu.bkkmenetrend.ui.screens.RouteScreen
import hu.bkkmenetrend.ui.screens.SearchScreen
import hu.bkkmenetrend.ui.screens.SettingsScreen
import hu.bkkmenetrend.ui.screens.StopScreen
import hu.bkkmenetrend.ui.screens.TripScreen

/** Navigációs célok egy helyen. */
object Dest {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val MAP = "map"
    const val FAVORITES = "favorites"
    const val NEWS = "news"
    const val PLANNER = "planner"
    const val NEARBY = "nearby"
    const val OFFLINE = "offline"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val SEARCH = "search"
    const val APPEARANCE = "appearance"
    const val GAMES = "games"
    const val GAME_RUNNER = "games/runner"
    const val GAME_QUIZ = "games/quiz"
    const val COLLECTION = "games/collection"
    fun place(field: PlaceField) = "place/${field.name}"
    fun journey(i: Int) = "journey/$i"
    fun stop(key: String) = "stop/${Uri.encode(key)}"
    fun route(id: String, dir: Int = -1) = "route/${Uri.encode(id)}?dir=$dir"
    fun trip(tripId: String, stopIndex: Int = -1, day: Int = -1) = "trip/${Uri.encode(tripId)}?stop=$stopIndex&day=$day"
}

/** Képernyők közötti navigációs műveletek (a képernyők nem ismerik a NavControllert). */
class Nav(private val c: NavHostController) {
    fun to(route: String) = c.navigate(route) { launchSingleTop = true }
    fun back() { if (!c.popBackStack()) c.navigate(Dest.HOME) }
    fun tab(route: String) = c.navigate(route) {
        popUpTo(c.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    fun finishOnboarding() = c.navigate(Dest.HOME) { popUpTo(Dest.ONBOARDING) { inclusive = true } }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(Dest.HOME, "Főoldal", Icons.Outlined.Home, Icons.Filled.Home),
    Tab(Dest.MAP, "Térkép", Icons.Outlined.Map, Icons.Filled.Map),
    Tab(Dest.FAVORITES, "Kedvencek", Icons.Outlined.StarOutline, Icons.Filled.Star),
    Tab(Dest.GAMES, "Játék", Icons.Outlined.SportsEsports, Icons.Filled.SportsEsports),
    Tab(Dest.NEWS, "Hírek", Icons.Outlined.Newspaper, Icons.Filled.Newspaper),
)

@Composable
fun AppRoot(settings: Settings, pendingRoute: MutableState<String?>) {
    val nav = rememberNavController()
    val actions = Nav(nav)
    val activity = LocalContext.current as androidx.activity.ComponentActivity
    val planner: PlannerViewModel = viewModel(activity)
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val showBar = tabs.any { it.route == current }

    LaunchedEffect(pendingRoute.value) {
        pendingRoute.value?.let { r -> if (settings.onboardingDone) actions.tab(r); pendingRoute.value = null }
    }

    Scaffold(
        bottomBar = {
            if (showBar) hu.bkkmenetrend.ui.components.IosTabBar(
                tabs.map { Triple(it.label, it.icon, it.selectedIcon) },
                tabs.indexOfFirst { it.route == current },
            ) { i -> actions.tab(tabs[i].route) }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { pad ->
        NavHost(
            nav,
            startDestination = if (settings.onboardingDone) Dest.HOME else Dest.ONBOARDING,
            modifier = Modifier.padding(pad),
            // Finom, gyors iOS-szerű átmenet: enyhe beúszás oldalról + áttűnés.
            enterTransition = { fadeIn(tween(180)) + androidx.compose.animation.slideInHorizontally(tween(220)) { it / 8 } },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = { fadeOut(tween(120)) + androidx.compose.animation.slideOutHorizontally(tween(200)) { it / 8 } },
        ) {
            composable(Dest.ONBOARDING) { OnboardingScreen(onDone = actions::finishOnboarding) }
            composable(Dest.HOME) { HomeScreen(actions, planner, settings) }
            composable(Dest.MAP) { MapScreen(actions, settings) }
            composable(Dest.FAVORITES) { FavoritesScreen(actions, planner) }
            composable(Dest.NEWS) { NewsScreen(actions, settings) }
            composable(Dest.PLANNER) { PlannerScreen(actions, planner, settings) }
            composable("place/{field}") { e ->
                PlacePickerScreen(actions, planner, PlaceField.valueOf(e.arguments?.getString("field") ?: "TO"))
            }
            composable("journey/{i}") { e -> JourneyDetailScreen(actions, planner, settings, e.arguments?.getString("i")?.toIntOrNull() ?: 0) }
            composable(Dest.NEARBY) { NearbyScreen(actions, settings) }
            composable("stop/{key}") { e -> StopScreen(actions, settings, Uri.decode(e.arguments?.getString("key") ?: "")) }
            composable("route/{id}?dir={dir}") { e ->
                RouteScreen(actions, settings, Uri.decode(e.arguments?.getString("id") ?: ""), e.arguments?.getString("dir")?.toIntOrNull() ?: -1)
            }
            composable("trip/{id}?stop={stop}&day={day}") { e ->
                TripScreen(
                    actions, settings, Uri.decode(e.arguments?.getString("id") ?: ""),
                    e.arguments?.getString("stop")?.toIntOrNull() ?: -1, e.arguments?.getString("day")?.toIntOrNull() ?: -1,
                )
            }
            composable(Dest.OFFLINE) { OfflineScreen(actions, settings) }
            composable(Dest.SETTINGS) { SettingsScreen(actions, settings) }
            composable(Dest.ABOUT) { AboutScreen(actions) }
            composable(Dest.SEARCH) { SearchScreen(actions) }
            composable(Dest.GAMES) { hu.bkkmenetrend.ui.screens.games.GamesHubScreen(actions) }
            composable(Dest.GAME_RUNNER) { hu.bkkmenetrend.ui.screens.games.RunnerGameScreen(actions) }
            composable(Dest.GAME_QUIZ) { hu.bkkmenetrend.ui.screens.games.QuizGameScreen(actions) }
            composable(Dest.COLLECTION) { hu.bkkmenetrend.ui.screens.games.CollectionScreen(actions, settings) }
            composable(Dest.APPEARANCE) { hu.bkkmenetrend.ui.screens.AppearanceScreen(actions, settings) }
        }
    }
}
