package com.example.getallsms.ml

import android.content.Context
import android.util.Log
import com.example.getallsms.model.SmsCategory
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * SmsClassifier — Hybrid SMS Category Classifier
 *
 * Layer 1: Rule-based (High confidence regex patterns)
 *          → Fast, 100% accurate for clear cases (OTP digits, Rs. amounts, etc.)
 *
 * Layer 2: TFLite NLP model (Embedding + Dense)
 *          → Handles ambiguous messages using learned patterns
 *          → Runs fully ON-DEVICE — no internet needed
 *          → Model: assets/sms_classifier.tflite (8.7 KB)
 *          → Vocab: assets/sms_vocab.txt
 *
 * Categories: OTP | PROMOTIONAL | GOVERNMENT | FINANCE | PERSONAL
 */
class SmsClassifier(private val context: Context) {

    companion object {
        private const val TAG         = "SmsClassifier"
        private const val MODEL_FILE  = "sms_classifier.tflite"
        private const val VOCAB_FILE  = "sms_vocab.txt"
        private const val LABEL_FILE  = "sms_labels.txt"
        private const val SEQ_LEN     = 32
        private const val PAD_TOKEN   = 0
        private const val UNK_TOKEN   = 1
        // Minimum TFLite confidence to trust ML result
        private const val ML_THRESHOLD = 0.40f
    }

    // ── TFLite interpreter ────────────────────────────────────────
    private var interpreter: Interpreter? = null

    // ── Vocab: word → index ───────────────────────────────────────
    private val vocab = mutableMapOf<String, Int>()

    // ── Labels: index → SmsCategory ──────────────────────────────
    private val labels = mutableListOf<SmsCategory>()

    // ── Precompiled OTP regex ─────────────────────────────────────
    private val otpRegex = Regex(
        """(?i)(otp|one[\s-]?time[\s-]?password|verification[\s-]?code|passcode)[\s:]+\d{4,8}""" +
        """|(?<!\d)\d{4,8}(?!\d).*(?i)(otp|verify|code|expire)""" +
        """|(?i)(your|use|enter)[\s\w]{0,20}(code|otp|password)[\s:]+\d{4,8}"""
    )

    // ── Finance strong signals ────────────────────────────────────
    private val financeRegex = Regex(
        """(?i)(rs\.?|inr|₹)\s*[\d,]+""" +
        """|(credited|debited|payment|txn|transaction|neft|imps|rtgs|upi|atm|ifsc)""" +
        """|(emi|loan|premium|insurance|policy|sip|mutual\s*fund|dividend|interest\s*rate)"""
    )

    // ── Government strong signals ─────────────────────────────────
    private val govRegex = Regex(
        """(?i)(aadhaar|aadhar|pan\s*card|voter\s*id|passport|epf|esic|uan)""" +
        """|(income\s*tax|gst|govt|government|ministry|ration\s*card|driving\s*licence)""" +
        """|(election\s*commission|municipal|panchayat|covid|vaccination|cowin)"""
    )

    // ── Promotional strong signals ────────────────────────────────
    private val promoRegex = Regex(
        """(?i)(\d{1,3}%\s*off|upto\s*\d+%|flat\s*\d+%|discount|cashback|offer\s*ends)""" +
        """|(hurry|limited\s*time|exclusive|flash\s*sale|buy\s*now|free\s*delivery|shop\s*now)""" +
        """|(win\s*(a\s*)?(prize|iphone|car)|congratulations.*won|claim\s*your)"""
    )

    init {
        loadVocab()
        loadLabels()
        loadModel()
    }

    // ── Load vocab file ───────────────────────────────────────────
    private fun loadVocab() {
        try {
            context.assets.open(VOCAB_FILE).bufferedReader().useLines { lines ->
                lines.forEachIndexed { index, line ->
                    val word = line.trim()
                    if (word.isNotEmpty()) vocab[word] = index
                }
            }
            Log.d(TAG, "Vocab loaded: ${vocab.size} tokens")
        } catch (e: Exception) {
            Log.e(TAG, "Vocab load failed: ${e.message}")
        }
    }

    // ── Load label file → SmsCategory ────────────────────────────
    private fun loadLabels() {
        try {
            context.assets.open(LABEL_FILE).bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val cat = when (line.trim().uppercase()) {
                        "OTP"         -> SmsCategory.OTP
                        "PROMOTIONAL" -> SmsCategory.PROMOTIONAL
                        "GOVERNMENT"  -> SmsCategory.GOVERNMENT
                        "FINANCE"     -> SmsCategory.FINANCE
                        else          -> SmsCategory.PERSONAL
                    }
                    labels.add(cat)
                }
            }
            Log.d(TAG, "Labels loaded: $labels")
        } catch (e: Exception) {
            Log.e(TAG, "Label load failed: ${e.message}")
        }
    }

    // ── Load TFLite model from assets ─────────────────────────────
    private fun loadModel() {
        try {
            val model = loadModelFile()
            val options = Interpreter.Options().apply {
                numThreads = 2
            }
            interpreter = Interpreter(model, options)
            Log.d(TAG, "TFLite model loaded successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Model load failed: ${e.message}")
            interpreter = null
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val afd    = context.assets.openFd(MODEL_FILE)
        val stream = FileInputStream(afd.fileDescriptor)
        val channel = stream.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
    }

    // ─────────────────────────────────────────────────────────────
    // PUBLIC: classify a single SMS body
    // Returns SmsCategory — always succeeds (fallback to PERSONAL)
    // ─────────────────────────────────────────────────────────────
    fun classify(body: String): SmsCategory {
        if (body.isBlank()) return SmsCategory.PERSONAL

        // ── Layer 1: Rule-based (high confidence signals) ─────────
        val ruleResult = applyRules(body)
        if (ruleResult != null) {
            Log.d(TAG, "Rule classified as: ${ruleResult.label}")
            return ruleResult
        }

        // ── Layer 2: TFLite ML model ──────────────────────────────
        val mlResult = runTFLite(body)
        if (mlResult != null) {
            Log.d(TAG, "ML classified as: ${mlResult.label}")
            return mlResult
        }

        // ── Fallback ──────────────────────────────────────────────
        return SmsCategory.PERSONAL
    }

    // ── Rule-based classification ─────────────────────────────────
    private fun applyRules(body: String): SmsCategory? {
        // OTP — highest priority
        if (otpRegex.containsMatchIn(body)) return SmsCategory.OTP

        // Finance
        if (financeRegex.containsMatchIn(body)) return SmsCategory.FINANCE

        // Government
        if (govRegex.containsMatchIn(body)) return SmsCategory.GOVERNMENT

        // Promotional
        if (promoRegex.containsMatchIn(body)) return SmsCategory.PROMOTIONAL

        // No strong rule match → let ML decide
        return null
    }

    // ── TFLite inference ──────────────────────────────────────────
    private fun runTFLite(body: String): SmsCategory? {
        val interp = interpreter ?: return null
        if (labels.isEmpty()) return null

        return try {
            // Tokenize text → int array of length SEQ_LEN
            val tokenIds = tokenize(body)

            // Input: float32 array [1, SEQ_LEN]
            val inputBuffer = ByteBuffer.allocateDirect(4 * SEQ_LEN).apply {
                order(ByteOrder.nativeOrder())
                tokenIds.forEach { putFloat(it.toFloat()) }
                rewind()
            }

            // Output: float32 array [1, NUM_LABELS]
            val numLabels    = labels.size
            val outputBuffer = Array(1) { FloatArray(numLabels) }

            interp.run(inputBuffer, outputBuffer)

            val probs   = outputBuffer[0]
            val maxIdx  = probs.indices.maxByOrNull { probs[it] } ?: 0
            val maxConf = probs[maxIdx]

            Log.d(TAG, "ML probs: ${probs.mapIndexed { i, p ->
                "${labels.getOrNull(i)?.label}=%.2f".format(p) }.joinToString()}")

            // Only trust ML if confidence > threshold
            if (maxConf >= ML_THRESHOLD && maxIdx < labels.size) {
                labels[maxIdx]
            } else {
                null  // Low confidence → fallback
            }
        } catch (e: Exception) {
            Log.e(TAG, "TFLite inference error: ${e.message}")
            null
        }
    }

    // ── Tokenizer: text → List<Int> of length SEQ_LEN ────────────
    private fun tokenize(text: String): List<Int> {
        val words = text
            .lowercase()
            .replace(Regex("[^a-z0-9₹\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val ids = words.map { word -> vocab[word] ?: UNK_TOKEN }

        // Pad or truncate to SEQ_LEN
        return when {
            ids.size >= SEQ_LEN -> ids.take(SEQ_LEN)
            else                -> ids + List(SEQ_LEN - ids.size) { PAD_TOKEN }
        }
    }

    // ── Batch classify (for loading all SMS) ─────────────────────
    fun classifyBatch(bodies: List<String>): List<SmsCategory> {
        return bodies.map { classify(it) }
    }

    // ── Release TFLite resources ──────────────────────────────────
    fun close() {
        interpreter?.close()
        interpreter = null
        Log.d(TAG, "Classifier closed")
    }
}
