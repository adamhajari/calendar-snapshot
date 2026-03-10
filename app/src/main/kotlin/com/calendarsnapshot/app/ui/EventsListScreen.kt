package com.calendarsnapshot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.calendarsnapshot.app.calendar.CalendarItem
import com.calendarsnapshot.app.data.DetectedEvent

@Composable
fun EventsListScreen(
    events: List<DetectedEvent>,
    editingEvent: DetectedEvent?,
    onStartEdit: (DetectedEvent) -> Unit,
    onFinishEdit: (String, String) -> Unit,
    onCancelEdit: () -> Unit,
    onToggleEvent: (DetectedEvent) -> Unit,
    onDeselectAll: () -> Unit,
    onAddToCalendar: () -> Unit,
    onBack: () -> Unit,
    adding: Boolean,
    addError: String?,
    isSignedIn: Boolean,
    onSignIn: () -> Unit,
    calendarList: List<CalendarItem>,
    selectedCalendarId: String,
    onSelectCalendar: (String) -> Unit,
    calendarListLoading: Boolean,
    calendarListError: String?,
    rawGeminiOutput: String?
) {
    if (editingEvent != null) {
        EditEventDialog(
            event = editingEvent,
            onDismiss = onCancelEdit,
            onSave = onFinishEdit
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Events") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back to home")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Detected events (${events.count { it.selected }} selected)",
                style = MaterialTheme.typography.titleMedium
            )
            if (events.any { it.selected }) {
                OutlinedButton(onClick = onDeselectAll) {
                    Text("Deselect All")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (events.isEmpty()) {
            Text(
                "No events detected. Try a clearer photo or add events manually in Google Calendar.",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(events) { event ->
                    Card(
                        modifier = Modifier.clickable { onStartEdit(event) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (event.selected) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(event.title, style = MaterialTheme.typography.bodyLarge)
                                Row {
                                    Text(
                                        event.toDisplayDate(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.padding(4.dp))
                                    Text(
                                        event.toDisplayTime(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = event.selected,
                                onCheckedChange = { onToggleEvent(event) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (addError != null) Text(addError, color = MaterialTheme.colorScheme.error)
        if (calendarListError != null) Text(calendarListError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (events.isNotEmpty()) {
            if (isSignedIn && (calendarList.isNotEmpty() || calendarListLoading)) {
                val displayList = listOf(CalendarItem("primary", "Primary calendar")) + calendarList
                val selectedSummary = displayList.find { it.id == selectedCalendarId }?.summary ?: selectedCalendarId
                var expanded by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Add to: $selectedSummary")
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        displayList.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.summary) },
                                onClick = {
                                    onSelectCalendar(item.id)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (adding) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(Modifier.padding(8.dp))
                    Text("Adding to calendar…")
                }
            } else if (isSignedIn) {
                Button(
                    onClick = onAddToCalendar,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = events.any { it.selected })
                {
                    Text(if (calendarList.isEmpty() && !calendarListLoading) "Add selected to Google Calendar" else "Add selected to calendar")
                }
            } else {
                Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
                    Text("Sign in to add to Google Calendar")
                }
            }
        }
        if (rawGeminiOutput != null) {
            Spacer(Modifier.height(16.dp))
            var showRaw by remember { mutableStateOf(false) }
            OutlinedButton(onClick = { showRaw = !showRaw }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showRaw) "Hide raw Gemini output" else "Show raw Gemini output (debug)")
            }
            if (showRaw) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(8.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = rawGeminiOutput!!,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
    }
}
