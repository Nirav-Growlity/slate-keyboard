package org.futo.inputmethod.latin

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.preference.PreferenceManager
import android.provider.Settings as SystemSettings
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked

/**
 * Slate: keyboard haptics built from the vibration motor's own short "primitives" (Android 11+),
 * the crisp clicks and ticks that a linear motor plays well, instead of switching the motor on for
 * a fixed number of milliseconds (which feels buzzy) or one generic tap for every key.
 *
 * Each kind of key and event has its own feel, so you can tell what happened without looking:
 *  - letters: a short crisp click            - space: a deeper, softer "thock"
 *  - delete: a light, sharp tick (lighter while held)
 *  - enter: a firm click with a small echo   - shift / layout keys: a small tick
 *  - long-press popup: a firm click           - spacebar cursor: fine ticks per step
 *  - a swiped word lands: a soft click
 *  - autocorrect changed your word: two quick rising ticks
 * Intensities follow Android's guidance: steps at least 1.4x apart, nothing louder than needed.
 * "Mechanical" adds a faint tick when the key is let go, like a real switch.
 * Phones without primitives fall back to the system's keyboard haptics.
 */
object SlateHaptics {
    const val PREF_STYLE = "pref_slate_haptic_style"
    const val PREF_STRENGTH = "pref_slate_haptic_strength"

    const val STYLE_CRISP = 0
    const val STYLE_MECHANICAL = 1
    const val STYLE_SOFT = 2
    const val STYLE_SYSTEM = 3
    const val STYLE_CLASSIC = 4 // FUTO's fixed-length vibration (the duration slider)

    private const val TAG = "SlateHaptics"

    enum class Kind { KEY, SPACE, DELETE, DELETE_REPEAT, ENTER, MODIFIER, RELEASE, LONG_PRESS, CURSOR, CURSOR_WORD, SWIPE_DONE, AUTOCORRECT, UI }

    private var vibrator: Vibrator? = null
    private var prefs: SharedPreferences? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var appContext: Context? = null

    @Volatile private var style = STYLE_CRISP
    @Volatile private var strength = 1.0f
    private var hasPrimitives = false
    private var hasLowTick = false
    private val cache = HashMap<Kind, VibrationEffect>()
    private var attributes: Any? = null

    @JvmStatic
    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        if (!app.isDirectBootUnlocked) return // settings aren't readable yet; try again later
        appContext = app
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        val v = vibrator
        if (v != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            hasPrimitives = v.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK,
                VibrationEffect.Composition.PRIMITIVE_TICK
            )
            hasLowTick = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        }
        @Suppress("DEPRECATION")
        val p = PreferenceManager.getDefaultSharedPreferences(app)
        prefs = p
        readPrefs(p)
        val l = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == PREF_STYLE || key == PREF_STRENGTH) readPrefs(sp)
        }
        listener = l // SharedPreferences only keeps a weak reference
        p.registerOnSharedPreferenceChangeListener(l)
    }

    private fun readPrefs(p: SharedPreferences) {
        style = p.getInt(PREF_STYLE, STYLE_CRISP)
        strength = (p.getInt(PREF_STRENGTH, 100) / 100f).coerceIn(0.2f, 2.0f)
        synchronized(cache) { cache.clear() }
    }

    /** True when Slate's own haptics are in use (else the old FUTO behaviour applies). */
    @JvmStatic
    fun handles(): Boolean = appContext != null && style != STYLE_CLASSIC

    @JvmStatic
    fun supportsRichHaptics(): Boolean = hasPrimitives

    @JvmStatic
    fun kindForCode(code: Int, repeatCount: Int): Kind = when (code) {
        Constants.CODE_SPACE -> Kind.SPACE
        Constants.CODE_DELETE -> if (repeatCount > 0) Kind.DELETE_REPEAT else Kind.DELETE
        Constants.CODE_ENTER -> Kind.ENTER
        Constants.CODE_SHIFT, Constants.CODE_CAPSLOCK, Constants.CODE_SWITCH_ALPHA_SYMBOL,
        Constants.CODE_SYMBOL_SHIFT, Constants.CODE_EMOJI, Constants.CODE_LANGUAGE_SWITCH -> Kind.MODIFIER
        Constants.CODE_OUTPUT_TEXT, Constants.CODE_TAB, Constants.CODE_UNSPECIFIED -> Kind.UI
        else -> if (repeatCount > 0) Kind.DELETE_REPEAT else Kind.KEY
    }

    /** A key was pressed (or a button in the keyboard's panels). */
    @JvmStatic
    fun key(view: View?, code: Int, repeatCount: Int) = play(view, kindForCode(code, repeatCount))

    @JvmStatic
    fun play(view: View?, kind: Kind) {
        if (style == STYLE_CLASSIC) return
        if (kind == Kind.RELEASE && style != STYLE_MECHANICAL) return
        if (style == STYLE_SYSTEM || !hasPrimitives) { system(view, kind); return }
        val v = vibrator ?: return
        val effect = synchronized(cache) { cache.getOrPut(kind) { build(kind) } }
        // The call into the vibrator service waits for an answer; never make a key press wait on it
        handler.post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    v.vibrate(effect, touchAttributes())
                } else {
                    v.vibrate(effect)
                }
            } catch (e: Exception) {
                Log.w(TAG, "vibrate failed", e)
            }
        }
    }

    // One high-priority thread plays all haptics, in order, off the keyboard's main thread
    private val handler: Handler by lazy {
        Handler(HandlerThread("SlateHaptics", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }.looper)
    }

    private fun touchAttributes(): VibrationAttributes {
        (attributes as? VibrationAttributes)?.let { return it }
        // Touch feedback follows the phone's "touch vibration" strength. If the person switched
        // system touch vibration off but turned keyboard vibration on, still vibrate.
        val touchOn = appContext?.let {
            try { SystemSettings.System.getInt(it.contentResolver, SystemSettings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0 } catch (e: Exception) { true }
        } ?: true
        val a = VibrationAttributes.createForUsage(
            if (touchOn) VibrationAttributes.USAGE_TOUCH else VibrationAttributes.USAGE_MEDIA)
        attributes = a
        return a
    }

    private fun s(base: Float): Float {
        val soft = if (style == STYLE_SOFT) 0.7f else 1f
        return (base * strength * soft).coerceIn(0f, 1f)
    }

    private fun build(kind: Kind): VibrationEffect {
        val c = VibrationEffect.startComposition()
        val click = VibrationEffect.Composition.PRIMITIVE_CLICK
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        // Deep, soft tick for space; a softer click where LOW_TICK isn't available
        val low = if (hasLowTick) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else click
        val soft = style == STYLE_SOFT
        when (kind) {
            Kind.KEY -> if (soft) c.addPrimitive(low, s(0.9f)) else c.addPrimitive(click, s(0.6f))
            Kind.SPACE -> c.addPrimitive(low, s(if (hasLowTick) 1.0f else 0.45f))
            Kind.DELETE -> c.addPrimitive(tick, s(0.8f))
            Kind.DELETE_REPEAT -> c.addPrimitive(tick, s(0.4f))
            Kind.ENTER -> { c.addPrimitive(click, s(0.85f)); c.addPrimitive(tick, s(0.45f), 45) }
            Kind.MODIFIER -> c.addPrimitive(tick, s(0.6f))
            Kind.RELEASE -> c.addPrimitive(low, s(if (hasLowTick) 0.5f else 0.2f))
            Kind.LONG_PRESS -> c.addPrimitive(click, s(0.8f))
            Kind.CURSOR -> c.addPrimitive(tick, s(0.3f))
            Kind.CURSOR_WORD -> c.addPrimitive(tick, s(0.55f))
            Kind.SWIPE_DONE -> c.addPrimitive(click, s(0.45f))
            Kind.AUTOCORRECT -> { c.addPrimitive(tick, s(0.4f)); c.addPrimitive(tick, s(0.7f), 55) }
            Kind.UI -> c.addPrimitive(click, s(0.5f))
        }
        return c.compose()
    }

    private fun system(view: View?, kind: Kind) {
        val target = view ?: return
        val constant = when (kind) {
            Kind.KEY, Kind.SPACE, Kind.DELETE, Kind.ENTER, Kind.MODIFIER, Kind.UI -> HapticFeedbackConstants.KEYBOARD_TAP
            Kind.DELETE_REPEAT, Kind.CURSOR -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) HapticFeedbackConstants.TEXT_HANDLE_MOVE else return
            Kind.CURSOR_WORD -> HapticFeedbackConstants.KEYBOARD_TAP
            Kind.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
            Kind.SWIPE_DONE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) HapticFeedbackConstants.VIRTUAL_KEY_RELEASE else return
            Kind.AUTOCORRECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else return
            Kind.RELEASE -> return
        }
        target.performHapticFeedback(constant)
    }
}
