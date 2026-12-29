package com.example.vision

import android.graphics.Rect
import android.os.SystemClock
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.domain.model.HudScanMode
import com.example.domain.model.NormalizedBounds
import com.example.domain.model.ParsedLabelDto
import com.example.domain.slm.LocalLabelParser
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class StabilizedLabelResult(
    val trackingId: String,
    val rawText: String,
    val parsed: ParsedLabelDto,
    val bounds: NormalizedBounds
)

/**
 * CameraX ImageAnalysis.Analyzer implementing:
 * 1) Strict 3 FPS frame throttle (min 330ms interval)
 * 2) ML Kit Text Recognition v2 (Latin) + Barcode Scanning (NFC-e QR)
 * 3) Deterministic input guardrail regex filter
 * 4) 2-frame temporal stability buffer per approximate bounding region
 * 5) 30-second in-memory LRU cache keyed by normalized tag text hash
 */
class PriceTagAnalyzer(
    private val localLabelParser: LocalLabelParser,
    private val onTagsReady: (List<StabilizedLabelResult>) -> Unit,
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val analyzerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val barcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    @Volatile
    var scanMode: HudScanMode = HudScanMode.SHELF_HUD

    @Volatile
    private var lastProcessedTimeMs: Long = 0L
    private val isProcessing = AtomicBoolean(false)

    // Temporal stability buffer (must stabilize across >= 2 consecutive frames in same region)
    private data class RegionStabilityEntry(
        val id: String,
        val normalizedText: String,
        val bounds: NormalizedBounds,
        val consecutiveFrames: Int,
        val lastSeenAtMs: Long
    )

    private val stabilityLock = Any()
    private val trackedRegions = mutableListOf<RegionStabilityEntry>()
    private var regionCounter = 0

    // 30-second LRU cache by normalized tag text hash
    private data class CachedParse(
        val dto: ParsedLabelDto,
        val cachedAtMs: Long
    )

    private val parseCache = object : LruCache<String, CachedParse>(128) {}

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProcessedTimeMs < MIN_FRAME_INTERVAL_MS || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }

        lastProcessedTimeMs = now
        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
        val uprightHeight = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)

        if (scanMode == HudScanMode.NFCE_QR) {
            barcodeScanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    val qrValue = barcodes.firstNotNullOfOrNull { it.rawValue }
                    if (!qrValue.isNullOrBlank()) {
                        onQrDetected(qrValue)
                    }
                }
                .addOnCompleteListener {
                    isProcessing.set(false)
                    imageProxy.close()
                }
        } else {
            textRecognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    analyzerScope.launch {
                        try {
                            val results = processVisionText(
                                visionText = visionText,
                                imageWidth = uprightWidth.coerceAtLeast(1),
                                imageHeight = uprightHeight.coerceAtLeast(1)
                            )
                            onTagsReady(results)
                        } finally {
                            isProcessing.set(false)
                            imageProxy.close()
                        }
                    }
                }
                .addOnFailureListener {
                    isProcessing.set(false)
                    imageProxy.close()
                }
        }
    }

    private suspend fun processVisionText(
        visionText: Text,
        imageWidth: Int,
        imageHeight: Int
    ): List<StabilizedLabelResult> {
        val now = SystemClock.elapsedRealtime()
        val candidateBlocks = visionText.textBlocks.mapNotNull { block ->
            val raw = block.text.trim()
            val box = block.boundingBox ?: return@mapNotNull null
            if (!passesInputGuardrail(raw)) return@mapNotNull null
            val normBounds = toNormalizedBounds(box, imageWidth, imageHeight)
            Triple(raw, normBounds, normalizeKeyText(raw))
        }

        val stabilized = updateStabilityBuffer(candidateBlocks, now)
        if (stabilized.isEmpty()) return emptyList()

        val output = mutableListOf<StabilizedLabelResult>()
        for (entry in stabilized) {
            val hash = sha256(entry.normalizedText)
            val cached = parseCache.get(hash)
            val parsedDto = if (cached != null && (now - cached.cachedAtMs) <= CACHE_TTL_MS) {
                cached.dto
            } else {
                val fresh = localLabelParser.parseLabel(entry.normalizedText)
                if (fresh != null) {
                    parseCache.put(hash, CachedParse(fresh, now))
                }
                fresh
            }

            if (parsedDto != null) {
                output += StabilizedLabelResult(
                    trackingId = entry.id,
                    rawText = entry.normalizedText,
                    parsed = parsedDto,
                    bounds = entry.bounds
                )
            }
        }
        return output
    }

    private fun updateStabilityBuffer(
        blocks: List<Triple<String, NormalizedBounds, String>>,
        nowMs: Long
    ): List<RegionStabilityEntry> = synchronized(stabilityLock) {
        // Evict stale regions (> 1500ms unseen)
        trackedRegions.removeAll { nowMs - it.lastSeenAtMs > REGION_STALE_MS }

        val updatedThisFrame = mutableListOf<RegionStabilityEntry>()
        for ((_, bounds, normalizedText) in blocks) {
            val existingIdx = trackedRegions.indexOfFirst { entry ->
                abs(entry.bounds.centerX() - bounds.centerX()) <= REGION_CENTER_TOLERANCE &&
                    abs(entry.bounds.centerY() - bounds.centerY()) <= REGION_CENTER_TOLERANCE
            }

            if (existingIdx >= 0) {
                val prev = trackedRegions[existingIdx]
                val sameText = tokenOverlap(prev.normalizedText, normalizedText) >= 0.70
                val nextFrames = if (sameText) prev.consecutiveFrames + 1 else 1
                val updated = prev.copy(
                    normalizedText = normalizedText,
                    bounds = bounds,
                    consecutiveFrames = nextFrames,
                    lastSeenAtMs = nowMs
                )
                trackedRegions[existingIdx] = updated
                if (updated.consecutiveFrames >= REQUIRED_STABLE_FRAMES) {
                    updatedThisFrame += updated
                }
            } else {
                val created = RegionStabilityEntry(
                    id = "tag_${++regionCounter}",
                    normalizedText = normalizedText,
                    bounds = bounds,
                    consecutiveFrames = 1,
                    lastSeenAtMs = nowMs
                )
                trackedRegions += created
            }
        }
        updatedThisFrame
    }

    fun close() {
        analyzerScope.cancel()
        textRecognizer.close()
        barcodeScanner.close()
    }

    companion object {
        const val MIN_FRAME_INTERVAL_MS = 330L // <= 3 FPS
        const val CACHE_TTL_MS = 30_000L // 30 seconds
        const val REQUIRED_STABLE_FRAMES = 2
        const val REGION_STALE_MS = 1_500L
        const val REGION_CENTER_TOLERANCE = 0.085f

        private val INPUT_GUARDRAIL_REGEX = Regex(
            """(r\$|\d+[.,]\d{2}|\b\d+(?:[.,]\d+)?\s*(?:kg|g|gr|ml|l|lt|un|und)\b|\bleve\b|\bpague\b)""",
            RegexOption.IGNORE_CASE
        )

        fun passesInputGuardrail(text: String): Boolean {
            if (text.length < 4) return false
            return INPUT_GUARDRAIL_REGEX.containsMatchIn(text)
        }

        private fun normalizeKeyText(raw: String): String =
            raw.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()

        private fun toNormalizedBounds(box: Rect, width: Int, height: Int): NormalizedBounds =
            NormalizedBounds(
                left = (box.left.toFloat() / width).coerceIn(0f, 1f),
                top = (box.top.toFloat() / height).coerceIn(0f, 1f),
                right = (box.right.toFloat() / width).coerceIn(0f, 1f),
                bottom = (box.bottom.toFloat() / height).coerceIn(0f, 1f)
            )

        private fun tokenOverlap(a: String, b: String): Double {
            val tokensA = a.lowercase().split(" ").filter { it.isNotBlank() }.toSet()
            val tokensB = b.lowercase().split(" ").filter { it.isNotBlank() }.toSet()
            if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
            val intersection = tokensA.intersect(tokensB).size
            val union = tokensA.union(tokensB).size
            return intersection.toDouble() / union.toDouble()
        }

        private fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
