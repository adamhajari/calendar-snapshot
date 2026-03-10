package com.calendarsnapshot.app.calendar

import android.content.Context
import android.content.SharedPreferences
import com.calendarsnapshot.app.data.DetectedEvent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.calendar.Calendar
import com.google.api.services.calendar.model.Event
import com.google.api.services.calendar.model.EventDateTime
import com.google.api.client.util.DateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.TimeZone

private const val SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
private const val SCOPE_CALENDAR_READONLY = "https://www.googleapis.com/auth/calendar.readonly"
private val SCOPES = listOf(SCOPE_CALENDAR_EVENTS, SCOPE_CALENDAR_READONLY)

private const val PREFS_CALENDAR = "calendar_snapshot_calendar"
private const val KEY_SELECTED_CALENDAR_ID = "selected_calendar_id"

data class CalendarItem(val id: String, val summary: String)

/** Lightweight representation of an existing calendar event for duplicate checking. */
data class ExistingEventFingerprint(
    val summaryNorm: String,
    val startDateStr: String,
    val isAllDay: Boolean,
    val startTimeStr: String? = null
)

class GoogleCalendarHelper(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_CALENDAR, Context.MODE_PRIVATE)

    fun hasSignedInAccount(): Boolean {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        return account != null
    }

    fun getLastSignedInAccount() = GoogleSignIn.getLastSignedInAccount(context)

    fun getSignInOptions(): GoogleSignInOptions {
        return GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
            .requestScopes(
                com.google.android.gms.common.api.Scope(SCOPE_CALENDAR_EVENTS),
                com.google.android.gms.common.api.Scope(SCOPE_CALENDAR_READONLY)
            )
            .build()
    }

    fun getSelectedCalendarId(): String =
        prefs.getString(KEY_SELECTED_CALENDAR_ID, "primary") ?: "primary"

    fun setSelectedCalendarId(calendarId: String) {
        prefs.edit().putString(KEY_SELECTED_CALENDAR_ID, calendarId).apply()
    }

    private suspend fun getCalendarService(): Calendar? = withContext(Dispatchers.IO) {
        val account = GoogleSignIn.getLastSignedInAccount(context) ?: return@withContext null
        val credential = GoogleAccountCredential.usingOAuth2(context, SCOPES)
        credential.selectedAccount = account.account
        val transport = NetHttpTransport()
        val jsonFactory = GsonFactory.getDefaultInstance()
        Calendar.Builder(transport, jsonFactory, credential)
            .setApplicationName("Calendar Snapshot")
            .build()
    }

    suspend fun getExistingEvents(calendarId: String, timeMinMillis: Long, timeMaxMillis: Long): Result<List<ExistingEventFingerprint>> = withContext(Dispatchers.IO) {
        try {
            val service = getCalendarService()
                ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
            val timeMin = DateTime(Date(timeMinMillis), TimeZone.getDefault())
            val timeMax = DateTime(Date(timeMaxMillis), TimeZone.getDefault())
            val listRequest = service.events().list(calendarId)
                .setTimeMin(timeMin)
                .setTimeMax(timeMax)
                .setSingleEvents(true)
                .setOrderBy("startTime")
                .setMaxResults(500)
            val eventsResponse = listRequest.execute()
            val defaultTz = TimeZone.getDefault()
            val items = eventsResponse.items.orEmpty().mapNotNull { event ->
                val summary = event.summary?.trim() ?: return@mapNotNull null
                val start = event.start ?: return@mapNotNull null
                val (dateStr, isAllDay, timeStr) = when {
                    start.date != null -> {
                        val dateOnly = start.date
                        val utcCal = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = dateOnly.value }
                        val dateStr = "%04d-%02d-%02d".format(utcCal.get(java.util.Calendar.YEAR), utcCal.get(java.util.Calendar.MONTH) + 1, utcCal.get(java.util.Calendar.DAY_OF_MONTH))
                        Triple(dateStr, true, null as String?)
                    }
                    start.dateTime != null -> {
                        val dt = start.dateTime
                        val millis = dt.value
                        val cal = java.util.Calendar.getInstance(defaultTz).apply { timeInMillis = millis }
                        val dateStr = "%04d-%02d-%02d".format(cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
                        val timeStr = "%02d:%02d".format(cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
                        Triple(dateStr, false, timeStr)
                    }
                    else -> return@mapNotNull null
                }
                ExistingEventFingerprint(
                    summaryNorm = summary.lowercase().replace(Regex("\\s+"), " ").trim(),
                    startDateStr = dateStr,
                    isAllDay = isAllDay,
                    startTimeStr = timeStr
                )
            }
            Result.success(items)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun getCalendarList(): Result<List<CalendarItem>> = withContext(Dispatchers.IO) {
        try {
            val service = getCalendarService()
                ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
            val list = service.calendarList().list().execute()
            val items = list.items?.map { CalendarItem(it.id, it.summary ?: it.id) } ?: emptyList()
            Result.success(items)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun addEvents(calendarId: String, events: List<DetectedEvent>): Result<Int> = withContext(Dispatchers.IO) {
        val calendarService = getCalendarService()
            ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
        var added = 0
        for (e in events) {
            if (!e.selected) continue
            try {
                val tzShiftMinutes = TimeZone.getDefault().rawOffset / 60000
                val event = Event().apply {
                    summary = e.title
                    if (e.isAllDay) {
                        // All-day: use "date" (date-only). API end date is exclusive = first day after the last day at 00:00.
                        val endCal = (e.endDate ?: e.date).clone() as java.util.Calendar
                        endCal.add(java.util.Calendar.DAY_OF_MONTH, 1)
                        endCal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                        endCal.set(java.util.Calendar.MINUTE, 0)
                        endCal.set(java.util.Calendar.SECOND, 0)
                        endCal.set(java.util.Calendar.MILLISECOND, 0)
                        start = EventDateTime().apply {
                            date = DateTime(true, e.date.timeInMillis, tzShiftMinutes)
                        }
                        end = EventDateTime().apply {
                            date = DateTime(true, endCal.timeInMillis, tzShiftMinutes)
                        }
                    } else {
                        val endMillis = e.endDate?.timeInMillis ?: (e.date.timeInMillis + 3600_000)
                        start = EventDateTime().apply {
                            dateTime = DateTime(Date(e.date.timeInMillis), TimeZone.getDefault())
                        }
                        end = EventDateTime().apply {
                            dateTime = DateTime(Date(endMillis), TimeZone.getDefault())
                        }
                    }
                }
                calendarService.events().insert(calendarId, event).execute()
                added++
            } catch (t: Throwable) {
                return@withContext Result.failure(t)
            }
        }
        Result.success(added)
    }
}
