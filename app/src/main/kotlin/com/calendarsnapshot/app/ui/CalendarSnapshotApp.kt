package com.calendarsnapshot.app.ui

import androidx.compose.runtime.Composable
import com.calendarsnapshot.app.data.DetectedEvent

sealed class AppScreen {
    data object Home : AppScreen()
    data class EventsList(val events: List<DetectedEvent>) : AppScreen()
}

@Composable
fun CalendarSnapshotApp(
    viewModel: CalendarSnapshotViewModel
) {
    when (val s = viewModel.currentScreen) {
        is AppScreen.Home -> HomeScreen(
            onTakePhoto = viewModel::requestCapture,
            onChooseFromGallery = viewModel::requestPickImage,
            onAddSingleDay = viewModel::requestSingleDayCapture,
            isSignedIn = viewModel.isSignedIn,
            onSignIn = viewModel::signIn,
            onSignOut = viewModel::signOut,
            addSuccessMessage = viewModel.addSuccessMessage,
            addErrorMessage = viewModel.addErrorMessage,
            processing = viewModel.processing,
            onCancelProcessing = viewModel::cancelProcessing
        )
        is AppScreen.EventsList -> EventsListScreen(
            events = viewModel.events,
            editingEvent = viewModel.editingEvent,
            onStartEdit = viewModel::startEditing,
            onFinishEdit = viewModel::finishEditing,
            onCancelEdit = viewModel::cancelEditing,
            onToggleEvent = viewModel::toggleEvent,
            onDeselectAll = viewModel::deselectAllEvents,
            onAddToCalendar = viewModel::addToCalendar,
            onBack = viewModel::navigateHome,
            adding = viewModel.addingToCalendar,
            addError = viewModel.addErrorMessage,
            isSignedIn = viewModel.isSignedIn,
            onSignIn = viewModel::signIn,
            calendarList = viewModel.calendarList,
            selectedCalendarId = viewModel.selectedCalendarId,
            onSelectCalendar = viewModel::selectCalendar,
            calendarListLoading = viewModel.calendarListLoading,
            calendarListError = viewModel.calendarListError,
            rawGeminiOutput = viewModel.rawGeminiOutput
        )
    }
}
