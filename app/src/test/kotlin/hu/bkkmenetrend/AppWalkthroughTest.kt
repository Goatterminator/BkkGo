package hu.bkkmenetrend

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.github.takahirom.roborazzi.captureRoboImage
import hu.bkkmenetrend.data.ThemeMode
import hu.bkkmenetrend.ui.map.MapSupport
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Végigjárja a fő felhasználói utakat a valódi (APK-ba csomagolt) menetrenddel, és
 * képernyőképeket készít a docs/screenshots mappába. Robolectric alatt nincs hálózat,
 * így ez egyben az offline működés ellenőrzése is.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class AppWalkthroughTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun setUp() { MapSupport.enabled = false }

    private fun shot(name: String) = rule.onRoot().captureRoboImage(java.io.File(System.getProperty("roborazzi.output.dir") ?: "build", "$name.png"))

    private fun waitText(text: String, substring: Boolean = false, timeout: Long = 30_000) =
        rule.waitUntil(timeout) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    private fun text(t: String, substring: Boolean = false): SemanticsNodeInteraction =
        rule.onAllNodesWithText(t, substring = substring).onFirst()

    private fun pickPlace(fieldLabel: String, query: String, result: String) {
        text(fieldLabel).performClick()
        waitText("Megálló vagy cím")
        rule.onNode(hasSetTextAction()).performTextInput(query)
        waitText(result)
        rule.waitForIdle()
        rule.onAllNodes(hasText(result)).onFirst().performClick()
        waitText("Útvonal keresése")
    }

    @Test fun firstUseToPlanningFavoritesAndOffline() {
        // 1) Első indítás
        waitText("Üdv a BKK Menetrendben!")
        shot("01_onboarding")
        text("Tovább").performClick()
        waitText("Jelenlegi adatok", substring = true)
        shot("02_onboarding_offline")
        text("Tovább").performClick()
        waitText("Két engedély a kényelemért")
        shot("03_onboarding_permissions")
        text("Kezdés").performClick()

        // 2) Főoldal
        waitText("Hová utazol?")
        waitText("Menetrend frissítve", substring = true)
        shot("04_home")

        // 3) Útvonaltervezés
        text("Útvonal-\ntervezés").performClick()
        waitText("Útvonal keresése")
        pickPlace("Honnan", "Deák", "Deák Ferenc tér")
        pickPlace("Hová", "Örs vezér", "Örs vezér tere")
        shot("05_planner")
        text("Útvonal keresése").performClick()
        waitText("javaslat", substring = true, timeout = 60_000)
        shot("06_planner_results")
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(", érkezés ", substring = true) and androidx.compose.ui.test.hasClickAction()).onFirst().performClick()
        waitText("Útvonal részletei")
        shot("07_journey_detail")
        rule.onNodeWithContentDescription("Vissza").performClick()
        waitText("Útvonal keresése")
        rule.onNodeWithContentDescription("Mentés kedvenc útvonalként").performClick()
        rule.onNodeWithContentDescription("Vissza").performClick()

        // 4) Megálló és kedvenc
        waitText("Hová utazol?")
        rule.onNodeWithContentDescription("Keresés: megálló vagy járat").performClick()
        waitText("Keress megállót vagy járatot")
        rule.onNode(hasSetTextAction()).performTextInput("Széll Kálmán")
        waitText("Széll Kálmán tér")
        text("Széll Kálmán tér").performClick()
        waitText("Összes")
        shot("08_stop_departures")
        rule.onNodeWithContentDescription("Hozzáadás a kedvencekhez").performClick()
        rule.waitUntil(10_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Eltávolítás a kedvencekből")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("Vissza").performClick()
        rule.onNodeWithContentDescription("Vissza").performClick()

        // 5) Kedvencek fül
        waitText("Hová utazol?")
        text("Kedvencek").performClick()
        waitText("Megállók")
        shot("09_favorites")

        // 5b) Térkép offline, API-kulcs nélkül: menetrend szerinti becsült járművek, egyértelmű jelöléssel
        text("Térkép").performClick()
        waitText("menetrend szerinti becslés", substring = true)
        shot("09b_map_estimated")

        // 6) Hírek (offline: nem mutatunk elavult forgalmi adatot)
        text("Hírek").performClick()
        waitText("Nincs internetkapcsolat")
        shot("10_news_offline")

        // 6b) Játékok
        text("Játék").performClick()
        waitText("Éjszakai járat · 3D")
        shot("17_games_hub")
        text("Éjszakai járat · 3D").performClick()
        waitText("Indulás")
        shot("18_game_runner_start")
        text("Indulás").performClick()
        rule.mainClock.autoAdvance = false
        val field = rule.onNodeWithContentDescription("3D játéktér", substring = true)
        repeat(150) { rule.mainClock.advanceTimeByFrame() }
        field.performTouchInput { click(centerRight) }
        repeat(220) { rule.mainClock.advanceTimeByFrame() }
        shot("18b_game_runner_play")
        rule.mainClock.autoAdvance = true
        rule.onNodeWithContentDescription("Vissza").performClick()
        waitText("Vonalkvíz")
        text("Vonalkvíz").performClick()
        waitText("1. kérdés", substring = true)
        shot("19_game_quiz")
        rule.onNodeWithContentDescription("Vissza").performClick()
        waitText("Megállógyűjtő")
        text("Megállógyűjtő").performClick()
        waitText("Pecsételés itt")
        shot("20_collection")
        rule.onNodeWithContentDescription("Vissza").performClick()

        // 7) Offline csomag
        text("Főoldal").performClick()
        waitText("Hová utazol?")
        shot("10b_home_with_favorites")
        text("Offline").performClick()
        waitText("Offline csomag letöltése")
        shot("11_offline_package")
        rule.onNodeWithContentDescription("Vissza").performClick()

        // 8) Személyre szabás: Beállítások → Megjelenés
        waitText("Hová utazol?")
        rule.onNodeWithContentDescription("Beállítások").performClick()
        waitText("Megjelenés és színek")
        shot("12_settings")
        text("Megjelenés és színek").performClick()
        waitText("Kiemelőszín")
        shot("13_appearance")
        rule.onNodeWithContentDescription("Kiemelőszín: Lila").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Vissza").performClick()
        rule.onNodeWithContentDescription("Vissza").performClick()
        waitText("Hová utazol?")
        rule.waitForIdle()
        shot("14_home_purple_accent")

        // 9) Sötét téma + nagy betűméret
        runBlocking { rule.activity.container.settings.update { it.copy(theme = ThemeMode.DARK, appearance = it.appearance.copy(accent = 0)) } }
        waitText("Hová utazol?")
        rule.waitForIdle()
        shot("15_home_dark")
        RuntimeEnvironment.setFontScale(1.6f)
        rule.activityRule.scenario.recreate()
        waitText("Hová utazol?")
        shot("16_home_dark_large_font")
    }
}
