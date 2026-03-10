package com.calendarsnapshot.app.ocr

import android.graphics.Bitmap
import android.util.Log
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GeminiTextProcessor(apiKey: String) {

    private val generativeModel = GenerativeModel(
        modelName = "gemini-3-flash-preview",  // matches web app "Fast" mode
        apiKey = apiKey
    )

    /**
     * @param singleDayYearMonth If not null, treat image as a single calendar cell; use this (year, month) and the day visible in the cell for all dates.
     */
    suspend fun process(bitmap: Bitmap, singleDayYearMonth: Pair<Int, Int>? = null): Result<String> = withContext(Dispatchers.IO) {
        try {
            Log.d("CalendarSnapshot", "Processing image with dimensions: ${bitmap.width}x${bitmap.height}")
            val prompt = if (singleDayYearMonth != null) {
                val (year, month) = singleDayYearMonth
                """This image shows a single day cell from a calendar (one square). The month is $month and the year is $year. The day number is visible in the cell.
Extract all events written in this cell. Every event is on that one day. Use the day number shown in the cell for the date.
Output format: one line per event: TITLE,YYYY-MM-DD,HH:MM. Use full date (YYYY-MM-DD) with the year $year, month $month, and day from the cell. Use 'all-day' if no time is shown.
No headers, markdown, or other text. Only the comma-separated lines."""
            } else {
                """Extract calendar events from this image. Output only a comma-separated list, no headers or markdown.

Format:
- Single-day: TITLE,YYYY-MM-DD,HH:MM  (one date only)
- Multi-day: TITLE,START_DATE,END_DATE,HH:MM  (start and end are the first and last calendar days the event spans)

Critical — dates must match the calendar:
- Read the date from the calendar grid (day and month) where each event appears. Use the year shown on the calendar; if no year is visible, use the current year.
- For an all-day event on one day, output that day's date once: TITLE,YYYY-MM-DD,all-day
- For a multi-day event, START_DATE is the first day the horizontal line appears, END_DATE is the last day the horizontal line appears (both in YYYY-MM-DD).
- Do not guess or shift dates. If unsure of the day, use the date printed on the calendar for that row/column.

Other rules:
- A horizontal line across several days = one multi-day event (one line with start and end), not one line per day.
- Match multi-day titles to the horizontal line by color (title color = line color).
- No specific time → use 'all-day'.
- Omit events that are crossed out or struck through.

Examples:
Doctor's Appointment,2026-02-05,13:00
Mountaineering Camp,2026-02-02,all-day
Conference,2026-02-10,2026-02-12,all-day"""
            }
            val inputContent = content {
                image(bitmap)
                text(prompt)
            }
            val response = generativeModel.generateContent(inputContent)
            Log.d("CalendarSnapshot", "Gemini event extraction response: ${response.text}")
            Result.success(response.text ?: "")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
