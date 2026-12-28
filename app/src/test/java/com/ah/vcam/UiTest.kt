package com.ah.vcam

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun dashboardOpensAndNavigatesToCameraStatus() {
        compose.onNodeWithText("Welcome").assertIsDisplayed()
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNodeWithText("Virtual Camera").performClick()
        compose.onNodeWithText("Engine status").assertIsDisplayed()
    }
}
