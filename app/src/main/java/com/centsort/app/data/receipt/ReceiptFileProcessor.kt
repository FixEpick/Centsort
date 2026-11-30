package com.centsort.app.data.receipt

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.centsort.app.data.bankimport.BankHistoryScreenshotParser
import com.centsort.app.data.bankimport.BankOperation
import com.centsort.app.data.bankimport.OcrLine
import com.centsort.app.ui.scanner.parser.FnsQrParser
import com.centsort.app.ui.scanner.parser.ParsedOcrReceipt
import com.centsort.app.ui.scanner.parser.ParsedReceipt
import com.centsort.app.ui.scanner.parser.ReceiptOcrParser
import com.centsort.app.domain.model.LineItemDraft
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.max

/** Результат обработки файла чека (фото / скриншот / PDF). */
sealed interface ProcessedReceipt {
    /** Найден QR ФНС; sellerName/lineItems — best-effort из OCR того же кадра. */
    data class Qr(
        val parsed: ParsedReceipt,
        val sellerName: String?,
        val lineItems: List<LineItemDraft>
    ) : ProcessedReceipt

    /** QR не найден — результат OCR-парсинга. */
    data class Ocr(val parsed: ParsedOcrReceipt) : ProcessedReceipt

    /** Скриншот истории операций банка — пакетный импорт. */
    data class BatchHistory(val operations: List<BankOperation>) : ProcessedReceipt
}

class ReceiptFileException(message: String) : Exception(message)

/**
 * Локальный импорт чеков из файла: изображения и application/pdf.
 * Конвейер: Bitmap → QR (ML Kit) → FnsQrParser (+OCR для продавца/позиций),
 * иначе TextRecognizer → ReceiptOcrParser.
 */
@Singleton
class ReceiptFileProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val barcodeScanner: BarcodeScanner,
    private val textRecognizer: TextRecognizer
) {

    suspend fun process(uri: Uri): Result<ProcessedReceipt> = withContext(Dispatchers.IO) {
        val bitmaps = mutableListOf<Bitmap>()
        try {
            val mime = context.contentResolver.getType(uri)
                ?: throw ReceiptFileException("unknown mime")
            if (mime.startsWith("image/")) {
                loadImage(uri)?.let(bitmaps::add)
            } else if (mime == "application/pdf") {
                // 0. Текстовый слой PDF (электронные квитанции ВТБ/Сбера/Т-Банка) —
                //    точнее OCR для кириллицы; приоритет над рендером в Bitmap.
                val layerText = extractPdfText(uri)
                if (!layerText.isNullOrBlank()) {
                    val parsed = ReceiptOcrParser.parse(layerText)
                    if (parsed.totalKopecks != null) {
                        return@withContext Result.success(ProcessedReceipt.Ocr(parsed))
                    }
                }
                bitmaps.addAll(loadPdf(uri))
            } else {
                throw ReceiptFileException("unsupported mime: $mime")
            }
            if (bitmaps.isEmpty()) throw ReceiptFileException("empty file")

            // 1. QR ФНС на каждом кадре
            for (bitmap in bitmaps) {
                val qr = scanQr(bitmap) ?: continue
                val parsed = FnsQrParser.parse(qr) ?: continue
                // Best-effort OCR для продавца и позиций
                val ocr = runCatching { recognizeText(bitmap) }.getOrNull()
                    ?.let { ReceiptOcrParser.parse(it) }
                return@withContext Result.success(
                    ProcessedReceipt.Qr(
                        parsed = parsed,
                        sellerName = ocr?.sellerName,
                        lineItems = ocr?.lineItems ?: emptyList()
                    )
                )
            }

            // 2. Скриншот истории банка? (≥2 операций со знаками −/+ и ₽)
            val visionTexts = bitmaps.mapNotNull { recognizeBestVisionText(it) }
            val bankOps = visionTexts.flatMap { text ->
                BankHistoryScreenshotParser.parse(text.toOcrLines())
            }
            Log.d(TAG, "file import: visionTexts=${visionTexts.size} bankOps=${bankOps.size}")
            if (bankOps.size >= 2) {
                return@withContext Result.success(ProcessedReceipt.BatchHistory(bankOps))
            }

            // 3. OCR fallback — выбираем страницу с найденной суммой
            var best: ParsedOcrReceipt? = null
            for (text in visionTexts) {
                val parsed = ReceiptOcrParser.parse(text.text)
                if (best == null ||
                    (best.totalKopecks == null && parsed.totalKopecks != null)
                ) {
                    best = parsed
                }
            }
            val result = best
                ?: throw ReceiptFileException("no receipt data")
            Result.success(ProcessedReceipt.Ocr(result))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            bitmaps.forEach { runCatching { it.recycle() } }
        }
    }

    // ── Загрузка Bitmap ──────────────────────────────────────────────

    private fun loadImage(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null

        // EXIF-ориентация (фото с камеры)
        val rotated = try {
            resolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                val degrees = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                if (degrees != 0f) rotate(bitmap, degrees) else bitmap
            } ?: bitmap
        } catch (e: Exception) {
            bitmap
        }
        return scaleToMax(rotated, MAX_DIMENSION)
    }

    /** Извлекает текстовый слой PDF через PdfBox; null для сканов без текста. */
    private fun extractPdfText(uri: Uri): String? {
        return try {
            // PDFBox-Android требует явной инициализации ресурсов (glyphlist и т.п.)
            PDFBoxResourceLoader.init(context.applicationContext)
            context.contentResolver.openInputStream(uri)?.use { input ->
                PDDocument.load(input).use { doc ->
                    PDFTextStripper().getText(doc)
                }
            }
        } catch (t: Throwable) {
            // ExceptionInInitializerError / NoClassDefFoundError — это Error, не Exception:
            // при любой ошибке PDFBox падаем в PdfRenderer + ML Kit OCR ниже.
            null
        }
    }

    private fun loadPdf(uri: Uri): List<Bitmap> {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw ReceiptFileException("cannot open pdf")
        val bitmaps = mutableListOf<Bitmap>()
        try {
            PdfRenderer(pfd).use { renderer ->
                val pages = minOf(renderer.pageCount, MAX_PDF_PAGES)
                for (i in 0 until pages) {
                    val bmp = try {
                        renderer.openPage(i).use { page ->
                            val scale = MAX_DIMENSION.toFloat() / page.width
                            val width = MAX_DIMENSION
                            val height = (page.height * scale).toInt()
                                .coerceIn(1, MAX_PDF_PAGE_HEIGHT)
                            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            val transform = Matrix().apply { setScale(scale, scale) }
                            page.render(
                                bmp, null, transform,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            bmp
                        }
                    } catch (e: OutOfMemoryError) {
                        break
                    } catch (e: Exception) {
                        continue
                    }
                    bitmaps.add(bmp)
                }
            }
        } finally {
            pfd.close()
        }
        return bitmaps
    }

    private fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleToMax(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / sample > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    // ── ML Kit ───────────────────────────────────────────────────────

    private suspend fun scanQr(bitmap: Bitmap): String? {
        val image = InputImage.fromBitmap(bitmap, 0)
        return try {
            barcodeScanner.process(image).awaitTask()
                ?.firstOrNull { it.rawValue != null }
                ?.rawValue
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun recognizeText(bitmap: Bitmap): String? =
        recognizeVisionText(bitmap)?.text

    private suspend fun recognizeVisionText(bitmap: Bitmap): com.google.mlkit.vision.text.Text? {
        val image = InputImage.fromBitmap(bitmap, 0)
        return try {
            textRecognizer.process(image).awaitTask()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * OCR с автоповоротом: если текст «лежит» (строки выше, чем шире) или
     * итог чека не найден — пробуем 90° и 270° и берём лучший результат.
     */
    private suspend fun recognizeBestVisionText(
        bitmap: Bitmap
    ): com.google.mlkit.vision.text.Text? {
        val first = recognizeVisionText(bitmap) ?: return null
        if (!needsRotation(first)) return first

        val candidates = mutableListOf(first)
        val r90 = rotate(bitmap, 90f)
        recognizeVisionText(r90)?.let { candidates.add(it) }
        r90.recycle()
        val r270 = rotate(bitmap, 270f)
        recognizeVisionText(r270)?.let { candidates.add(it) }
        r270.recycle()

        return candidates.maxByOrNull { visionScore(it) }
    }

    /** Доля строк, у которых высота boundingBox > 1.3 × ширины (текст вертикален). */
    private fun verticalRatio(text: com.google.mlkit.vision.text.Text): Double {
        var total = 0
        var vertical = 0
        text.textBlocks.forEach { block ->
            block.lines.forEach { line ->
                val box = line.boundingBox ?: return@forEach
                total++
                if (box.height() > box.width() * 1.3) vertical++
            }
        }
        return if (total == 0) 1.0 else vertical.toDouble() / total
    }

    private fun hasReceiptTotal(text: com.google.mlkit.vision.text.Text): Boolean =
        ReceiptOcrParser.parse(text.text).totalKopecks != null

    private fun needsRotation(text: com.google.mlkit.vision.text.Text): Boolean {
        val v = verticalRatio(text)
        // Явно вертикальный текст либо подозрительно «кривой» результат без итога
        return v > 0.5 || (!hasReceiptTotal(text) && v > 0.1)
    }

    /** Чем больше — тем лучше кандидат: итог чека важнее, вертикальность хуже. */
    private fun visionScore(text: com.google.mlkit.vision.text.Text): Double =
        (if (hasReceiptTotal(text)) 2.0 else 0.0) + (1.0 - verticalRatio(text))

    /** ML Kit Text → плоский список строк с координатами для BankHistoryScreenshotParser. */
    private fun com.google.mlkit.vision.text.Text.toOcrLines(): List<OcrLine> {
        return textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                OcrLine(
                    text = line.text,
                    top = box.top,
                    bottom = box.bottom,
                    left = box.left,
                    right = box.right
                )
            }
        }
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T? =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { cont.resume(it) }
            addOnFailureListener { cont.resume(null) }
            addOnCanceledListener { cont.resume(null) }
        }

    companion object {
        private const val TAG = "ReceiptFileProcessor"
        private const val MAX_DIMENSION = 1600
        private const val MAX_PDF_PAGES = 2
        private const val MAX_PDF_PAGE_HEIGHT = 3200
    }
}
