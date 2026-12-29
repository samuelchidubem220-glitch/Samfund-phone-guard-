package com.example.data.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlin.coroutines.resume

object QrCodeHelper {

    private const val PAIRING_SCHEME = "phoneguard"
    private const val PAIRING_HOST = "pair"
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val CODE_LENGTH = 10
    private val secureRandom = SecureRandom()

    /** Generates a high-entropy uppercase alphanumeric pairing code (no confusing 0/O/1/I). */
    fun generatePairingCode(): String {
        return buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) {
                append(CODE_ALPHABET[secureRandom.nextInt(CODE_ALPHABET.length)])
            }
        }
    }

    /** Formats a pairing code for easy reading on screen (e.g., ABCDE-FGHIJ). */
    fun formatForDisplay(rawCode: String): String {
        val clean = normalizeCode(rawCode)
        return if (clean.length == 10) "${clean.take(5)}-${clean.drop(5)}" else clean
    }

    /** Strips separators/spaces and extracts code if a full phoneguard://pair?code=... URI was pasted/scanned. */
    fun normalizeCode(rawInput: String): String {
        val trimmed = rawInput.trim()
        val extracted = if (trimmed.startsWith("$PAIRING_SCHEME://", ignoreCase = true)) {
            val query = trimmed.substringAfter("?", missingDelimiterValue = "")
            query.split("&")
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0 && pair.substring(0, idx).equals("code", ignoreCase = true)) {
                        pair.substring(idx + 1)
                    } else {
                        null
                    }
                }
                .firstOrNull()
                .orEmpty()
        } else {
            trimmed
        }
        return extracted.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    }

    fun buildQrPayload(rawCode: String): String {
        val clean = normalizeCode(rawCode)
        return "$PAIRING_SCHEME://$PAIRING_HOST?code=$clean"
    }

    /** Renders a real scannable QR code Bitmap locally using ZXing. */
    fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap? {
        if (payload.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8",
            )
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            val ink = Color.rgb(6, 17, 36) // NavyDeep
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) ink else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }

    /** Launches Google Play Services zero-permission QR code scanner (no CAMERA permission needed). */
    suspend fun scanPairingQrCode(context: Context): QrScanResult {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        val scanner = GmsBarcodeScanning.getClient(context, options)
        return suspendCancellableCoroutine { cont ->
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue.orEmpty()
                    val code = normalizeCode(raw)
                    if (cont.isActive) {
                        if (code.length >= 8) {
                            cont.resume(QrScanResult.Success(code))
                        } else {
                            cont.resume(QrScanResult.Error("That QR code is not a valid SAMFUND PHONE GUARD pairing code."))
                        }
                    }
                }
                .addOnCanceledListener {
                    if (cont.isActive) cont.resume(QrScanResult.Cancelled)
                }
                .addOnFailureListener { ex ->
                    if (cont.isActive) {
                        cont.resume(
                            QrScanResult.Error(
                                ex.localizedMessage
                                    ?: "QR scanner is unavailable on this device. Enter the pairing code manually instead."
                            )
                        )
                    }
                }
        }
    }
}

sealed interface QrScanResult {
    data class Success(val code: String) : QrScanResult
    data object Cancelled : QrScanResult
    data class Error(val message: String) : QrScanResult
}
