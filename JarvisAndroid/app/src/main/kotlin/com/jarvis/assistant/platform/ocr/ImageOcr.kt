package com.jarvis.assistant.platform.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline on-device OCR for images shared to Jarvis («اشتراک تصویر → متن»).
 *
 * Engine: tess-two (Tesseract 4 LSTM via native JNI) with bundled fast models:
 *   - `assets/tessdata/eng.traineddata` (Apache-2.0, tesseract-ocr/tessdata_fast)
 *   - `assets/tessdata/fas.traineddata` (Apache-2.0, tesseract-ocr/tessdata_fast)
 *
 * Persian (Arabic-script) text is supported by `fas`. Nothing ever leaves the device;
 * there is no network path in this class. Used only after an explicit share action
 * and the extracted text still requires the normal user-confirmed save flow.
 */
@Singleton
class ImageOcr @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val rootDir: File get() = File(context.filesDir, "tess")
    private val tessdataDir: File get() = File(rootDir, "tessdata")
    private val channels = listOf("eng", "fas")

    /** Copies bundled models into filesDir on first run (idempotent). Returns false on IO failure. */
    private fun ensureModelsInstalled(): Boolean {
        return try {
            if (!tessdataDir.exists() && !tessdataDir.mkdirs()) return false
            val marker = File(tessdataDir, ".v1")
            if (marker.exists()) return true
            for (name in listOf("eng.traineddata", "fas.traineddata")) {
                context.assets.open("tessdata/$name").use { input ->
                    FileOutputStream(File(tessdataDir, name)).use { output -> input.copyTo(output) }
                }
            }
            marker.writeText("1")
            true
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Recognizes Latin + Persian text in [bitmap].
     * Returns Result.failure on missing models / engine errors; caller shows an honest toast.
     */
    suspend fun recognize(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        if (!ensureModelsInstalled()) {
            return@withContext Result.failure(IllegalStateException("OCR models missing"))
        }
        val api = TessBaseAPI()
        try {
            val ok = api.init(rootDir.absolutePath, channels.joinToString("+"))
            if (!ok) {
                return@withContext Result.failure(IllegalStateException("OCR engine failed to initialize"))
            }
            api.setImage(bitmap)
            val text = api.getUTF8Text()?.trim().orEmpty()
            Result.success(text)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { api.end() }
        }
    }
}
