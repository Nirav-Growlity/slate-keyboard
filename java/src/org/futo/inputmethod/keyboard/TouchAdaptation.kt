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
 * Slate: a personal touch model (adaptive key targets), modelled on Gboard's spatial model
 * personalization (Sivek & Riley 2022, "Spatial model personalization in Gboard") and Yin et al.
 * 2013 (per-user, per-key touch offsets).
 *
 * For every letter key we learn where this person's taps land relative to the key's middle
 * (dx, dy in key widths/heights). It is hierarchical:
 *  - a per-row vertical offset, seeded from the touch data AOSP measured
 *    (touch_position_correction_data_holo: taps land lower on lower rows), learned from all taps
 *    on that row;
 *  - a per-key deviation on top of it (x and y), shrunk towards the row while a key has few taps.
 *
 * Applying: the key centres are moved by their offsets, the tap is matched against the moved
 * centres (the tap itself is never used shifted to pick the key, so there is no circularity),
 * and the tap is then moved by the offsets of the two closest keys (blended by distance, so
 * nothing jumps at key borders). Key detection and both decoders (the transformer LM's tap
 * mixtures and the dictionary decoder) then see the corrected position.
 *
 * Learning uses only words committed exactly as typed (no autocorrect, no other suggestion), so
 * every tap is labelled with the key the person really meant. Taps on non-letter keys and on the
 * space/number rows are never moved. Main thread only.
 */
object TouchAdaptation {
    /** Default SharedPreferences key of the on/off setting. */
    const val PREF_ENABLED = "pref_slate_learn_touch"

    private const val PREFS = "slate_touch_model"
    private const val ROWS = 4
    /** AOSP holo touch data, correctionY per row (fraction of key height, + = below the middle). */
    private val PRIOR_DY = floatArrayOf(0.0f, 0.038f, 0.088f, 0.088f)

    /** The row prior counts as this many taps. */
    private const val ROW_PRIOR_WEIGHT = 20f
    /** Running mean over roughly the last this many taps per row. */
    private const val ROW_WINDOW = 300f
    /** A key's own offset needs about this many taps to count as much as its row (Yin et al.: ~55). */
    private const val KEY_SHRINK = 40f
    /** Running mean over roughly the last this many taps per key. */
    private const val KEY_WINDOW = 120f

    private const val MAX_ROW_DY = 0.3f
    private const val MAX_KEY_DEV = 0.25f
    private const val MAX_DX = 0.25f
    private const val MAX_DY = 0.35f
    /** Taps further than this from the meant key's middle are a different key, not an offset. */
    private const val OUTLIER = 0.8f
    private const val SAVE_EVERY = 25

    @Volatile
    @JvmStatic
    var enabled = true
        private set

    private val rowDy = PRIOR_DY.copyOf()
    private val rowCount = FloatArray(ROWS)
    // Per letter a..z: deviation from the row (key units) and tap count
    private val keyDx = FloatArray(26)
    private val keyDy = FloatArray(26)
    private val keyCount = FloatArray(26)
    private var prefs: SharedPreferences? = null
    private var unsaved = 0
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Re-reads the saved touch model (after a backup is restored). */
    @JvmStatic
    @Synchronized
    fun reload(context: Context) {
        prefs = null
        unsaved = 0
        PRIOR_DY.copyInto(rowDy)
        rowCount.fill(0f); keyDx.fill(0f); keyDy.fill(0f); keyCount.fill(0f)
        cacheValid = false
        init(context)
    }

    @JvmStatic
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        for (i in 0 until ROWS) {
            rowDy[i] = p.getFloat("dy$i", PRIOR_DY[i]).coerceIn(-MAX_ROW_DY, MAX_ROW_DY)
            rowCount[i] = p.getFloat("n$i", 0f)
        }
        p.getString("keys", null)?.split(';')?.forEach { entry ->
            val parts = entry.split(',')
            if (parts.size == 4 && parts[0].length == 1) {
                val k = parts[0][0] - 'a'
                if (k in 0 until 26) {
                    keyDx[k] = parts[1].toFloatOrNull()?.coerceIn(-MAX_KEY_DEV, MAX_KEY_DEV) ?: 0f
                    keyDy[k] = parts[2].toFloatOrNull()?.coerceIn(-MAX_KEY_DEV, MAX_KEY_DEV) ?: 0f
                    keyCount[k] = parts[3].toFloatOrNull() ?: 0f
                }
            }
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
            rowDy[i] = PRIOR_DY[i]
            rowCount[i] = 0f
        }
        keyDx.fill(0f); keyDy.fill(0f); keyCount.fill(0f)
        unsaved = 0
        cacheValid = false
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

    private fun letterIndex(code: Int): Int = when (code) {
        in 'a'.code..'z'.code -> code - 'a'.code
        in 'A'.code..'Z'.code -> code - 'A'.code
        else -> -1
    }

    private fun rowsFor(keyboard: Keyboard): Rows? {
        if (cachedKeyboard?.get() === keyboard) return cachedRows
        val byTop = sortedMapOf<Int, Int>()
        var letters = 0
        for (key in keyboard.sortedKeys) {
            if (letterIndex(key.code) < 0) continue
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
        cacheValid = false
        return rows
    }

    /** Offset of key [k] on [row] in key units: row offset plus the key's own deviation. */
    private fun offsetX(k: Int): Float = keyDx[k].coerceIn(-MAX_DX, MAX_DX)
    private fun offsetY(k: Int, row: Int): Float =
        (rowDy[min(row, ROWS - 1)] + keyDy[k]).coerceIn(-MAX_DY, MAX_DY)

    // ---- applying ------------------------------------------------------------------------------

    // The same tap is asked for its x and its y separately; remember the last answer.
    private var cacheValid = false
    private var cacheX = 0
    private var cacheY = 0
    private var cacheOutX = 0
    private var cacheOutY = 0
    private var cacheKeyboard: Keyboard? = null

    /** [x] in keyboard coordinates, corrected for this person's tap offset (see class doc). */
    @JvmStatic
    fun adjustX(keyboard: Keyboard?, x: Int, y: Int): Int {
        adjust(keyboard, x, y)
        return cacheOutX
    }

    /** [y] in keyboard coordinates, corrected for this person's tap offset (see class doc). */
    @JvmStatic
    fun adjustY(keyboard: Keyboard?, x: Int, y: Int): Int {
        adjust(keyboard, x, y)
        return cacheOutY
    }

    private fun adjust(keyboard: Keyboard?, x: Int, y: Int) {
        if (cacheValid && cacheKeyboard === keyboard && cacheX == x && cacheY == y) return
        cacheValid = true; cacheKeyboard = keyboard; cacheX = x; cacheY = y
        cacheOutX = x; cacheOutY = y
        if (!enabled || keyboard == null || !keyboard.mId.isAlphabetKeyboard) return
        val rows = rowsFor(keyboard) ?: return
        if (rows.rowAt(y) < 0) return // space row, number row, outside: never moved

        // Find the two letter keys whose moved centres are closest to the tap
        var best1: Key? = null; var d1 = Float.MAX_VALUE; var ox1 = 0f; var oy1 = 0f
        var best2: Key? = null; var d2 = Float.MAX_VALUE; var ox2 = 0f; var oy2 = 0f
        for (key in keyboard.getNearestKeys(x, y)) {
            val k = letterIndex(key.code)
            if (k < 0) {
                // A tap right on shift, backspace, comma... is left alone
                if (key.isOnKey(x, y) && !key.isSpacer) return
                continue
            }
            val hb = key.hitBox
            val w = hb.width().toFloat(); val h = hb.height().toFloat()
            if (w <= 0f || h <= 0f) continue
            val row = rows.rowOfTop(hb.top)
            if (row < 0) continue
            val ox = offsetX(k); val oy = offsetY(k, row)
            val nx = (x - (hb.exactCenterX() + ox * w)) / w
            val ny = (y - (hb.exactCenterY() + oy * h)) / h
            val d = nx * nx + ny * ny
            if (d < d1) {
                best2 = best1; d2 = d1; ox2 = ox1; oy2 = oy1
                best1 = key; d1 = d; ox1 = ox; oy1 = oy
            } else if (d < d2) {
                best2 = key; d2 = d; ox2 = ox; oy2 = oy
            }
        }
        val key = best1 ?: return
        var ox = ox1; var oy = oy1
        if (best2 != null) {
            // Blend so the correction changes smoothly between neighbouring keys
            val w1 = 1f / (d1 + 0.05f); val w2 = 1f / (d2 + 0.05f)
            ox = (ox1 * w1 + ox2 * w2) / (w1 + w2)
            oy = (oy1 * w1 + oy2 * w2) / (w1 + w2)
        }
        val hb = key.hitBox
        cacheOutX = (x - ox * hb.width()).roundToInt().coerceIn(0, maxOf(0, keyboard.mOccupiedWidth - 1))
        // Never move a tap off the letter rows (above the keyboard or onto the space row)
        cacheOutY = (y - oy * hb.height()).roundToInt()
            .coerceIn(rows.tops[0], rows.bottoms[rows.bottoms.size - 1] - 1)
    }

    // ---- learning ------------------------------------------------------------------------------

    /**
     * Learn from a word that was just committed. [pointers] are the (already corrected) tap
     * positions of [typed]; [committed] is what ended up in the text. Only words committed exactly
     * as typed, letters only, typed key by key, are used: then each tap's meant key is known.
     */
    @JvmStatic
    fun learn(keyboard: Keyboard?, pointers: InputPointers, typed: String, committed: String) {
        if (!enabled || keyboard == null || !keyboard.mId.isAlphabetKeyboard) return
        val len = committed.length
        if (len < 2 || typed != committed || pointers.pointerSize < len) return
        for (c in committed) if (letterIndex(c.code) < 0) return
        val rows = rowsFor(keyboard) ?: return
        val xs = pointers.xCoordinates
        val ys = pointers.yCoordinates
        for (i in 0 until len) {
            if (xs[i] < 0 || ys[i] < 0) continue
            val c = committed[i]
            val k = letterIndex(c.code)
            val key = keyboard.getKey(c.lowercaseChar().code)
                ?: keyboard.getKey(c.uppercaseChar().code) ?: continue
            val hb = key.hitBox
            if (hb.width() <= 0 || hb.height() <= 0) continue
            val row = rows.rowOfTop(hb.top)
            if (row < 0) continue
            // What is still off after the correction that was applied to this tap
            val rx = (xs[i] - hb.exactCenterX()) / hb.width()
            val ry = (ys[i] - hb.exactCenterY()) / hb.height()
            if (abs(rx) > OUTLIER || abs(ry) > OUTLIER) continue
            val r = min(row, ROWS - 1)
            val rowRate = 1f / (min(rowCount[r], ROW_WINDOW) + ROW_PRIOR_WEIGHT)
            rowDy[r] = (rowDy[r] + ry * rowRate).coerceIn(-MAX_ROW_DY, MAX_ROW_DY)
            rowCount[r] = min(rowCount[r] + 1f, 1_000_000f)
            // The key's own deviation: slow at first (shrunk towards the row), then a running mean
            val keyRate = 1f / (min(keyCount[k], KEY_WINDOW) + KEY_SHRINK)
            keyDx[k] = (keyDx[k] + rx * keyRate).coerceIn(-MAX_KEY_DEV, MAX_KEY_DEV)
            keyDy[k] = (keyDy[k] + ry * keyRate).coerceIn(-MAX_KEY_DEV, MAX_KEY_DEV)
            keyCount[k] = min(keyCount[k] + 1f, 1_000_000f)
            unsaved++
        }
        cacheValid = false
        if (unsaved >= SAVE_EVERY) save()
    }

    private fun save() {
        val p = prefs ?: return
        unsaved = 0
        p.edit().apply {
            for (i in 0 until ROWS) {
                putFloat("dy$i", rowDy[i])
                putFloat("n$i", rowCount[i])
            }
            putString("keys", (0 until 26).joinToString(";") { k ->
                "${'a' + k},${keyDx[k]},${keyDy[k]},${keyCount[k]}"
            })
        }.apply()
    }

    /** Taps learned so far (for the settings screen). */
    @JvmStatic
    fun tapsLearned(): Int = rowCount.sum().toInt()
}
