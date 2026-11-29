package com.centsort.app.ui.scanner.components

import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.common.InputImage

class BarcodeAnalyzer(
    private val scanner: BarcodeScanner,
    private val onQr: (String) -> Unit,
    private val onFrame: ((Bitmap, Int) -> Unit)? = null,
    private val frameIntervalMs: Long = 500L
) : ImageAnalysis.Analyzer {

    private var handled = false
    private var lastFrameAt = 0L

    override fun analyze(imageProxy: ImageProxy) {
        if (handled) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                if (handled) return@addOnSuccessListener
                val raw = barcodes.firstNotNullOfOrNull { it.rawValue }
                if (!raw.isNullOrBlank()) {
                    handled = true
                    onQr(raw)
                }
            }
            .addOnFailureListener { e ->
                Log.w("BarcodeAnalyzer", "barcode scan failed", e)
            }
            .addOnCompleteListener {
                emitFrameIfNeeded(imageProxy, rotation)
                imageProxy.close()
            }
    }

    private fun emitFrameIfNeeded(imageProxy: ImageProxy, rotation: Int) {
        val callback = onFrame ?: return
        val now = System.currentTimeMillis()
        if (now - lastFrameAt < frameIntervalMs) return
        lastFrameAt = now
        try {
            callback(imageProxy.toBitmap(), rotation)
        } catch (e: Exception) {
            Log.w("BarcodeAnalyzer", "frame capture failed", e)
        }
    }
}
