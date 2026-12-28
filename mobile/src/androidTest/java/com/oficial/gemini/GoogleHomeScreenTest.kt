package com.oficial.gemini

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import com.oficial.gemini.home.GoogleHomeActivity
import org.junit.Rule
import org.junit.Test

/** Does not grant permissions, pick an account or send commands to physical devices. */
class GoogleHomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<GoogleHomeActivity>()

    @Test fun homeScreenLoadsWithoutRequestingConsentAutomatically() {
        compose.onNodeWithText("Google Home").assertIsDisplayed()
        compose.onNodeWithText("Conectar Google Home").assertIsEnabled()
        compose.onNodeWithText("Actualizar").assertIsEnabled()
    }

    @Test fun screenCanBeRecreatedWithoutLosingPermissionLauncherRegistration() {
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Conectar Google Home").assertIsEnabled()
    }

    @Test fun authorizedNonLightCategoriesAreActuallyVisibleOnScreen() {
        val expected = InstrumentationRegistry.getArguments().getString("expectedHomeCategories")
            ?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        assumeTrue("Provide categories for the authorized test home", expected.isNotEmpty())
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Google Home comparte", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        expected.forEach { category ->
            compose.onNode(hasScrollToIndexAction())
                .performScrollToNode(hasText("$category ·", substring = true))
            compose.onNodeWithText("$category ·", substring = true).assertIsDisplayed()
        }
    }
}
