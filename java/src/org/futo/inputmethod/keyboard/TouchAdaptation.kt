package org.futo.inputmethod.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.preference.PreferenceManager
import org.futo.inputmethod.latin.common.InputPointers
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Slate: learns where this person actually taps on each letter row and moves the touch point by
 * that much before it is matched to a key (like Gboard's adaptive key targets).
 *
 * Most people tap a little below the middle of a key, more so on the lower rows. The offset per
 * row starts from the touch data AOSP measured for this (touch_position_correction_data_holo) and
 * is then learned from finished words: every letter of a committed word tells us how far the tap
 * was from the middle of the key that was meant. Only the vertical offset is learned, it is capped
 * at [MAX_DY] of a key height, and the space/number rows are never moved.
 *
 * Main thread only (key detection and word commits both run there).
 */
object TouchAdaptation {
    /** Default SharedPreferences key of the on/off setting. */
    const val PREF_ENABLED = "pref_slate_learn_touch"

    private const val PREFS = "slate_touch_model"
    private const val ROWS = 4
    /** AOSP holo touch data, correctionY per row (fraction of key height, + = below the middle). */
    private val PRIOR_DY = floatArrayOf(0.0f, 0.038f, 0.088f, 0.088f)
    /** The prior counts as this many taps. */
    private const val PRIOR_WEIGHT = 20f
    /** Running mean over roughly the last this many taps per row. */
    private const val WINDOW = 300f
    private const val MAX_DY = 0.3f
    /** Taps further than this from the meant key's middle are a different key, not an offset. */
    private const val OUTLIER = 0.8f
    private const val SAVE_EVERY = 25

    @Volatile
    @JvmStatic
    var enabled = true
        private set

    private val dy = PRIOR_DY.copyOf()
    private val count = FloatArray(ROWS)
    private var prefs: SharedPreferences? = null
    private var unsaved = 0
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    @JvmStatic
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        for (i in 0 until ROWS) {
            dy[i] = p.getFloat("dy$i", PRIOR_DY[i]).coerceIn(-MAX_DY, MAX_DY)
            count[i] = p.getFloat("n$i", 0f)
        }
        @Suppress("DEPRECATION")
        val defaults = PreferenceManager.getDefaultSharedPreferences(app)
        enabled = defaults.getBoolean(PREF_ENABLED, true)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == PREF_ENABLED) enabled = sp.getBoolean(PREF_ENABLED, true)
        }
        prefListener = listener // SharedPreferences only keeps a weak reference
        defaults.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Forget what was learned (back to the AOSP starting point). */
    @JvmStatic
    fun reset(context: Context) {
        init(context)
        for (i in 0 until ROWS) {
            dy[i] = PRIOR_DY[i]
            count[i] = 0f
        }
        unsaved = 0
        prefs?.edit()?.clear()?.apply()
    }

    // ---- letter rows of a keyboard (cached for the last keyboard) ------------------------------

    private class Rows(val tops: IntArray, val bottoms: IntArray) {
        fun rowAt(y: Int): Int {
            for (i in tops.indices) if (y >= tops[i] && y < bottoms[i]) return i
            return -1
        }

        fun rowOfTop(top: Int): Int = tops.indexOf(top)
    }

    private var cachedKeyboard: WeakReference<Keyboard>? = null
    private var cachedRows: Rows? = null

    private fun isLetter(code: Int) = (code in 'a'.code..'z'.code) || (code in 'A'.code..'Z'.code)

    private fun rowsFor(keyboard: Keyboard): Rows? {
        if (cachedKeyboard?.get() === keyboard) return cachedRows
        val byTop = sortedMapOf<Int, Int>()
        var letters = 0
        for (key in keyboard.sortedKeys) {
            if (!isLetter(key.code)) continue
            letters++
            val hb = key.hitBox
            byTop[hb.top] = maxOf(byTop[hb.top] ?: hb.bottom, hb.bottom)
        }
        // Only Latin letter layouts with a normal row structure
        val rows = if (letters >= 20 && byTop.size in 2..ROWS) {
            Rows(byTop.keys.toIntArray(), byTop.values.toIntArray())
        } else null
        cachedKeyboard = WeakReference(keyboard)
        cachedRows = rows
        return rows
    }

    // ---- applying ------------------------------------------------------------------------------

    /** [y] in keyboard coordinates, moved by the learned offset of the letter row it falls in. */
    @JvmStatic
    fun adjustY(keyboard: Keyboard?, y: Int): Int {
        if (!enabled || keyboard == null || !keyboard.mId.isAlphabetKeyboard) return y
        val rows = rowsFor(keyboard) ?: return y
        val row = rows.rowAt(y)
        if (row < 0) return y
        val height = rows.bottoms[row] - rows.tops[row]
        val moved = y - (dy[min(row, ROWS - 1)] * height).roundToInt()
        // Never move a tap off the letter rows (above the keyboard or onto the space row)
        return moved.coerceIn(rows.tops[0], rows.bottoms[rows.bottoms.size - 1] - 1)
    }

    // ---- learning ------------------------------------------------------------------------------

    /**
     * Learn from a word that was just committed. [pointers] are the (already adjusted) tap
     * positions of [typed]; [committed] is what ended up in the text (the typed word or its
     * correction). Only plain letter words typed key by key are used.
     */
    @JvmStatic
    fun learn(keyboard: Keyboard?, pointers: InputPointers, typed: String, committed: String) {
        if (!enabled || keyboard == null || !keyboard.mId.isAlphabetKeyboard) return
        val len = committed.length
        if (len < 2 || typed.length != len || pointers.pointerSize < len) return
        for (c in committed) if (!isLetter(c.code)) return
        val rows = rowsFor(keyboard) ?: return
        val xs = pointers.xCoordinates
        val ys = pointers.yCoordinates
        for (i in 0 until len) {
            if (xs[i] < 0 || ys[i] < 0) continue
            val c = committed[i]
            val key = keyboard.getKey(c.lowercaseChar().code)
                ?: keyboard.getKey(c.uppercaseChar().code) ?: continue
            val hb = key.hitBox
            if (hb.width() <= 0 || hb.height() <= 0) continue
            val row = rows.rowOfTop(hb.top)
            if (row < 0) continue
            val rx = (xs[i] - hb.exactCenterX()) / hb.width()
            val ry = (ys[i] - hb.exactCenterY()) / hb.height()
            if (abs(rx) > OUTLIER || abs(ry) > OUTLIER) continue
            val r = min(row, ROWS - 1)
            // The taps were already moved by dy, so ry is what is still off: nudge dy by it.
            val weight = 1f / (min(count[r], WINDOW) + PRIOR_WEIGHT)
            dy[r] = (dy[r] + ry * weight).coerceIn(-MAX_DY, MAX_DY)
            count[r] = min(count[r] + 1f, 1_000_000f)
            unsaved++
        }
        if (unsaved >= SAVE_EVERY) save()
    }

    private fun save() {
        val p = prefs ?: return
        unsaved = 0
        p.edit().apply {
            for (i in 0 until ROWS) {
                putFloat("dy$i", dy[i])
                putFloat("n$i", count[i])
            }
        }.apply()
    }

    /** Learned offsets, for the settings screen: (row offset as % of key height, taps learned). */
    @JvmStatic
    fun summary(): List<Pair<Int, Int>> = (0 until 3).map { (dy[it] * 100).roundToInt() to count[it].toInt() }
}
