package com.centsort.app.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.centsort.app.R
import com.centsort.app.ui.home.PendingDeleteBus
import kotlinx.coroutines.delay

@Composable
fun PendingDeleteBar(
    deadlineMillis: Long,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deletedText = stringResource(R.string.snackbar_deleted)
    val undoText = stringResource(R.string.action_undo)
    var progress by remember(deadlineMillis) { mutableStateOf(1f) }
    var secondsLeft by remember(deadlineMillis) { mutableStateOf(5) }

    LaunchedEffect(deadlineMillis) {
        while (true) {
            val remainingMs = deadlineMillis - System.currentTimeMillis()
            if (remainingMs <= 0) break
            progress = remainingMs.toFloat() / PendingDeleteBus.DELETE_MILLIS
            secondsLeft = ((remainingMs + 999) / 1000).toInt().coerceIn(1, 5)
            delay(50)
        }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(32.dp)
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.inversePrimary,
                    trackColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.25f)
                )
                Text(
                    text = secondsLeft.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
            Text(
                text = deletedText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onUndo) {
                Text(
                    text = undoText,
                    color = MaterialTheme.colorScheme.inversePrimary
                )
            }
        }
    }
}
