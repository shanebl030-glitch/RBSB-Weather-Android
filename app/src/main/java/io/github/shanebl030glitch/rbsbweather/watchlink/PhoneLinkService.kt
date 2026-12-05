// 0.8.0: what the phone hears from RBSB-Weather Watch. Google Play services starts this only for
// the two things in the manifest's filters: a refresh request message (/rbsb/v1/refresh) and the
// watch app appearing or disappearing (capability rbsb_watch). It only queues work and returns.
// A request is checked with the shared sync format first; anything else is ignored.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import android.util.Log
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import io.github.shanebl030glitch.rbsbweather.sync.Decoded
import io.github.shanebl030glitch.rbsbweather.sync.RefreshCodec
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat

class PhoneLinkService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != SyncFormat.PATH_REFRESH) return
        when (val r = RefreshCodec.decode(event.data ?: ByteArray(0), System.currentTimeMillis())) {
            is Decoded.Ok -> {
                Log.i(WatchLink.TAG, "refresh request from the watch")
                WatchLink.enqueue(this, Reason.WATCH_REQUEST, r.value.haveFetchedAt)
            }
            is Decoded.Rejected -> Log.i(WatchLink.TAG, "refresh request refused: ${r.reason}")
        }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.name == SyncFormat.CAPABILITY_WATCH && info.nodes.isNotEmpty()) {
            Log.i(WatchLink.TAG, "watch app reachable: sending the latest weather")
            WatchLink.enqueue(this, Reason.RECONNECT)
        } else if (info.name == SyncFormat.CAPABILITY_WATCH) {
            // 0.8.2: the watch app isn't reachable now: the background refresh goes back to the phone's own
            // interval until it is (no extra downloads without a watch); the last weather waits in Wear OS
            Log.i(WatchLink.TAG, "watch app not reachable")
            WatchLink.markDisconnected(this)
            io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.log(this, "watch disconnected: Wear OS keeps the last weather for it")
            io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.schedule(this)
        }
    }
}
