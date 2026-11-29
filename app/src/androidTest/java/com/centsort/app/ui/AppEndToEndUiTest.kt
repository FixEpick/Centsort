package com.centsort.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.centsort.app.MainActivity
import com.centsort.app.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppEndToEndUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun str(resId: Int): String = context.getString(resId)

    private fun exists(text: String): Boolean =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsDesc(desc: String): Boolean {
        val merged = composeRule.onAllNodesWithContentDescription(desc)
            .fetchSemanticsNodes().isNotEmpty()
        if (merged) return true
        return composeRule.onAllNodesWithContentDescription(desc, useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun clickText(text: String) {
        composeRule.onNodeWithText(text).performClick()
        composeRule.waitForIdle()
    }

    private fun clickDesc(desc: String) {
        try {
            composeRule.onNodeWithContentDescription(desc).performClick()
        } catch (e: AssertionError) {
            composeRule.onNodeWithContentDescription(desc, useUnmergedTree = true).performClick()
        }
        composeRule.waitForIdle()
    }

    private fun clickTab(tabName: String) {
        val nodes = composeRule.onAllNodesWithText(tabName)
        val count = nodes.fetchSemanticsNodes().size
        if (count > 0) {
            nodes[count - 1].performClick()
            composeRule.waitForIdle()
        }
    }

    private fun waitFor(text: String, timeout: Long = 8000) {
        composeRule.waitUntil(timeout) { exists(text) }
    }

    private fun waitForDesc(desc: String, timeout: Long = 8000) {
        composeRule.waitUntil(timeout) { existsDesc(desc) }
    }

    @Test
    fun endToEndUserFlow() {
        handleOnboarding()
        createSavingsAccount()
        createTransfer()
        addExpenseAndIncome()
        navigateAllTabs()
    }

    @Test
    fun privacyPolicyOpensLocally() {
        handleOnboarding()
        clickTab(str(R.string.tab_settings))
        waitFor(str(R.string.settings_data_section))

        // "О приложении" row is deep in the LazyColumn — swipe until it is composed
        val detailsText = str(R.string.about_details)
        var attempts = 0
        while (!exists(detailsText) && attempts < 12) {
            composeRule.onNode(hasScrollAction())
                .performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            attempts++
        }
        composeRule.onNodeWithText(detailsText).performClick()
        composeRule.waitForIdle()

        waitForDesc(str(R.string.action_back))
        waitFor(str(R.string.about_privacy_policy))

        clickText(str(R.string.about_privacy_policy))
        waitFor(str(R.string.action_close))

        // Policy body is rendered inside the dialog (SQLCipher appears in both locales)
        composeRule.waitUntil(5000) {
            composeRule.onAllNodesWithText("SQLCipher", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        clickText(str(R.string.action_close))
        composeRule.waitForIdle()
    }

    @Test
    fun addTransactionFormResetsOnReopen() {
        handleOnboarding()

        clickDesc(str(R.string.cd_fab_add))
        waitFor(str(R.string.add_amount_label))

        val amountField = composeRule.onAllNodes(hasSetTextAction())[0]
        val editableBefore = amountField.fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.EditableText)?.text
        assertEquals("", editableBefore)

        amountField.performTextInput("777")
        composeRule.waitForIdle()

        clickText(str(R.string.action_cancel))
        waitForDesc(str(R.string.cd_fab_add))

        clickDesc(str(R.string.cd_fab_add))
        waitFor(str(R.string.add_amount_label))

        val editableAfter = composeRule.onAllNodes(hasSetTextAction())[0]
            .fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.EditableText)?.text
        assertEquals("", editableAfter)
    }

    // ── 1. Onboarding ────────────────────────────────────────────────

    private fun handleOnboarding() {
        // Wait for either onboarding skip button or home FAB to appear
        composeRule.waitUntil(15000) {
            exists(str(R.string.onboarding_skip)) || existsDesc(str(R.string.cd_fab_add))
        }
        val skip = str(R.string.onboarding_skip)
        if (exists(skip)) {
            clickText(skip)
            waitForDesc(str(R.string.cd_fab_add))
            return
        }
        val next = str(R.string.onboarding_next)
        val start = str(R.string.onboarding_start)
        repeat(4) {
            if (exists(start)) {
                clickText(start)
                waitForDesc(str(R.string.cd_fab_add))
                return
            }
            if (exists(next)) {
                clickText(next)
            }
        }
    }

    // ── 2. Create account + transfer ─────────────────────────────────

    private fun createSavingsAccount() {
        clickTab(str(R.string.tab_settings))
        waitFor(str(R.string.settings_accounts_title))

        val accountsTitle = str(R.string.settings_accounts_title)
        composeRule.onNode(hasText(accountsTitle) and hasClickAction())
            .performClick()
        composeRule.waitForIdle()

        // Wait for Accounts screen back button to confirm navigation
        waitForDesc(str(R.string.action_back))

        waitForDesc(str(R.string.accounts_add))
        clickDesc(str(R.string.accounts_add))

        waitFor(str(R.string.action_save))

        val textFields = composeRule.onAllNodes(hasSetTextAction())
        textFields[0].performTextInput("Накопительный")
        composeRule.waitForIdle()

        val savingsLabel = str(R.string.accounts_type_savings)
        clickText(savingsLabel)

        clickText(str(R.string.action_save))

        composeRule.waitUntil(8000) { exists("Накопительный") }

        // Go back to Settings via back button, then to Home via bottom nav
        clickDesc(str(R.string.action_back))
        waitFor(str(R.string.settings_accounts_title))
        clickTab(str(R.string.tab_home))
        waitForDesc(str(R.string.cd_fab_add))
    }

    private fun createTransfer() {
        clickDesc(str(R.string.cd_fab_add))
        waitFor(str(R.string.transfer_button))
        clickText(str(R.string.transfer_button))

        waitFor(str(R.string.transfer_save))

        val textFields = composeRule.onAllNodes(hasSetTextAction())
        textFields[0].performTextInput("2000")
        composeRule.waitForIdle()

        clickText(str(R.string.transfer_save))

        waitForDesc(str(R.string.cd_fab_add))

        composeRule.waitUntil(8000) { exists("Накопительный") }
    }

    // ── 3. Expense + Income ──────────────────────────────────────────

    private fun addExpenseAndIncome() {
        addTransaction(isIncome = false, amount = "500", categoryName = "Продукты")
        addTransaction(isIncome = true, amount = "10000", categoryName = "Зарплата")
    }

    private fun addTransaction(isIncome: Boolean, amount: String, categoryName: String) {
        clickDesc(str(R.string.cd_fab_add))
        waitFor(str(R.string.add_amount_label))

        if (isIncome) {
            clickText(str(R.string.add_type_income))
        }

        val textFields = composeRule.onAllNodes(hasSetTextAction())
        textFields[0].performTextInput(amount)
        composeRule.waitForIdle()

        waitFor(categoryName)
        // Category name may appear in budget strip, transaction list, and bottom sheet.
        // The bottom sheet category card is the last node in semantics order.
        val categoryNodes = composeRule.onAllNodesWithText(categoryName)
        val count = categoryNodes.fetchSemanticsNodes().size
        if (count > 0) {
            categoryNodes[count - 1].performClick()
        }
        composeRule.waitForIdle()

        clickText(str(R.string.action_save))

        waitForDesc(str(R.string.cd_fab_add))
    }

    // ── 4. Tab navigation ────────────────────────────────────────────

    private fun navigateAllTabs() {
        clickTab(str(R.string.tab_statistics))
        composeRule.waitForIdle()

        clickTab(str(R.string.tab_categories))
        composeRule.waitForIdle()

        clickTab(str(R.string.tab_settings))
        composeRule.waitForIdle()

        clickTab(str(R.string.tab_home))
        composeRule.waitForIdle()
    }
}
