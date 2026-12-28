package com.vasilisneo.trackstar.data.wear

// The watch's workout and recording, what it finished, and its commands — delivered here by Wear
// OS also while the app is closed (the app starts for it). Everything goes to WearBridge on the
// main thread.

import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONObject

class WatchListenerService : WearableListenerService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED }.forEach { event ->
            val uri = event.dataItem.uri
            val path = uri.path ?: return@forEach
            val json = DataMapItem.fromDataItem(event.dataItem).dataMap.getString(WearProtocol.KEY_JSON) ?: return@forEach
            when {
                path == WearProtocol.WATCH_CONTEXT ->
                    main.post { runCatching { WearBridge.receiveWatchContext(JSONObject(json)) } }
                path.startsWith(WearProtocol.FINISHED_PREFIX) ->
                    main.post { WearBridge.receiveFinished(uri, json) }
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearProtocol.MESSAGE) return
        val text = String(event.data)
        main.post { runCatching { WearBridge.receiveMessage(JSONObject(text)) } }
    }

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != WearProtocol.COMMAND) return null
        val source = TaskCompletionSource<ByteArray>()
        main.post {
            val reply = runCatching { WearBridge.handleRequest(JSONObject(String(request))) }
                .getOrDefault(JSONObject().put("ok", false))
            source.setResult(reply.toString().toByteArray())
        }
        return source.task
    }

    /** The watch app was just installed (or the watch came back): its Home gets today. */
    override fun onCapabilityChanged(info: CapabilityInfo) {
        main.post { WearBridge.sendToday() }
    }
}
