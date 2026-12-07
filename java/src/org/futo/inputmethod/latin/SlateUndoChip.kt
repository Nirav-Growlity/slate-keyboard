package org.futo.inputmethod.latin

import org.futo.inputmethod.latin.SuggestedWords.SuggestedWordInfo

/**
 * Slate: right after autocorrect changes a word, the suggestion bar shows the word as typed with
 * an undo icon (left slot). Tapping it puts the typed word back and remembers it (KeptWords), the
 * same as pressing backspace right after the correction.
 */
object SlateUndoChip {
    /** Marks the chip apart from FUTO's other undo suggestion (restoring deleted selected text). */
    const val MARK = "\u0001slate-undo"

    @JvmStatic
    fun isChip(info: SuggestedWordInfo?): Boolean =
        info != null && info.mKindAndFlags == SuggestedWordInfo.KIND_UNDO && info.mPrevWordsContext == MARK

    @JvmStatic
    fun make(typedWord: String): SuggestedWordInfo =
        SuggestedWordInfo(typedWord, MARK, 0, SuggestedWordInfo.KIND_UNDO, null, 0, 0)

    /** [words] with the chip added, when the last word was autocorrected and can still be undone. */
    @JvmStatic
    fun addTo(words: SuggestedWords, typedWord: String?): SuggestedWords {
        if (typedWord.isNullOrEmpty() || words.isPunctuationSuggestions) return words
        if (words.mInputStyle == SuggestedWords.INPUT_STYLE_TAIL_BATCH
            || words.mInputStyle == SuggestedWords.INPUT_STYLE_UPDATE_BATCH) return words
        if (words.mSuggestedWordInfoList.any { it.mKindAndFlags == SuggestedWordInfo.KIND_UNDO }) return words
        val list = ArrayList(words.mSuggestedWordInfoList)
        list.add(make(typedWord))
        return SuggestedWords(list, words.mRawSuggestions, words.mTypedWordInfo, words.mTypedWordValid,
            words.mWillAutoCorrect, words.mIsObsoleteSuggestions, words.mInputStyle, words.mSequenceNumber,
            words.mHighlightedCandidate)
    }
}
