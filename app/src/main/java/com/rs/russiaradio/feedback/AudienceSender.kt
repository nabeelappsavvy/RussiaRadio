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
 * Owned-audience capture (DATA-PLAN.md §4): one document per signup
 * to the Cloud Firestore `audience` collection (fields: app, email,
 * consent, source, createdAt, appVersion, locale). WRITE-ONLY from
 * the app, exactly like [FeedbackSender] — the app never reads the
 * collection back.
 *
 * Guarded like the whole Firebase stack here: with no config /
 * no network the signup queues in SharedPreferences and retries on
 * the next submit or app open. [submit] returns true only on a
 * confirmed write; the UI thanks the user identically either way —
 * the capture is optional and never blocks anything.
 */
object AudienceSender {

    private const val TAG = "AudienceSender"
    private const val PREFS = "audience_queue"
    private const val KEY_QUEUE = "pending"
    private const val WRITE_TIMEOUT_S = 12L

    const val SOURCE_FAVOURITES_SYNC = "favourites_sync_card"

    /** Queue (or send) one signup. True = confirmed Firestore write. */
    suspend fun submit(context: Context, email: String): Boolean {
        val item = JSONObject()
            .put("email", email)
            .put("consent", true)
            .put("source", SOURCE_FAVOURITES_SYNC)
            .put("createdAtMs", System.currentTimeMillis())
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("locale", Locale.getDefault().toLanguageTag())
        val sent = write(context, item)
        if (!sent) enqueue(context, item)
        return sent
    }

    /** Retry everything queued (oldest first); stops at first failure. */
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

    /** One Firestore write attempt. Never throws. */
    private suspend fun write(context: Context, item: JSONObject): Boolean =
        withContext(Dispatchers.IO) {
            try {
                if (FirebaseApp.getApps(context).isEmpty()) return@withContext false
                val db = FirebaseFirestore.getInstance()
                val doc = hashMapOf<String, Any>(
                    "app" to "russia_radio",
                    "email" to item.optString("email"),
                    "consent" to item.optBoolean("consent", true),
                    "source" to item.optString("source", SOURCE_FAVOURITES_SYNC),
                    "createdAt" to Timestamp(Date(item.optLong("createdAtMs"))),
                    "appVersion" to item.optString("appVersion"),
                    "locale" to item.optString("locale")
                )
                val task = db.collection("audience").add(doc)
                Tasks.await(task, WRITE_TIMEOUT_S, TimeUnit.SECONDS)
                true
            } catch (e: Exception) {
                Log.d(TAG, "audience write deferred: ${e.message}")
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
