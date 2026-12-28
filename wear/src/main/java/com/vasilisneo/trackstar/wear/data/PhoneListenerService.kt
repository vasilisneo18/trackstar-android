package com.vasilisneo.trackstar.wear.data

// The phone's day, its live workout and recording, and its commands — delivered here by Wear OS
// also while the app is closed. Everything is handed to PhoneLink on the main thread.

import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONObject

class PhoneListenerService : WearableListenerService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onDataChanged(events: DataEventBuffer) {
        val contexts = events.filter {
            it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == Protocol.PHONE_CONTEXT
        }.mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.getString(Protocol.KEY_JSON) }
        val latest = contexts.lastOrNull() ?: return
        main.post { runCatching { PhoneLink.applyContext(JSONObject(latest)) } }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != Protocol.MESSAGE) return
        val text = String(event.data)
        main.post { runCatching { PhoneLink.receiveMessage(JSONObject(text)) } }
    }

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != Protocol.COMMAND) return null
        val source = TaskCompletionSource<ByteArray>()
        main.post {
            val reply = runCatching { PhoneLink.handleRequest(JSONObject(String(request))) }
                .getOrDefault(JSONObject().put("ok", false))
            source.setResult(reply.toString().toByteArray())
        }
        return source.task
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        main.post { PhoneLink.refreshCompanionSoon() }
    }
}
