package com.oficial.gemini

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.oficial.gemini.home.HomeDeviceSummary
import com.oficial.gemini.home.HomeReadOnlyDeviceCard
import org.junit.Rule
import org.junit.Test

class HomeInventoryCardUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unimplementedDeviceIsVisibleButHasNoPowerButtons() {
        compose.setContent {
            MaterialTheme {
                HomeReadOnlyDeviceCard(HomeDeviceSummary("test", "TV de prueba", "Televisión", "En línea"))
            }
        }
        compose.onNodeWithText("TV de prueba").assertIsDisplayed()
        compose.onNodeWithText("Televisión · En línea").assertIsDisplayed()
        compose.onNodeWithText("Encender").assertDoesNotExist()
        compose.onNodeWithText("Apagar").assertDoesNotExist()
    }
}
