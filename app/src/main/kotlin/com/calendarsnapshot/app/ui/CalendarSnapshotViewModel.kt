package com.calendarsnapshot.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.calendarsnapshot.app.BuildConfig
import com.calendarsnapshot.app.calendar.CalendarItem
import com.calendarsnapshot.app.calendar.ExistingEventFingerprint
import com.calendarsnapshot.app.calendar.GoogleCalendarHelper
import com.calendarsnapshot.app.data.DetectedEvent
import com.calendarsnapshot.app.ocr.OcrProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CalendarSnapshotViewModel(
    private val context: Context,
    private val ocrProcessor: OcrProcessor = OcrProcessor(BuildConfig.GEMINI_API_KEY),
    private val calendarHelper: GoogleCalendarHelper = GoogleCalendarHelper(context)
) {
    var currentScreen: AppScreen by mutableStateOf(AppScreen.Home)
        private set
    val events = mutableStateListOf<DetectedEvent>()
    var processing by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var addingToCalendar by mutableStateOf(false)
        private set
    var addErrorMessage by mutableStateOf<String?>(null)
        private set
    var addSuccessMessage by mutableStateOf<String?>(null)
        private set
    var editingEvent by mutableStateOf<DetectedEvent?>(null)
        private set
    var calendarList by mutableStateOf<List<CalendarItem>>(emptyList())
        private set
    var calendarListLoading by mutableStateOf(false)
        private set
    var calendarListError by mutableStateOf<String?>(null)
        private set
    var selectedCalendarId by mutableStateOf(calendarHelper.getSelectedCalendarId())
        private set
    /** Raw text from Gemini (for debugging date/parsing issues). */
    var rawGeminiOutput by mutableStateOf<String?>(null)
        private set

    val isSignedIn: Boolean
        get() = calendarHelper.hasSignedInAccount()

    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var currentProcessingJob: Job? = null

    var onRequestCapture: (() -> Unit)? = null
    var onRequestPickImage: (() -> Unit)? = null
    var onSignInRequest: (() -> Unit)? = null

    /** When true, next onImageSelected will process as single-day (current month/year) and go to EventsList. */
    var singleDayCapturePending by mutableStateOf(false)
        private set

    fun requestCapture() {
        singleDayCapturePending = false
        onRequestCapture?.invoke()
    }

    fun requestSingleDayCapture() {
        addErrorMessage = null
        singleDayCapturePending = true
        onRequestCapture?.invoke()
    }

    fun requestPickImage() {
        onRequestPickImage?.invoke()
    }

    /** Cancel current "Finding events" and return to home. */
    fun cancelProcessing() {
        currentProcessingJob?.cancel()
        currentProcessingJob = null
        processing = false
        navigateHome()
    }

    fun onImageSelected(uri: Uri?) {
        Log.d("CalendarSnapshot", "Image selected: $uri, singleDayCapturePending: $singleDayCapturePending")
        if (uri == null) {
            singleDayCapturePending = false
            return
        }
        addSuccessMessage = null
        addErrorMessage = null
        rawGeminiOutput = null
        if (singleDayCapturePending) {
            singleDayCapturePending = false
            processImageForSingleDay(uri)
        } else {
            processImage(uri)
        }
    }

    fun processImage(uri: Uri) {
        processImageInternal(uri, singleDayYearMonth = null)
    }

    /** Process a photo of a single calendar cell; uses current month/year and goes straight to EventsList. */
    fun processImageForSingleDay(uri: Uri) {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month1Based = cal.get(Calendar.MONTH) + 1
        processImageInternal(uri, singleDayYearMonth = Pair(year, month1Based))
    }

    /** Max bitmap dimension (longest side) for full calendar; smaller = faster upload & API. */
    private val maxImageDimensionFull = 1280
    /** Max bitmap dimension for single-day cell; smaller image = faster. */
    private val maxImageDimensionSingleDay = 640

    private fun processImageInternal(uri: Uri, singleDayYearMonth: Pair<Int, Int>?) {
        val job = scope.launch {
            try {
                processing = true
                errorMessage = null
                rawGeminiOutput = null
                val maxDim = if (singleDayYearMonth != null) maxImageDimensionSingleDay else maxImageDimensionFull
                val bitmap = withContext(Dispatchers.IO) {
                    decodeAndDownscale(uri, maxDim)
                }
                if (!isActive) return@launch
                if (bitmap == null) {
                    val msg = "Could not load image"
                    errorMessage = msg
                    addErrorMessage = msg
                    return@launch
                }
                val textResult = ocrProcessor.process(bitmap, singleDayYearMonth)
                if (!isActive) return@launch
                val text = textResult.getOrNull()
                if (text != null) {
                    rawGeminiOutput = text
                    Log.d("CalendarSnapshot", "Gemini raw output:\n$text")
                    val parsed = parseGeminiOutput(text)
                    val deduped = dedupeNearMatches(parsed)
                    val filtered = if (singleDayYearMonth != null) deduped else filterOutExistingEvents(deduped)
                    if (!isActive) return@launch
                    events.clear()
                    events.addAll(filtered)
                    currentScreen = AppScreen.EventsList(events.toList())
                    if (calendarHelper.hasSignedInAccount()) loadCalendarList()
                } else {
                    rawGeminiOutput = null
                    val msg = textResult.exceptionOrNull()?.message ?: "OCR failed"
                    errorMessage = msg
                    addErrorMessage = msg
                }
            } finally {
                currentProcessingJob = null
                processing = false
            }
        }
        currentProcessingJob = job
    }

    /**
     * Decodes image from [uri] and downscales so the longest side is at most [maxDimension].
     * Returns null if decode fails. Uses a fallback full decode when stream doesn't report bounds (e.g. gallery URIs).
     */
    private fun decodeAndDownscale(uri: Uri, maxDimension: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val w = opts.outWidth
        val h = opts.outHeight
        val bitmap = if (w > 0 && h > 0) {
            var inSampleSize = 1
            if (w > maxDimension || h > maxDimension) {
                val halfW = w / 2
                val halfH = h / 2
                while (halfW / inSampleSize >= maxDimension || halfH / inSampleSize >= maxDimension) {
                    inSampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        } else {
            // Gallery/content URIs often don't report bounds from stream; decode fully then scale
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } ?: return null
        val maxCurrent = maxOf(bitmap.width, bitmap.height)
        return if (maxCurrent > maxDimension) {
            val scale = maxDimension.toFloat() / maxCurrent
            val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        } else {
            bitmap
        }
    }

    /** Removes near-duplicate events that have the same start date and time (or both all-day) and similar titles. */
    private fun dedupeNearMatches(parsed: List<DetectedEvent>): List<DetectedEvent> {
        if (parsed.isEmpty()) return parsed
        val kept = mutableListOf<DetectedEvent>()
        for (candidate in parsed) {
            val candidateKey = eventTimeKey(candidate)
            val candidateTitleNorm = normalizeTitle(candidate.title)
            val isDuplicate = kept.any { keptEvent ->
                eventTimeKey(keptEvent) == candidateKey && titlesNearMatch(candidateTitleNorm, normalizeTitle(keptEvent.title))
            }
            if (!isDuplicate) kept.add(candidate)
        }
        return kept
    }

    private fun eventTimeKey(e: DetectedEvent): String {
        val dateStr = "%04d-%02d-%02d".format(e.date.get(Calendar.YEAR), e.date.get(Calendar.MONTH) + 1, e.date.get(Calendar.DAY_OF_MONTH))
        val timeStr = if (e.isAllDay) "all-day" else "%02d:%02d".format(e.date.get(Calendar.HOUR_OF_DAY), e.date.get(Calendar.MINUTE))
        val endStr = e.endDate?.let { "%04d-%02d-%02d".format(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) } ?: ""
        return "$dateStr|$timeStr|$endStr"
    }

    private fun normalizeTitle(title: String): String =
        title.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun titlesNearMatch(a: String, b: String): Boolean {
        if (a == b) return true
        if (a in b || b in a) return true
        val wordsA = a.split(" ").filter { it.isNotBlank() }
        val wordsB = b.split(" ").filter { it.isNotBlank() }
        if (wordsA.isEmpty() || wordsB.isEmpty()) return a == b
        if (wordsA.all { it in b } || wordsB.all { it in a }) return true
        return levenshteinSimilarity(a, b) >= 0.85
    }

    private fun levenshteinSimilarity(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a, b)
        return 1.0 - dist.toDouble() / maxLen
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[m][n]
    }

    private suspend fun filterOutExistingEvents(parsed: List<DetectedEvent>): List<DetectedEvent> {
        if (parsed.isEmpty() || !calendarHelper.hasSignedInAccount()) return parsed
        val calendarId = calendarHelper.getSelectedCalendarId()
        val timeMin = parsed.minOfOrNull { it.date.timeInMillis } ?: return parsed
        val timeMax = parsed.maxOfOrNull { (it.endDate ?: it.date).timeInMillis } ?: return parsed
        val padding = 7 * 86400_000L
        val existingResult = withContext(Dispatchers.IO) {
            calendarHelper.getExistingEvents(calendarId, timeMin - padding, timeMax + padding)
        }
        val existing = existingResult.getOrNull() ?: return parsed
        return parsed.filter { det ->
            val titleNorm = normalizeTitle(det.title)
            val startDateStr = "%04d-%02d-%02d".format(
                det.date.get(Calendar.YEAR),
                det.date.get(Calendar.MONTH) + 1,
                det.date.get(Calendar.DAY_OF_MONTH)
            )
            val startTimeStr = if (det.isAllDay) null else "%02d:%02d".format(det.date.get(Calendar.HOUR_OF_DAY), det.date.get(Calendar.MINUTE))
            val matches = existing.any { ex ->
                ex.startDateStr == startDateStr &&
                    (ex.isAllDay && det.isAllDay ||
                        (!ex.isAllDay && !det.isAllDay && ex.startTimeStr == startTimeStr) ||
                        (ex.isAllDay != det.isAllDay)) &&
                    titlesNearMatch(titleNorm, ex.summaryNorm)
            }
            !matches
        }
    }

    private fun parseGeminiOutput(text: String): List<DetectedEvent> {
        val events = mutableListOf<DetectedEvent>()
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        for (line in lines) {
            // Strip leading "1. " or "1) " etc. that Gemini sometimes adds
            val cleaned = line.replaceFirst(Regex("^\\d+[.)]\\s*"), "")
            val parts = cleaned.split(',').map { it.trim() }
            val added = when {
                parts.size == 3 -> {
                    parseSingleDay(parts[0], parts[1], parts[2], line)?.let { events.add(it); true } ?: false
                }
                parts.size == 4 -> {
                    parseMultiDay(parts[0], parts[1], parts[2], parts[3], line)?.let { events.add(it); true } ?: false
                }
                parts.size >= 5 -> {
                    // Title may contain commas: last 2 = date, time (single) or last 3 = start, end, time (multi)
                    val timeStr = parts.last()
                    val couldBeAllDay = timeStr.equals("all-day", ignoreCase = true)
                    val couldBeTime = Regex("^\\d{1,2}:\\d{2}$").matches(timeStr)
                    if (parts.size >= 6 && (couldBeAllDay || couldBeTime)) {
                        val title = parts.dropLast(3).joinToString(", ").trim()
                        parseMultiDay(title, parts[parts.size - 3], parts[parts.size - 2], parts[parts.size - 1], line)?.let { events.add(it); true } ?: false
                    } else if (parts.size >= 5 && (couldBeAllDay || couldBeTime)) {
                        val title = parts.dropLast(2).joinToString(", ").trim()
                        parseSingleDay(title, parts[parts.size - 2], parts[parts.size - 1], line)?.let { events.add(it); true } ?: false
                    } else false
                }
                else -> false
            }
            if (!added && parts.isNotEmpty()) {
                Log.d("CalendarSnapshot", "Parse skipped line (${parts.size} parts): $line")
            }
        }
        Log.d("CalendarSnapshot", "Parsed ${events.size} events from ${lines.size} non-empty lines")
        return events
    }

    /** Tries common date formats; returns null if none match. */
    private fun parseDate(dateStr: String): java.util.Date? {
        val formats = arrayOf(
            "yyyy-MM-dd",
            "yyyy-M-d",
            "yyyy-M-dd",
            "yyyy-MM-d"
        )
        for (pattern in formats) {
            try {
                SimpleDateFormat(pattern, Locale.US).parse(dateStr)?.let { return it }
            } catch (_: Exception) { }
        }
        return null
    }

    /** Tries "yyyy-MM-dd HH:mm" and "yyyy-M-d H:mm" etc. */
    private fun parseDateTime(dateStr: String, timeStr: String): java.util.Date? {
        val combined = "$dateStr $timeStr"
        val formats = arrayOf(
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd H:mm",
            "yyyy-M-d HH:mm",
            "yyyy-M-d H:mm"
        )
        for (pattern in formats) {
            try {
                SimpleDateFormat(pattern, Locale.US).parse(combined)?.let { return it }
            } catch (_: Exception) { }
        }
        return null
    }

    private fun parseSingleDay(title: String, dateStr: String, timeStr: String, rawText: String): DetectedEvent? {
        val isAllDay = timeStr.equals("all-day", ignoreCase = true)
        val date = Calendar.getInstance()
        return try {
            if (isAllDay) {
                val parsed = parseDate(dateStr) ?: return null
                date.time = parsed
                date.set(Calendar.HOUR_OF_DAY, 0)
                date.set(Calendar.MINUTE, 0)
                date.set(Calendar.SECOND, 0)
            } else {
                val parsed = parseDateTime(dateStr, timeStr) ?: return null
                date.time = parsed
            }
            DetectedEvent(title = title, date = date, isAllDay = isAllDay, rawText = rawText)
        } catch (e: Exception) {
            null
        }
    }

    private fun parseMultiDay(title: String, startStr: String, endStr: String, timeStr: String, rawText: String): DetectedEvent? {
        val isAllDay = timeStr.equals("all-day", ignoreCase = true)
        val startParsed = parseDate(startStr) ?: return null
        val endParsed = parseDate(endStr) ?: return null
        return try {
            val startDate = Calendar.getInstance().apply { time = startParsed }
            startDate.set(Calendar.HOUR_OF_DAY, if (isAllDay) 0 else 9)
            startDate.set(Calendar.MINUTE, if (isAllDay) 0 else 0)
            startDate.set(Calendar.SECOND, 0)
            val endDate = Calendar.getInstance().apply { time = endParsed }
            endDate.set(Calendar.HOUR_OF_DAY, if (isAllDay) 23 else 18)
            endDate.set(Calendar.MINUTE, if (isAllDay) 59 else 0)
            endDate.set(Calendar.SECOND, 59)
            DetectedEvent(title = title, date = startDate, endDate = endDate, isAllDay = isAllDay, rawText = rawText)
        } catch (e: Exception) {
            null
        }
    }

    fun navigateHome(clearAddMessages: Boolean = true) {
        currentScreen = AppScreen.Home
        events.clear()
        rawGeminiOutput = null
        errorMessage = null
        if (clearAddMessages) {
            addErrorMessage = null
            addSuccessMessage = null
        }
    }

    fun startEditing(event: DetectedEvent) {
        editingEvent = event
    }

    fun finishEditing(title: String, time: String) {
        val event = editingEvent ?: return
        val newDate = event.date.clone() as Calendar
        val isAllDay = time.equals("all-day", ignoreCase = true)
        if (isAllDay) {
            newDate.set(Calendar.HOUR_OF_DAY, 0)
            newDate.set(Calendar.MINUTE, 0)
        } else {
            try {
                val sdf = SimpleDateFormat("HH:mm", Locale.US)
                val parsedTime = sdf.parse(time)
                if (parsedTime != null) {
                    val cal = Calendar.getInstance()
                    cal.time = parsedTime
                    newDate.set(Calendar.HOUR_OF_DAY, cal.get(Calendar.HOUR_OF_DAY))
                    newDate.set(Calendar.MINUTE, cal.get(Calendar.MINUTE))
                }
            } catch (e: Exception) {
                // Keep original time if parse fails
            }
        }
        val updatedEvent = event.copy(title = title, date = newDate, isAllDay = isAllDay)
        val i = events.indexOfFirst { it.id == event.id }
        if (i != -1) {
            events[i] = updatedEvent
        }
        editingEvent = null
    }

    fun cancelEditing() {
        editingEvent = null
    }

    fun toggleEvent(event: DetectedEvent) {
        val i = events.indexOfFirst { it.id == event.id }
        if (i >= 0) {
            events[i] = event.copy(selected = !event.selected)
        }
    }

    fun deselectAllEvents() {
        for (i in events.indices) {
            events[i] = events[i].copy(selected = false)
        }
    }

    fun loadCalendarList() {
        scope.launch {
            calendarListLoading = true
            calendarListError = null
            calendarHelper.getCalendarList()
                .onSuccess { list ->
                    calendarList = list
                    calendarListLoading = false
                }
                .onFailure {
                    calendarListError = it.message ?: "Could not load calendars"
                    calendarListLoading = false
                }
        }
    }

    fun selectCalendar(calendarId: String) {
        calendarHelper.setSelectedCalendarId(calendarId)
        selectedCalendarId = calendarId
    }

    fun addToCalendar() {
        if (!calendarHelper.hasSignedInAccount()) {
            signIn()
            return
        }
        scope.launch {
            addingToCalendar = true
            addErrorMessage = null
            addSuccessMessage = null
            val calendarId = selectedCalendarId
            calendarHelper.addEvents(calendarId, events.toList())
                .onSuccess { count ->
                    addingToCalendar = false
                    addSuccessMessage = if (count == 1) "1 event added to your calendar." else "$count events added to your calendar."
                    navigateHome(clearAddMessages = false)
                }
                .onFailure {
                    addErrorMessage = it.message?.let { msg -> "Could not add events: $msg" } ?: "Could not add events. Please try again."
                    addingToCalendar = false
                }
        }
    }

    fun signIn() {
        onSignInRequest?.invoke()
    }

    fun signOut() {
        onSignInRequest?.invoke()
    }

    fun onSignInResult(success: Boolean, errorMessage: String? = null) {
        addErrorMessage = null
        addSuccessMessage = null
        if (success) {
            addSuccessMessage = "Sign-in successful!"
            if (events.any { it.selected }) {
                addToCalendar()
            }
        } else {
            addErrorMessage = errorMessage?.takeIf { it.isNotBlank() } ?: "Sign-in failed"
        }
    }

    fun onSignOutComplete() {
        addErrorMessage = null
        addSuccessMessage = "Signed out."
    }
}
