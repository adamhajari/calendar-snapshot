package com.calendarsnapshot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    onTakePhoto: () -> Unit,
    onChooseFromGallery: () -> Unit,
    onAddSingleDay: () -> Unit,
    isSignedIn: Boolean,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    addSuccessMessage: String?,
    addErrorMessage: String?,
    processing: Boolean = false,
    onCancelProcessing: () -> Unit = {}
) {
    if (processing) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text("Finding events…", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
                OutlinedButton(onClick = onCancelProcessing) {
                    Text("Cancel — back to home")
                }
            }
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Calendar Snapshot",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Take a photo of your wall calendar and add events to Google Calendar",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onTakePhoto,
            modifier = Modifier.size(width = 240.dp, height = 56.dp)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, Modifier.size(24.dp))
            Spacer(Modifier.size(8.dp))
            Text("Take photo")
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onChooseFromGallery,
            modifier = Modifier.size(width = 240.dp, height = 56.dp)
        ) {
            Icon(Icons.Default.Image, contentDescription = null, Modifier.size(24.dp))
            Spacer(Modifier.size(8.dp))
            Text("Choose from gallery")
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onAddSingleDay,
            modifier = Modifier.size(width = 240.dp, height = 56.dp)
        ) {
            Icon(Icons.Default.Event, contentDescription = null, Modifier.size(24.dp))
            Spacer(Modifier.size(8.dp))
            Text("Add single day's events")
        }
        Spacer(Modifier.height(32.dp))
        if (addSuccessMessage != null) {
            Text(
                addSuccessMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }
        if (addErrorMessage != null) {
            Text(
                addErrorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }
        if (isSignedIn) {
            Text("Signed in to Google", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            OutlinedButton(onClick = onSignOut) { Text("Sign out") }
        } else {
            Text("Sign in to add events to Google Calendar", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onSignIn) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("Sign in with Google")
            }
        }
    }
}
