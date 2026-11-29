package com.centsort.app.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.centsort.app.QuickAddActivity
import com.centsort.app.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickAddActivityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<QuickAddActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun str(resId: Int): String = context.getString(resId)

    private fun exists(text: String): Boolean =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun clickText(text: String) {
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    private fun waitFor(text: String, timeout: Long = 8000) {
        composeRule.waitUntil(timeout) { exists(text) }
    }

    private fun enterAmount(vararg digits: String) {
        digits.forEach { digit ->
            clickText(digit)
        }
    }

    @Test
    fun quickAddExpenseFlow() {
        // Wait for the sheet to appear — look for amount display or keypad
        waitFor("0 ₽")

        // Enter amount via keypad: 5, 0, 0
        enterAmount("5", "0", "0")

        // Select first category (should be auto-selected)
        val categories = composeRule.onAllNodesWithText("Продукты")
        val count = categories.fetchSemanticsNodes().size
        if (count > 0) {
            categories[count - 1].performClick()
        }
        composeRule.waitForIdle()

        // Save
        clickText(str(R.string.action_save))

        composeRule.waitForIdle()
    }

    @Test
    fun quickAddIncomeFlow() {
        // Switch to income type by clicking the type chip
        clickText(str(R.string.add_type_expense))

        // Wait for income categories
        waitFor("Зарплата")

        // Enter amount via keypad: 1, 0, 0, 0, 0
        enterAmount("1", "0", "0", "0", "0")

        // Select income category
        val categories = composeRule.onAllNodesWithText("Зарплата")
        val count = categories.fetchSemanticsNodes().size
        if (count > 0) {
            categories[count - 1].performClick()
        }
        composeRule.waitForIdle()

        // Save
        clickText(str(R.string.action_save))

        composeRule.waitForIdle()
    }

    @Test
    fun quickAddCancelFlow() {
        waitFor("0 ₽")

        // Click close button (X icon)
        composeRule.onNodeWithContentDescription(str(R.string.action_cancel)).performClick()
        composeRule.waitForIdle()
    }
}
