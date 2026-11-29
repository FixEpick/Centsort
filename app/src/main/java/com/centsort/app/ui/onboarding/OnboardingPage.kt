package com.centsort.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.vector.ImageVector
import com.centsort.app.R

data class OnboardingPage(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val icon: ImageVector
)

val onboardingPages = listOf(
    OnboardingPage(
        titleRes = R.string.onboarding_privacy_title,
        bodyRes = R.string.onboarding_privacy_body,
        icon = Icons.Filled.Lock
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_categories_title,
        bodyRes = R.string.onboarding_categories_body,
        icon = Icons.Filled.List
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_backup_title,
        bodyRes = R.string.onboarding_backup_body,
        icon = Icons.Filled.DateRange
    )
)
