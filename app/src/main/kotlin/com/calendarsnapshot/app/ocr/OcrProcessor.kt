package com.calendarsnapshot.app.ocr

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OcrProcessor(apiKey: String) {

    private val geminiProcessor = GeminiTextProcessor(apiKey)

    /**
     * @param singleDayYearMonth If not null, (year, month 1–12); image is treated as a single calendar cell for that month/year.
     */
    suspend fun process(bitmap: Bitmap, singleDayYearMonth: Pair<Int, Int>? = null): Result<String> = withContext(Dispatchers.IO) {
        geminiProcessor.process(bitmap, singleDayYearMonth)
    }

    fun close() {
        // No resources to release
    }
}
