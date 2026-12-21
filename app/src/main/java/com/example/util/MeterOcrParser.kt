package com.example.util

import android.graphics.Bitmap
import com.example.data.OcrResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

object MeterOcrParser {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Runs bundled on-device ML Kit text recognition completely offline.
     * Prioritizes digits found inside the meter reticle crop, falling back to the full frame.
     */
    suspend fun recognizeMeterReading(
        fullBitmap: Bitmap,
        previousReading: Double? = null
    ): OcrResult = withContext(Dispatchers.Default) {
        val cropped = runCatching { PhotoStorage.cropToMeterReticle(fullBitmap) }.getOrNull()
        val cropText = if (cropped != null) {
            val result = processBitmap(cropped)
            if (cropped !== fullBitmap) cropped.recycle()
            result
        } else {
            ""
        }

        val fullText = processBitmap(fullBitmap)
        val combinedRaw = buildString {
            if (cropText.isNotBlank()) appendLine(cropText)
            if (fullText.isNotBlank() && fullText != cropText) appendLine(fullText)
        }.trim()

        val cropCandidates = extractNumericCandidates(cropText)
        val fullCandidates = extractNumericCandidates(fullText)

        val scored = linkedMapOf<String, Int>()
        cropCandidates.forEach { cand ->
            scored[cand] = maxOf(scored[cand] ?: 0, scoreCandidate(cand, inReticle = true, previousReading = previousReading))
        }
        fullCandidates.forEach { cand ->
            scored[cand] = maxOf(scored[cand] ?: 0, scoreCandidate(cand, inReticle = false, previousReading = previousReading))
        }

        val ranked = scored.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(6)

        OcrResult(
            candidates = ranked,
            bestCandidate = ranked.firstOrNull(),
            rawText = combinedRaw
        )
    }

    private suspend fun processBitmap(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) cont.resume(visionText.text ?: "")
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }
    }

    private fun extractNumericCandidates(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val found = linkedSetOf<String>()
        val lines = text.split('\n', '\r')
        for (line in lines) {
            val upper = line.uppercase()
            // Skip obvious electrical rating labels
            if (upper.contains("HZ") || upper.contains("VOLT") || upper.contains("220V") ||
                upper.contains("230V") || upper.contains("240V") || upper.contains("380V") ||
                upper.contains("IMP/KWH") || upper.contains("IEC") || upper.contains("CLASS")
            ) {
                continue
            }

            // Token-level normalization and extraction
            val normalizedLine = normalizeOcrDigits(line)
            val regex = Regex("""\d{2,9}(?:[.,]\d{1,2})?""")
            regex.findAll(normalizedLine).forEach { match ->
                val cleaned = match.value.replace(',', '.')
                val numeric = cleaned.toDoubleOrNull()
                if (numeric != null && numeric >= 0.0) {
                    // Preserve leading zeros only if decimal is absent? Actually clean leading zeros cleanly for calculations
                    val pretty = if (cleaned.contains('.')) {
                        val parts = cleaned.split('.')
                        val intPart = parts[0].trimStart('0').ifEmpty { "0" }
                        "$intPart.${parts[1]}"
                    } else {
                        cleaned.trimStart('0').ifEmpty { "0" }
                    }
                    found.add(pretty)
                }
            }

            // Also handle spaced mechanical roller drums e.g. "0 4 5 8 2"
            val compactDigits = normalizedLine.filter { it.isDigit() || it == ' ' }
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
            if (compactDigits.size in 4..7 && compactDigits.all { it.length == 1 }) {
                val joined = compactDigits.joinToString("").trimStart('0').ifEmpty { "0" }
                if (joined.length >= 2) found.add(joined)
            }
        }
        return found.toList()
    }

    private fun normalizeOcrDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '٠', '۰', 'O', 'o', 'D', 'Q' -> sb.append('0')
                '١', '۱', 'I', 'i', 'l', '|' -> sb.append('1')
                '٢', '۲', 'Z', 'z' -> sb.append('2')
                '٣', '۳' -> sb.append('3')
                '٤', '۴' -> sb.append('4')
                '٥', '۵', 'S', 's' -> sb.append('5')
                '٦', '۶', 'G' -> sb.append('6')
                '٧', '۷' -> sb.append('7')
                '٨', '۸', 'B' -> sb.append('8')
                '٩', '۹' -> sb.append('9')
                ',', '٫' -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun scoreCandidate(candidate: String, inReticle: Boolean, previousReading: Double?): Int {
        var score = 0
        if (inReticle) score += 45

        val intLen = candidate.substringBefore('.').length
        when (intLen) {
            in 4..6 -> score += 35
            3 -> score += 25
            7 -> score += 20
            2 -> score += 8
            else -> score += 5
        }

        if (candidate.contains('.')) score += 6

        val value = candidate.toDoubleOrNull() ?: return score
        // Penalize exact typical years unless close to previous reading
        if (value in 2020.0..2035.0 && (previousReading == null || kotlin.math.abs(value - previousReading) > 500)) {
            score -= 18
        }

        if (previousReading != null) {
            val diff = value - previousReading
            when {
                diff in 0.0..5000.0 -> score += 45
                diff > 5000.0 && diff <= 25000.0 -> score += 15
                diff < 0.0 -> score -= 12
            }
        }
        return score
    }
}
