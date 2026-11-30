package com.rs.russiaradio.feedback

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.rs.russiaradio.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * "Your Voice" delivery: writes one document per submission to the
 * Cloud Firestore `feedback` collection in project sleep-fan-v2
 * (fields: app, category, message, contact, createdAt, appVersion,
 * locale). The app is WRITE-ONLY — it never reads the collection, so
 * users can never see anyone else's submissions.
 *
 * Guarded exactly like the rest of the Firebase stack here: if
 * Firebase/Firestore is not reachable or not configured, the
 * submission is queued in SharedPreferences and retried on the next
 * submit / next time the feedback screen opens. Nothing here can
 * throw into the UI: [submit] returns true ONLY on a confirmed
 * Firestore write, false when the item was queued instead.
 */
object FeedbackSender {

    private const val TAG = "FeedbackSender"
    private const val PREFS = "feedback_queue"
    private const val KEY_QUEUE = "pending"
    private const val WRITE_TIMEOUT_S = 12L

    /** Category values stored in Firestore (labels live in the UI). */
    const val CATEGORY_REQUEST = "request_station"
    const val CATEGORY_PROBLEM = "report_problem"
    const val CATEGORY_IDEA = "suggest_improvement"

    /** Source values stored in Firestore: where the form was opened
     *  from. "review_prompt" = the v3.2 review funnel's NO path
     *  (fleet spec #17 — private complaints instead of public 1★). */
    const val SOURCE_YOUR_VOICE = "your_voice"
    const val SOURCE_REVIEW_PROMPT = "review_prompt"

    /**
     * Send one submission now. Returns true on a CONFIRMED write;
     * on any failure the submission is queued locally and false is
     * returned so the UI can show its gentle "saved, will retry"
     * state instead of the thank-you state.
     */
    suspend fun submit(
        context: Context,
        category: String,
        message: String,
        contact: String,
        source: String = SOURCE_YOUR_VOICE
    ): Boolean {
        val item = JSONObject()
            .put("category", category)
            .put("message", message)
            .put("contact", contact)
            .put("source", source)
            .put("createdAtMs", System.currentTimeMillis())
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("locale", Locale.getDefault().toLanguageTag())
        val sent = write(context, item)
        if (!sent) enqueue(context, item)
        return sent
    }

    /**
     * Retry everything queued (oldest first). Called when the
     * feedback screen opens and after a successful submit — cheap
     * and silent; stops at the first failure so a dead network costs
     * one timeout, not a queue-full of them.
     */
    suspend fun flushQueue(context: Context) {
        val queued = readQueue(context)
        if (queued.length() == 0) return
        val remaining = JSONArray()
        var blocked = false
        for (i in 0 until queued.length()) {
            val item = queued.optJSONObject(i) ?: continue
            if (!blocked && write(context, item)) {
                // delivered — drop it
            } else {
                blocked = true
                remaining.put(item)
            }
        }
        writeQueue(context, remaining)
    }

    /** How many submissions are still queued on this device. */
    fun pendingCount(context: Context): Int = readQueue(context).length()

    /** One Firestore write attempt. Never throws. */
    private suspend fun write(context: Context, item: JSONObject): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (FirebaseApp.getApps(context).isEmpty()) return@withContext false
                val db = FirebaseFirestore.getInstance()
                val doc = hashMapOf<String, Any>(
                    "app" to "russia_radio",
                    "source" to item.optString("source", SOURCE_YOUR_VOICE),
                    "category" to item.optString("category"),
                    "message" to item.optString("message"),
                    "contact" to item.optString("contact"),
                    "createdAt" to Timestamp(Date(item.optLong("createdAtMs"))),
                    "appVersion" to item.optString("appVersion"),
                    "locale" to item.optString("locale")
                )
                val task = db.collection("feedback").add(doc)
                Tasks.await(task, WRITE_TIMEOUT_S, TimeUnit.SECONDS)
                true
            } catch (e: Exception) {
                // Not configured / no network / rules not provisioned
                // yet — the caller queues the item; the UI stays calm.
                Log.d(TAG, "feedback write deferred: ${e.message}")
                false
            }
        }

    private fun enqueue(context: Context, item: JSONObject) {
        val queue = readQueue(context)
        queue.put(item)
        writeQueue(context, queue)
    }

    private fun readQueue(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_QUEUE, null) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (e: Exception) {
            JSONArray()
        }
    }

    private fun writeQueue(context: Context, queue: JSONArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUEUE, queue.toString())
            .apply()
    }
}
