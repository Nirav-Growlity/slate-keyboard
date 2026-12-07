package org.futo.inputmethod.latin.xlm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.util.Log
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.futo.inputmethod.latin.uix.isDirectBootUnlocked
import org.futo.inputmethod.latin.utils.JniUtils
import java.io.File
import java.util.Locale

/**
 * Slate: the personal language model keeps learning from what you type, on the phone.
 *
 * FUTO switched its on-device fine-tuning off (it overwrote the model in place, had no backup and
 * could crash the keyboard). This brings it back with guard rails:
 *  - The keyboard logs committed words (with the few words before them) only in apps on the AI
 *    allowlist and only in fields that allow learning (no passwords, no incognito). The log lives
 *    in the app's private files, keeps the last [LOG_MAX] entries / [LOG_MAX_AGE_DAYS] days.
 *  - Training runs in its own process (":train") as a JobScheduler job while the phone is
 *    charging, idle and not low on battery, at most about once a day. A crash there can't take
 *    the keyboard down; if the system stops the job, the process simply exits.
 *  - Every run starts from a clean copy of the model you imported ("base"), and trains on the
 *    whole log, so repeated runs don't pile up rounding errors.
 *  - The new model is checked on 10% of the log it didn't train on (next-word hits in the top 3)
 *    against the current model. It is only used if it is at least as good; the old model is kept
 *    as a backup ("Restore previous model").
 *  - It replaces the model file with a rename (atomic), and the keyboard reloads it on the next
 *    text field.
 */
object SlateTraining {
    private const val TAG = "SlateTraining"
    const val JOB_ID_PERIODIC = 15782791
    const val JOB_ID_NOW = 15782792

    const val LOG_MAX = 6000
    const val LOG_MAX_AGE_DAYS = 120L
    /** Fewer logged words than this: not worth training yet. */
    const val MIN_ENTRIES = 300
    /** New logged words needed since the last run before training again. */
    const val MIN_NEW_ENTRIES = 100

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun dir(context: Context): File = File(context.filesDir, "slate-training").apply { if (!isDirectory) mkdirs() }
    fun logFile(context: Context) = File(dir(context), "typing-log.json")
    private fun targetFile(context: Context) = File(dir(context), "target.json")
    private fun statusFile(context: Context) = File(dir(context), "status.json")
    private fun baseFile(context: Context) = File(dir(context), "base.gguf")
    private fun baseSourceFile(context: Context) = File(dir(context), "base.src")
    private fun writtenStampFile(context: Context) = File(dir(context), "written.stamp")
    fun backupFile(context: Context) = File(dir(context), "previous.gguf")
    private fun backupTargetFile(context: Context) = File(dir(context), "previous.target")
    private fun loraFile(context: Context) = File(dir(context), "adapter.bin")

    private fun stamp(file: File) = "${file.absolutePath}|${file.length()}|${file.lastModified()}"

    // ---- the typing log (written by the keyboard process) -----------------------------------

    fun loadLog(context: Context): List<HistoryLogForTraining> {
        if (!context.isDirectBootUnlocked) return emptyList()
        return try {
            val f = logFile(context)
            if (!f.exists()) emptyList() else json.decodeFromString<List<HistoryLogForTraining>>(f.readText())
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the typing log", e)
            emptyList()
        }
    }

    /** Writes [log] (trimmed to the limits) atomically. Call off the main thread. */
    fun saveLog(context: Context, log: List<HistoryLogForTraining>) {
        if (!context.isDirectBootUnlocked) return
        try {
            val f = logFile(context)
            if (log.isEmpty()) { f.delete(); return }
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(json.encodeToString(trimLog(log)))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't save the typing log", e)
        }
    }

    // One thread for log writes: keeps them in order and isn't cancelled when the keyboard closes
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
    fun inBackground(task: () -> Unit) {
        writer.execute { try { task() } catch (e: Exception) { Log.w(TAG, "Log write failed", e) } }
    }

    fun trimLog(log: List<HistoryLogForTraining>): List<HistoryLogForTraining> {
        val oldest = System.currentTimeMillis() / 1000 - LOG_MAX_AGE_DAYS * 24 * 3600
        return log.filter { it.timeStamp <= 0 || it.timeStamp >= oldest }.takeLast(LOG_MAX)
    }

    fun deleteLog(context: Context) {
        logFile(context).delete()
    }

    // ---- which model to train (written by the keyboard when it loads a model) ----------------

    @Serializable
    data class Target(val language: String, val path: String)

    fun writeTarget(context: Context, language: String, model: File) {
        try {
            val t = json.encodeToString(Target(language, model.absolutePath))
            val f = targetFile(context)
            if (!f.exists() || f.readText() != t) f.writeText(t)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't write the training target", e)
        }
    }

    private fun readTarget(context: Context): Target? = try {
        json.decodeFromString<Target>(targetFile(context).readText())
    } catch (e: Exception) { null }

    // ---- status (read by the settings screen) -------------------------------------------------

    @Serializable
    data class Status(
        val running: Boolean = false,
        val startedAt: Long = 0,
        val lastRun: Long = 0,
        val result: String = "",
        val detail: String = "",
        val lastTrainedEntries: Int = 0,
        val runs: Int = 0,
        val improvements: Int = 0,
    )

    fun readStatus(context: Context): Status = try {
        json.decodeFromString<Status>(statusFile(context).readText())
    } catch (e: Exception) { Status() }

    private fun writeStatus(context: Context, s: Status) {
        try { statusFile(context).writeText(json.encodeToString(s)) } catch (e: Exception) { }
    }

    // ---- scheduling ---------------------------------------------------------------------------

    /** Daily training while charging + idle. Safe to call often. */
    fun schedule(context: Context) {
        try {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(JOB_ID_PERIODIC) != null) return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID_PERIODIC, ComponentName(context, SlateTrainingJobService::class.java))
                    .setPeriodic(24L * 60 * 60 * 1000)
                    .setRequiresCharging(true)
                    .setRequiresDeviceIdle(true)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .build()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't schedule training", e)
        }
    }

    fun cancel(context: Context) {
        try {
            context.getSystemService(JobScheduler::class.java)?.apply {
                cancel(JOB_ID_PERIODIC); cancel(JOB_ID_NOW)
            }
        } catch (e: Exception) { }
    }

    /** "Train now" from settings: runs soon, even if not charging (battery must not be low). */
    fun trainNow(context: Context) {
        try {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            scheduler.schedule(
                JobInfo.Builder(JOB_ID_NOW, ComponentName(context, SlateTrainingJobService::class.java))
                    .setRequiresBatteryNotLow(true)
                    .setOverrideDeadline(5_000)
                    .build()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start training", e)
        }
    }

    // ---- restoring ----------------------------------------------------------------------------

    /** Puts the model from before the last training back. Returns false when there is none. */
    fun restorePrevious(context: Context): Boolean {
        val s = readStatus(context)
        if (s.running && System.currentTimeMillis() - s.startedAt < 60 * 60 * 1000L) return false
        val backup = backupFile(context)
        val path = try { backupTargetFile(context).readText() } catch (e: Exception) { return false }
        val model = File(path)
        if (!backup.exists() || !model.parentFile!!.isDirectory) return false
        val tmp = File(model.parentFile, model.name + ".restore")
        backup.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(model)) { tmp.delete(); return false }
        backup.delete()
        // The restored file is "ours": don't treat it as a newly imported model
        writtenStampFile(context).writeText(stamp(model))
        writeStatus(context, readStatus(context).copy(result = "restored", detail = "Put back the model from before the last training", lastRun = System.currentTimeMillis()))
        return true
    }

    // ---- the training run (in the :train process) ---------------------------------------------

    fun run(context: Context, manual: Boolean) {
        val status = readStatus(context)
        fun finish(result: String, detail: String, trained: Int = status.lastTrainedEntries, improved: Boolean = false) {
            writeStatus(context, status.copy(
                running = false, lastRun = System.currentTimeMillis(), result = result, detail = detail,
                lastTrainedEntries = trained, runs = status.runs + 1,
                improvements = status.improvements + if (improved) 1 else 0
            ))
            Log.i(TAG, "Training: $result ($detail)")
        }

        if (!context.isDirectBootUnlocked) return
        JniUtils.loadNativeLibrary()
        val target = readTarget(context) ?: return finish("skipped", "No model has been used for typing yet")
        val model = File(target.path)
        if (!model.isFile) return finish("skipped", "The model file is missing")

        val log = loadLog(context).filter { it.locale == target.language }
        if (log.size < MIN_ENTRIES) {
            return finish("waiting", "Learned from ${log.size} of the first $MIN_ENTRIES words so far")
        }
        if (!manual && log.size - status.lastTrainedEntries < MIN_NEW_ENTRIES && log.size < LOG_MAX) {
            return finish("waiting", "Waiting for more new words (${log.size - status.lastTrainedEntries} since last time)")
        }

        writeStatus(context, status.copy(running = true, startedAt = System.currentTimeMillis()))

        // A clean base: the model as it was before any training on the phone. If the model file
        // isn't the one we wrote last (a new import, or another model chosen), start over from it.
        val base = baseFile(context)
        val written = try { writtenStampFile(context).readText() } catch (e: Exception) { "" }
        val baseSource = try { baseSourceFile(context).readText() } catch (e: Exception) { "" }
        if (!base.isFile || (stamp(model) != written && stamp(model) != baseSource)) {
            model.copyTo(base, overwrite = true)
            baseSourceFile(context).writeText(stamp(model))
        }

        // Hold out every 10th entry (stable) to check the result
        val (heldOut, train) = log.partition { (it.key.hashCode() and 0x7fffffff) % 10 == 0 }
        val evalSet = heldOut.filter { it.ngramContext.isNotBlank() && it.committedWord.isNotBlank() }.takeLast(300)
        if (evalSet.size < 20) return finish("waiting", "Not enough words yet to check a new model")

        val examples = trainingExamples(train)
        if (examples.isEmpty()) return finish("waiting", "Not enough words yet")

        val out = File(model.parentFile, model.name + ".new") // not *.gguf, so it never shows up as a model
        out.delete(); loraFile(context).delete()
        try {
            val trainer = AdapterTrainerBuilder(base.absolutePath, loraFile(context).absolutePath, out.absolutePath)
                .apply { setWeight(0.75f); addExamples(examples) }
                .loadAndPrepare()
            try {
                runBlocking { trainer.train() }
            } finally {
                trainer.close()
            }
        } catch (e: InadequateDataException) {
            out.delete()
            return finish("waiting", "Not enough words yet")
        } catch (e: Exception) {
            out.delete()
            return finish("error", "Training failed: ${e.message}")
        }
        loraFile(context).delete()

        if (!out.isFile || out.length() < 1_000_000 || ModelInfoLoader(out, out.nameWithoutExtension).loadDetails() == null) {
            out.delete()
            return finish("error", "Training didn't produce a usable model")
        }

        // Check: next-word hits (top 3) on words it didn't train on, current vs new
        val before = score(context, model, target.language, evalSet)
        val after = score(context, out, target.language, evalSet)
        if (after < 0) {
            out.delete()
            return finish("error", "The new model didn't load")
        }
        val pct = { hits: Int -> "%.1f%%".format(Locale.ROOT, 100f * hits / evalSet.size) }
        if (after < before) {
            out.delete()
            return finish("kept", "Kept the current model: the new one guessed ${pct(after)} of your next words vs ${pct(before)}", trained = log.size)
        }

        // Swap in: back up the current model, then replace it with an atomic rename
        try {
            model.copyTo(backupFile(context), overwrite = true)
            backupTargetFile(context).writeText(model.absolutePath)
        } catch (e: Exception) {
            out.delete()
            return finish("error", "Couldn't back up the current model")
        }
        if (!out.renameTo(model)) {
            out.delete()
            return finish("error", "Couldn't replace the model file")
        }
        writtenStampFile(context).writeText(stamp(model))
        finish("improved", "Trained on ${train.size} words; guesses your next word ${pct(after)} of the time (was ${pct(before)})", trained = log.size, improved = true)
    }

    /** Top-3 next-word hits of [modelFile] on [set], or -1 when it doesn't load. */
    private fun score(context: Context, modelFile: File, language: String, set: List<HistoryLogForTraining>): Int {
        val lm = LanguageModel(context, null, ModelInfoLoader(modelFile, modelFile.nameWithoutExtension), Locale(language))
        return try {
            if (!lm.evalOpen()) return -1
            set.count { entry ->
                val want = entry.committedWord.trim().lowercase(Locale.ROOT)
                lm.evalPredictNext(entry.ngramContext, 3).any { it.lowercase(Locale.ROOT) == want }
            }
        } catch (e: Exception) {
            -1
        } finally {
            lm.evalClose()
        }
    }

    /** FUTO's training data recipe (formerly in TrainingWorker): words in context plus typo examples. */
    fun trainingExamples(data: List<HistoryLogForTraining>): List<String> = data.flatMap { entry ->
        val ctx = entry.ngramContext
        val word = entry.committedWord
        if (entry.misspelledWord != null) {
            when (entry.importance) {
                3 -> listOf(64.0f, 16.0f, 4.0f, 1.0f, 0.8f).flatMap { c ->
                    (0 until 4).map { TrainingDataGenerator.concatWordMisspelling(ctx, word, c) }
                }
                1 -> List(4) { TrainingDataGenerator.concatFormatWordMisspelling(ctx, entry.misspelledWord, word) } +
                        List(2) { TrainingDataGenerator.concatWordMisspelling(ctx, word, 1.0f) } +
                        List(2) { TrainingDataGenerator.concatWordMisspelling(ctx, word, 0.6f) }
                else -> listOf(
                    TrainingDataGenerator.concatFormatWordMisspelling(ctx, entry.misspelledWord, word),
                    TrainingDataGenerator.concatWordMisspelling(ctx, word, 1.0f)
                )
            }
        } else {
            listOf(
                ctx.trim() + " " + word,
                TrainingDataGenerator.concatWordMisspelling(ctx, word, 4.0f),
                TrainingDataGenerator.concatWordMisspelling(ctx, word, 1.0f)
            )
        }
    }.map { it.trim() }.filter { it.isNotEmpty() }
}

/** Runs [SlateTraining.run] in the ":train" process (see the manifest). */
class SlateTrainingJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        val manual = params?.jobId == SlateTraining.JOB_ID_NOW
        Thread {
            try {
                SlateTraining.run(applicationContext, manual)
            } catch (e: Throwable) {
                Log.e("SlateTraining", "Training crashed", e)
            } finally {
                jobFinished(params, false)
                // This process only exists for training: exit so its memory is returned right away
                android.os.Handler(android.os.Looper.getMainLooper())
                    .postDelayed({ Process.killProcess(Process.myPid()) }, 3000)
            }
        }.apply { name = "SlateTraining"; priority = Thread.MIN_PRIORITY }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        // The system wants the job gone (charger unplugged, phone in use, time limit). Native
        // training can't be interrupted, so end this process; the next run starts over.
        try {
            val s = SlateTraining.readStatus(applicationContext)
            java.io.File(SlateTraining.dir(applicationContext), "status.json").writeText(
                Json.encodeToString(s.copy(running = false, result = "stopped", detail = "Stopped early (phone in use or unplugged); will try again", lastRun = System.currentTimeMillis()))
            )
        } catch (e: Exception) { }
        Process.killProcess(Process.myPid())
        return true
    }
}
