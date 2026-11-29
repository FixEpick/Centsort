package com.centsort.app.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.centsort.app.R

@Composable
fun PinEnterScreen(
    onUnlocked: () -> Unit,
    viewModel: PinEnterViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val prefs by viewModel.prefs.collectAsState()
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    LaunchedEffect(Unit) {
        viewModel.unlocked.collect { onUnlocked() }
    }

    val biometricEnabled = prefs?.biometricEnabled == true && prefs?.pinHash != null
    val helper = remember(activity, biometricEnabled) {
        activity?.let {
            BiometricHelper(
                activity = it,
                onSuccess = { viewModel.onBiometricSuccess() },
                onError = { }
            )
        }
    }

    LaunchedEffect(biometricEnabled, helper) {
        if (biometricEnabled && helper?.isAvailable() == true) {
            helper.authenticate()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.pin_enter_title),
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = uiState.input,
            onValueChange = viewModel::onInputChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { viewModel.onSubmit() }),
            placeholder = { Text(stringResource(R.string.pin_input_placeholder)) }
        )

        Button(
            onClick = viewModel::onSubmit,
            enabled = uiState.input.length in 4..6 && !uiState.isVerifying,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        ) {
            Text(stringResource(R.string.pin_unlock_submit))
        }

        uiState.errorRes?.let { res ->
            Text(
                text = stringResource(res),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (biometricEnabled && helper?.isAvailable() == true) {
            Button(
                onClick = { helper.authenticate() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp)
            ) {
                Text(stringResource(R.string.biometric_unlock))
            }
        }
    }
}
