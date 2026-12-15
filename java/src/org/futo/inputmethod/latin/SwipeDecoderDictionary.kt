package org.futo.inputmethod.latin

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.booleanPreferencesKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.futo.inputmethod.keyboard.Key
import org.futo.inputmethod.keyboard.Keyboard
import org.futo.inputmethod.keyboard.internal.isAlphabet
import org.futo.inputmethod.latin.common.ComposedData
import org.futo.inputmethod.latin.common.InputPointers
import org.futo.inputmethod.latin.settings.Settings
import org.futo.inputmethod.latin.settings.SettingsValues
import org.futo.inputmethod.latin.settings.SettingsValuesForSuggestion
import org.futo.inputmethod.latin.uix.SettingsKey
import org.futo.inputmethod.latin.uix.getSetting
import org.futo.ml.inference.SwipeDecoder
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ENCODER_ASSET = "futo-swipe/honorable_sturgeon/model_fp32.pte"
private const val ENGLISH_LM_ASSET = "futo-swipe/chosen_planarian/context_lm.pte"
private const val ENGLISH_LM_VOCAB_ASSET = "futo-swipe/chosen_planarian/vocab.txt"
private const val ENGLISH_DECODER_ASSET = "futo-swipe/magic_macaw/model_fp32.pte"
private const val SCORING_ASSET = "futo-swipe/scoring.json"
// Slate: a word the context model doesn't know is trusted over the context pick at this frequency or
// more (0-255). The user's own words get 118-240 in their dictionary; stock English words outside the
// context model are almost all below 120.
private const val MIN_OWN_WORD_FREQUENCY = 120

@Serializable
data class Input(
    val x: Float,
    val y: Float,
    val t: Float
)

@Serializable
data class Inputs(val data: List<Input>)

internal fun getKeyXY(key: Key, keyboard: Keyboard): Pair<Float, Float> {
    var xMid = key.drawX + key.drawWidth/2.0f
    var yMid = key.y + key.verticalGap/2.0f + key.height/2.0f

    xMid /= keyboard.mBaseWidth
    yMid *= (1.0f / (keyboard.mBaseHeight - keyboard.mPadding.bottom)) * (4.0f / 3.0f)

    return xMid to yMid
}

internal fun getKeyYBottom(key: Key, keyboard: Keyboard): Float =
    (key.y + key.verticalGap + key.height) *
            ((1.0f / (keyboard.mBaseHeight - keyboard.mPadding.bottom)) * (4.0f / 3.0f))


val Key.swipeCode: Int get() = swipeCodeOverride ?: code

data class LayoutInfoForModel(
    val letters: String,
    val xs: List<Float>,
    val ys: List<Float>,
    val decoder: String,
    val lm: String,
    val sx: Float, val sy: Float,
    val ox: Float, val oy: Float,
) {
    companion object {
        val DEFAULT = LayoutInfoForModel(
            letters = "",
            xs = emptyList(),
            ys = emptyList(),
            decoder = "",
            lm = "",
            sx = 1.0f, sy = 1.0f,
            ox = 0.0f, oy = 0.0f
        )

        @JvmStatic
        fun buildLayoutInfo(context: Context, keyboard: Keyboard, settingsValues: SettingsValues): LayoutInfoForModel? =
            (context.getSetting(SwipeSpecialDecoderSetting).let {
                if(it) SpecialDecoder.matchLayout(keyboard, settingsValues)
                else null
            } ?: run {
                val keys = keyboard.sortedKeys
                    .filter { settingsValues.isWordCodePoint(it.swipeCode) && !Character.isDigit(it.swipeCode) }
                    .sortedBy { it.swipeCode }
                    .distinctBy { it.swipeCode } // The engine currently can't handle letters existing multiple times. Sorry custom layouts!
                val letters = keys.joinToString(separator="") { Character.toString(Character.toLowerCase(it.swipeCode)) }

                // Guard against non-alphabet keyboards
                if(!keyboard.mId.mElement.kind.isAlphabet || letters.length < 6) return@run null

                val positions = keys.map { getKeyXY(it, keyboard) }

                val yScale = 1.0f / (keys.maxOf { getKeyYBottom(it, keyboard) }.coerceAtLeast(1.0f))

                val xs = positions.map { it.first }
                val ys = positions.map { it.second * yScale }

                return@run LayoutInfoForModel(
                    letters = letters,
                    xs = xs, ys = ys,
                    sx = 1.0f, sy = yScale,
                    ox = 0.0f, oy = 0.0f,
                    decoder = "",
                    lm = SpecialContextLM.match(settingsValues),
                )
            }).let {
                if(!context.getSetting(SwipeLanguageModelSetting)) {
                    it?.copy(lm="")
                } else {
                    it
                }
            }
    }
}

private class SpecialContextLM private constructor(
    val language: String,
    val asset: String
) {
    companion object {
        private val contextLMs = listOf(
            SpecialContextLM("en", ENGLISH_LM_ASSET)
        )

        fun match(settingsValues: SettingsValues): String {
            if(settingsValues.mMultilingualLocales.isNotEmpty()) return ""

            return contextLMs.firstOrNull { it.language == settingsValues.mLocale.language }?.asset ?: ""
        }
    }
}

private class SpecialDecoder private constructor(
    val asset: String,

    val language: String,
    val layoutLetters: String,

    // These are normalized such that the lowest value is always 0, and highest value is always 1
    val layoutXs: List<Float>,
    val layoutYs: List<Float>,

    val xOffset: Float,
    val xScale: Float,
    val yOffset: Float,
    val yScale: Float
) {
    val maxXDeviation = xScale * 0.1
    val maxYDeviation = yScale * 0.1

    companion object {
        private val specialDecoders = listOf(
            SpecialDecoder(
                asset = ENGLISH_DECODER_ASSET,
                language = "en",
                layoutLetters = "abcdefghijklmnopqrstuvwxyz",
                layoutXs = listOf(0.055555555555555566f, 0.611111111111111f, 0.38888888888888895f, 0.2777777777777778f, 0.22222222222222227f, 0.38888888888888895f, 0.5000000000000001f, 0.611111111111111f, 0.7777777777777778f, 0.7222222222222222f, 0.8333333333333334f, 0.9444444444444445f, 0.8333333333333334f, 0.7222222222222222f, 0.888888888888889f, 1.0f, 0.0f, 0.33333333333333337f, 0.1666666666666667f, 0.44444444444444453f, 0.6666666666666667f, 0.5000000000000001f, 0.11111111111111112f, 0.2777777777777778f, 0.5555555555555556f, 0.1666666666666667f),
                layoutYs = listOf(0.5f, 1.0f, 1.0f, 0.5f, 0.0f, 0.5f, 0.5f, 0.5f, 0.0f, 0.5f, 0.5f, 0.5f, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.5f, 0.0f, 0.0f, 1.0f, 0.0f, 1.0f, 0.0f, 1.0f),
                xOffset = 0.05f,
                xScale = 0.8999999999999999f,
                yOffset = 0.1667f,
                yScale = 0.6666000000000001f,
            )
        )

        internal fun matchLayout(keyboard: Keyboard, settingsValues: SettingsValues): LayoutInfoForModel? {
            if(settingsValues.mMultilingualLocales.isNotEmpty()) return null

            val keys = keyboard.sortedKeys.associate { Character.toLowerCase(it.swipeCode) to it }

            return specialDecoders.firstNotNullOfOrNull { decoder ->
                if(keyboard.mId.mLocale.language != decoder.language) return@firstNotNullOfOrNull null

                // In case the layout has multiple repeated instances of the same letter, let's forget
                // about using a special decoder, since this should never occur in a regular layout.
                if(decoder.layoutLetters.any { letter -> keyboard.sortedKeys.count { key ->
                        Character.toLowerCase(key.swipeCode) == letter.code
                } > 1}) return@firstNotNullOfOrNull null

                // Make sure the letters are a perfect match!
                val expectedLayoutLetters = decoder.layoutLetters.map { it.code }.toSortedSet()
                val ourLayoutLetters = keys.keys.filter { !Character.isDigit(it) && settingsValues.isWordCodePoint(it) }.toSortedSet()
                if(expectedLayoutLetters != ourLayoutLetters) return@firstNotNullOfOrNull null

                val relevantKeysN = decoder.layoutLetters.map { keys[it.code] }
                if(relevantKeysN.any { it == null }) return@firstNotNullOfOrNull null
                val relevantKeys = relevantKeysN.filterNotNull()
                val positionsNotNormalized = relevantKeys.map { getKeyXY(it, keyboard) }

                val minX = positionsNotNormalized.minOf { it.first }
                val minY = positionsNotNormalized.minOf { it.second }

                val maxX = positionsNotNormalized.maxOf { it.first }
                val maxY = positionsNotNormalized.maxOf { it.second }

                val offsetX = minX
                val offsetY = minY
                val scaleX = maxX - offsetX
                val scaleY = maxY - offsetY

                if(scaleX == 0.0f || scaleY == 0.0f) return@firstNotNullOfOrNull null

                val normX = positionsNotNormalized.map { (it.first - offsetX) / scaleX }
                val normY = positionsNotNormalized.map { (it.second - offsetY) / scaleY }

                val matches = decoder.layoutXs.zip(normX).all { (a, b) -> abs(b - a) < decoder.maxXDeviation }
                           && decoder.layoutYs.zip(normY).all { (a, b) -> abs(b - a) < decoder.maxYDeviation }

                if(!matches) return@firstNotNullOfOrNull null

                val dsx = decoder.xScale / scaleX
                val dsy = decoder.yScale / scaleY
                val dox = decoder.xOffset - offsetX * dsx
                val doy = decoder.yOffset - offsetY * dsy
                LayoutInfoForModel(
                    decoder = decoder.asset,
                    letters = decoder.layoutLetters,
                    xs = decoder.layoutXs.map { it * decoder.xScale + decoder.xOffset },
                    ys = decoder.layoutYs.map { it * decoder.yScale + decoder.yOffset },
                    sx = dsx, sy = dsy, ox = dox, oy = doy,
                    lm = SpecialContextLM.match(settingsValues),
                )
            }
        }
    }
}

val LegacySwipeSetting = SettingsKey(booleanPreferencesKey("swipe_mode_legacy"), false)
val DisplayTop4Setting = SettingsKey(booleanPreferencesKey("swipe_use_top4_suggestions"), true)

val SwipeSpecialDecoderSetting = SettingsKey(booleanPreferencesKey("__experimental_swipe_special_decoder"), true)
val SwipeLanguageModelSetting = SettingsKey(booleanPreferencesKey("__experimental_swipe_language_model"), true)

@Serializable
data class SwipePoiSer(
    val x: Float, val y: Float, val t: Int
)
@Serializable
data class SwipeSegSer(val data: List<SwipePoiSer>)

class SwipeDecoderDictionary(val context: Context, val locale: Locale) : Dictionary("swipe", locale) {
    companion object {
        const val SWIPE_MODEL = ENCODER_ASSET

        var debugLogUntil: Long = 0L

        private var prevKeyboard: Keyboard? = null
        var appliedLayoutInfo: LayoutInfoForModel = LayoutInfoForModel.DEFAULT
            private set

        // for debug info
        val appliedScoring = mutableStateOf(SwipeDecoder.Scoring(0.0f, 0.0f, 0.0f, 0.0f))
        var appliedTries: LongArray? = null
        var appliedTrieWeights by mutableStateOf<FloatArray>(FloatArray(0))

        fun metadataFor(pteAsset: String): String
            = pteAsset.substringBeforeLast('/') + "/metadata.json"

        fun vocabFor(pteAsset: String): String {
            if(pteAsset.isEmpty()) return ""
            return pteAsset.substringBeforeLast('/') + "/vocab.txt"
        }

        @Serializable private data class ModelMetadata(val codename: String)
        private val CodenameParseJson = Json { ignoreUnknownKeys = true }
        fun parseMetadataToGetCodename(content: String): String =
            CodenameParseJson.decodeFromString<ModelMetadata>(content).codename

        private val createdFiles = mutableSetOf<String>()
        fun getFilePath(context: Context, assetName: String): String {
            if(assetName.isEmpty()) return ""

            val assets = context.assets
            val tmpDir = context.codeCacheDir
            val modelFile = File(tmpDir, assetName)

            if (modelFile.exists()) {
                if(assetName in createdFiles) return modelFile.absolutePath

                modelFile.delete()
            }
            modelFile.parentFile?.mkdirs()
            assets.open(assetName).use { inputStream ->
                modelFile.outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            }

            createdFiles.add(assetName)

            if(assetName.endsWith(".pte")) {
                // Ensure metadata is also present
                getFilePath(context, metadataFor(assetName))
            }

            return modelFile.absolutePath
        }


        @JvmStatic
        fun updateKeyboard(keyboard: Keyboard) {
            prevKeyboard = keyboard
        }

        @JvmStatic
        fun canBeUsed(): Boolean {
            val settings = Settings.getInstance().current
            if(!settings.mGestureInputEnabled) {
                Log.d("SwipeDecoderDictionary", "Inactive because gesture input is disabled.")
                return false
            }

            return true
        }
    }

    var decoder: SwipeDecoder? = null

    object BeamValues {
        const val shortBeam = 32
        const val midBeam = 64
        const val highBeam = 300
        const val highestBeam = 300
    }

    private fun getOrInitDecoder(): SwipeDecoder = decoder ?: run {
        val swipeModelPath = getFilePath(context, SWIPE_MODEL)

        val decoder = SwipeDecoder(
            encoderPath = swipeModelPath,
            beamWidth = BeamValues.highestBeam,
            useExpansion = false, // ITrie contains expanded entries already
            scoringPath = getFilePath(context, SCORING_ASSET)
        )

        this.decoder = decoder
        applyPendingLayoutInfo()

        return decoder
    }

    override fun getNextValidCodePoints(composedData: ComposedData?): ArrayList<Int> {
        return arrayListOf()
    }

    private fun getPredictions(
        composedData: ComposedData,
        ngramContext: NgramContext?
    ): ArrayList<SuggestedWords.SuggestedWordInfo>? {
        if(true) return null

        val decoder = getOrInitDecoder()
        val wordsContext = ngramContext?.fullContext?.split(' ')?.takeLast(10) ?: emptyList()
        decoder.setContext(wordsContext)

        val results = decoder.predictNext()

        //Log.d("SwipeDecoderDictionary", "getPredictions results=${results}")
        val list = ArrayList<SuggestedWords.SuggestedWordInfo>(results.size)
        results.forEach {
            list.add(SuggestedWords.SuggestedWordInfo(
                it.word, "", (it.score * 1000.0f + 10000.0f).toInt(), SuggestedWords.SuggestedWordInfo.KIND_CORRECTION, this, 0, 0
            ).apply {
                mOriginatesFromSwipeModel = true
            })
        }

        return list
    }

    override fun getSuggestions(
        composedData: ComposedData?,
        ngramContext: NgramContext?,
        proximityInfoHandle: Long,
        settingsValuesForSuggestion: SettingsValuesForSuggestion?,
        sessionId: Int,
        weightForLocale: Float,
        inOutWeightOfLangModelVsSpatialModel: FloatArray?
    ): ArrayList<SuggestedWords.SuggestedWordInfo?>? {
        throw UnsupportedOperationException("Use the non-dictionary method instead")
    }

    val whitespaceRegex = Regex("[^\\w']+")
    fun getSuggestions(
        composedData: ComposedData,
        ngramContext: NgramContext?,
        useHighBeam: Boolean,
        trieWeights: FloatArray,
        wordFrequency: ((String) -> Int)? = null // Slate: highest frequency of a word in the dictionaries
    ): ArrayList<SuggestedWords.SuggestedWordInfo>? {
        if(context.getSetting(LegacySwipeSetting) == true) return null
        SwipeLearning.init(context) // Slate

        if(!composedData.mIsBatchMode && composedData.mInputPointers.pointerSize == 0 && composedData.mTypedWord.isEmpty()) {
            return getPredictions(
                composedData,
                ngramContext
            )
        }

        if(!composedData.mIsBatchMode) return null

        val pointers = composedData.mInputPointers
        val segments = pointers.gestureSegments.toList().filter { it.x.length > 0 }

        val count = segments.size
        //Log.d("BatchInputSwipeDecoderDictionary", "total count is $count out of ${pointers.gestureSegments.size}")
        if(count == 0) return null

        val kb = prevKeyboard ?: run {
            Log.e("SwipeDecoderDictionary", "Could not determine keyboard!")
            return null
        }

        val keyboardWidth = kb.mBaseWidth
        val keyboardHeight = kb.mBaseHeight - kb.mPadding.bottom

        val earliestTime = segments[0].t.get(0).toFloat()
        val transformSegment = { seg: InputPointers.GestureSegment -> SwipeDecoder.SwipeSeg(
            x = seg.x.primitiveArray.take(seg.x.length).map {
                it.toFloat() / keyboardWidth * appliedLayoutInfo.sx + appliedLayoutInfo.ox
            }.toFloatArray(),
            y = seg.y.primitiveArray.take(seg.y.length).map {
                minOf(1.0f, (it.toFloat() / keyboardHeight) * (4.0f / 3.0f) * appliedLayoutInfo.sy + appliedLayoutInfo.oy )
            }.toFloatArray(),
            t = seg.t.primitiveArray.take(seg.t.length).map { it - earliestTime }.toFloatArray()
        ) }

        val left = mutableListOf<SwipeDecoder.SwipeSeg>()
        val right = mutableListOf<SwipeDecoder.SwipeSeg>()

        if(count == 1) {
            left.add(transformSegment(segments.first()))
        } else {
            left.addAll(segments.filter { it.pointerId == 0 }.map { transformSegment(it) })
            right.addAll(segments.filter { it.pointerId == 1 }.map { transformSegment(it) })
        }

        val fullContext = ngramContext?.fullContext
            ?.lineSequence()
            ?.lastOrNull()
            ?.splitToSequence(whitespaceRegex)
            ?.filter { it.isNotEmpty() }
            ?.toList()
            ?.takeLast(10)
            ?: emptyList()

        val decoder = getOrInitDecoder()

        // Slate: the context model only knows ~32k English words. A word it doesn't know (Hinglish,
        // names) as context throws it off, so give it only the words after the last one it doesn't know.
        // (Looked up after the decoder is set up, so the first swipe sees the right model.)
        val vocab = lmVocab(appliedLayoutInfo.lm)
        val wordsContext = if(vocab == null) fullContext else fullContext.takeLastWhile { lmKnows(vocab, it) }

        decoder.setContext(wordsContext)
        appliedTrieWeights = trieWeights

        val isMultiSwipe = (left.size + right.size) > 1
        val beamWidth = when {
            isMultiSwipe && !useHighBeam -> BeamValues.midBeam
            !useHighBeam -> BeamValues.shortBeam
            else -> BeamValues.highBeam
        }

        val topK = if(useHighBeam) 4 else 1

        // Slate: on the final result after some context, also decode without context. With context, the
        // model scores a word it doesn't know (e.g. "kya") so low that it drops out of the candidates.
        val checkWithoutContext = useHighBeam && vocab != null && wordFrequency != null && wordsContext.isNotEmpty()
        var noContextTop: String? = null
        val results = synchronized(BinaryDictionary.sTrieUsageLock) {
            if(appliedTries?.isEmpty() != false) {
                Log.e("SwipeDecoderDictionary", "Applied tries are blank! $appliedTries")
                return null
            }
            val withContext = decoder.recognize(
                 left.toTypedArray(), right.toTypedArray(),
                 topK = topK,
                 beamWidth = beamWidth,
                 trieWeights = trieWeights
            )
            if(checkWithoutContext) {
                // Only its top word is used: a narrower beam and one result keep this pass cheap
                // (the context is set again before every decode, so it isn't restored here)
                decoder.setContext(emptyList())
                noContextTop = decoder.recognize(
                    left.toTypedArray(), right.toTypedArray(),
                    topK = 1,
                    beamWidth = BeamValues.midBeam,
                    trieWeights = trieWeights
                ).maxByOrNull { it.score }?.word
            }
            withContext
        }

        // basically update it at end of swiping
        if(useHighBeam) appliedScoring.value = decoder.scoring

        if(BuildConfig.DEBUG || System.currentTimeMillis() < debugLogUntil) {
            Log.d("SwipeDecoderDictionary", "Beam width: ${beamWidth} (multiswipe=$isMultiSwipe useHighBeam=$useHighBeam)")
            Log.d("SwipeDecoderDictionary", "Timing: ${decoder.lastTiming()}")
            Log.d("SwipeDecoderDictionary", "Left = $left")
            Log.d("SwipeDecoderDictionary", "Right = $right")

            if(left.size == 1) {
                val lf = left.first()
                var lastT = 0
                val ls = (lf.x.zip(lf.y)).zip(lf.t.toList()).map { v ->
                    val x = (v.first.first * 100).roundToInt() / 100.0f
                    val y = (v.first.second * 1000).roundToInt() / 1000.0f
                    val t = v.second.toInt()

                    SwipePoiSer(x, y, t)
                }.filter {
                    if(it.t == 0 || (it.t - lastT) > 33) {
                        lastT = it.t
                        true
                    } else {
                        false
                    }
                }

                val ser = Json.encodeToString(SwipeSegSer.serializer(), SwipeSegSer(ls))
                Log.d("SwipeDecoderDictionary", "json = $ser")
            }

            Log.d("SwipeDecoderDictionary", "Context = $wordsContext")
            Log.d("SwipeDecoderDictionary", "curr scale is  ${appliedLayoutInfo.sx} ${appliedLayoutInfo.sy}")
            Log.d("SwipeDecoderDictionary", "curr offset is ${appliedLayoutInfo.ox} ${appliedLayoutInfo.oy}")
            Log.d("SwipeDecoderDictionary", "outputs = ${results.joinToString { "Word(\"${it.word}\", score=${it.score}, lm=${it.lmScore}, ctc=${it.ctcScore})" }}")
        }

        // Slate: on the final result, move a word the user keeps correcting to to the top
        // (SwipeLearning), and remember the candidates to see what the user ends up keeping.
        val sorted = results.sortedByDescending { it.score } // best first, as FUTO shows them
        val words = sorted.map { it.word }.toMutableList()
        val scores = sorted.map { it.score }.toMutableList()
        // Slate: without context, the top word is one of the user's own words that the context model
        // can't judge: trust that over the context-driven pick.
        noContextTop?.let { w ->
            // (not when it only differs by doubled letters, e.g. "tommorrow"/"tomorrow", "youu"/"you":
            // a swipe can't show those, so the usual spelling stays)
            if(words.isNotEmpty() && !w.equals(words[0], ignoreCase = true) &&
                    squeezeRepeats(w) != squeezeRepeats(words[0]) && vocab != null &&
                    wordFrequency != null && preferWithoutContext(w, vocab, wordFrequency)) {
                val top = scores[0]
                val i = words.indexOfFirst { it.equals(w, ignoreCase = true) }
                if(i > 0) { words.removeAt(i); scores.removeAt(i) }
                else if(words.size >= maxOf(topK, 1)) { words.removeAt(words.size - 1); scores.removeAt(scores.size - 1) }
                words.add(0, w)
                scores.add(0, top + 0.01f)
            }
        }
        var shownOrder = words.indices.toList()
        if(useHighBeam && words.isNotEmpty()) {
            val prevWord = fullContext.lastOrNull()
            shownOrder = SwipeLearning.rerank(words, prevWord)
            val ctxCopy = fullContext.toList()
            val leftCopy = left.toList()
            val rightCopy = right.toList()
            val wordsCopy = words.toList()
            val scoresCopy = scores.toList()
            SwipeLearning.onFinalResults(wordsCopy, shownOrder.map { words[it] }, prevWord) {
                traceJson(ctxCopy, wordsCopy, scoresCopy, leftCopy, rightCopy)
            }
        }
        val topScore = scores.firstOrNull()?.let { (it * 1000.0f + 10000.0f).toInt() } ?: 0

        val list = ArrayList<SuggestedWords.SuggestedWordInfo>(words.size)
        shownOrder.forEachIndexed { pos, idx ->
            val score = if(pos == 0 && idx != 0) topScore + 1 else (scores[idx] * 1000.0f + 10000.0f).toInt()
            list.add(SuggestedWords.SuggestedWordInfo(
                words[idx], "", score, SuggestedWords.SuggestedWordInfo.KIND_CORRECTION, this, 0, 0
            ).apply {
                mOriginatesFromSwipeModel = true
            })
        }

        return list
    }

    // ---- Slate: Hinglish / personal words vs the English-only context model ----------------------

    @Volatile private var lmVocabCache: Pair<String, Set<String>>? = null
    @Volatile private var lmVocabLoading: String? = null

    /**
     * The words the context model knows (its vocab.txt), or null when no context model is used or the
     * list is still loading. It loads on a background thread (~30-80 ms), never while swiping.
     */
    private fun lmVocab(lm: String): Set<String>? {
        if(lm.isEmpty()) return null
        lmVocabCache?.let { if(it.first == lm) return it.second }
        if(lmVocabLoading != lm) {
            lmVocabLoading = lm
            Thread({
                try {
                    val set = context.assets.open(vocabFor(lm)).bufferedReader().useLines { lines ->
                        lines.map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
                    }
                    lmVocabCache = lm to set
                } catch(e: Exception) {
                    Log.w("SwipeDecoderDictionary", "Couldn't read the context model's words", e)
                }
            }, "SlateLmVocab").apply { priority = Thread.MIN_PRIORITY }.start()
        }
        return null
    }

    private fun squeezeRepeats(word: String): String = buildString {
        word.lowercase(Locale.ROOT).forEach { if(isEmpty() || last() != it) append(it) }
    }

    private fun lmKnows(vocab: Set<String>, word: String): Boolean {
        if(word in vocab) return true
        val lower = word.lowercase(Locale.ROOT)
        return lower in vocab || lower.replaceFirstChar { it.titlecase(Locale.ROOT) } in vocab
    }

    /** A lowercase word the context model doesn't know but the dictionaries rate as common (the user's own words). */
    private fun preferWithoutContext(word: String, vocab: Set<String>, wordFrequency: (String) -> Int): Boolean =
        word.isNotEmpty() && word == word.lowercase(Locale.ROOT) && !lmKnows(vocab, word) &&
            wordFrequency(word) >= MIN_OWN_WORD_FREQUENCY

    // Slate: one swipe as JSON for the local replay log (points downsampled to <= 64 per segment)
    private fun segJson(seg: SwipeDecoder.SwipeSeg): String {
        val n = minOf(seg.x.size, seg.y.size, seg.t.size)
        if(n == 0) return "[]"
        val step = maxOf(1, (n + 63) / 64)
        val idx = ((0 until n step step).toList() + (n - 1)).distinct()
        return idx.joinToString(",", "[", "]") {
            String.format(Locale.ROOT, "[%.4f,%.4f,%.0f]", seg.x[it], seg.y[it], seg.t[it])
        }
    }

    private fun traceJson(ctx: List<String>, words: List<String>, scores: List<Float>,
                          left: List<SwipeDecoder.SwipeSeg>, right: List<SwipeDecoder.SwipeSeg>): String {
        fun strs(l: List<String>) = l.joinToString(",", "[", "]") { "\"" + SwipeLearning.esc(it) + "\"" }
        return "{\"time\":${System.currentTimeMillis()},\"layout\":\"" + SwipeLearning.esc(appliedLayoutInfo.letters.toString().take(60)) + "\"" +
            ",\"ctx\":" + strs(ctx) + ",\"cands\":" + strs(words) +
            ",\"scores\":" + scores.joinToString(",", "[", "]") { String.format(Locale.ROOT, "%.3f", it) } +
            ",\"left\":" + left.joinToString(",", "[", "]") { segJson(it) } +
            ",\"right\":" + right.joinToString(",", "[", "]") { segJson(it) }
    }

    data class PendingLayoutInfo(val layout: LayoutInfoForModel, val tries: List<Long>)
    private var pendingLayoutInfo: PendingLayoutInfo? = null
    private fun applyPendingLayoutInfo() {
        decoder?.let { d ->
            pendingLayoutInfo?.let { pend ->
                //Log.d("SwipeDecoderDictionary", "Applying layout info: $pend")
                d.setMode(
                    letters=pend.layout.letters,
                    cx=pend.layout.xs.toFloatArray(),
                    cy=pend.layout.ys.toFloatArray(),
                    tries=pend.tries.toLongArray(),
                    decoderPath=getFilePath(context, pend.layout.decoder),
                    lmModelPath=getFilePath(context, pend.layout.lm),
                    lmVocabPath=getFilePath(context, vocabFor(pend.layout.lm))
                )
                appliedScoring.value = d.scoring
                appliedLayoutInfo = pend.layout
                lmVocab(pend.layout.lm) // Slate: start loading the context model's word list early
                appliedTries = pend.tries.toLongArray()
            }
            pendingLayoutInfo = null
        }
    }

    fun updateKeyboard(pendingLayoutInfo: PendingLayoutInfo) {
        this.pendingLayoutInfo = pendingLayoutInfo
        applyPendingLayoutInfo()
    }

    override fun isInDictionary(word: String?): Boolean {
        return false
    }

    fun invalidateTries() {
        if(appliedTries?.isEmpty() != false) return
        decoder?.setMode(tries = emptyList<Long>().toLongArray())
        appliedTries = null
    }
}