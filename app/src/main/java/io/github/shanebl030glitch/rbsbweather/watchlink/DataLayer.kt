// 0.8.0: the Wear OS Data Layer (Google Play services) on the phone. The snapshot and settings go
// as data items (/rbsb/v1/snapshot urgent, /rbsb/v1/settings), carried as the item's data bytes,
// exactly as RBSB-Weather Watch reads them (docs/DATA_LAYER.md in the watch repository). A data item
// stays in the Data Layer, so a watch that was away gets the latest one when it reconnects.
// Every call has a 10-second limit, so a slow or missing Play services never holds the phone up.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class DataLayerTransport(context: Context) : WatchTransport {
    private val ctx = context.applicationContext
    private val limitMs = 10_000L

    override suspend fun status(): WatchStatus = try {
        withTimeout(limitMs) {
            val withApp = Wearable.getCapabilityClient(ctx)
                .getCapability(SyncFormat.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE).await().nodes
            when {
                withApp.isNotEmpty() -> WatchStatus.CONNECTED
                Wearable.getNodeClient(ctx).connectedNodes.await().isNotEmpty() -> WatchStatus.WATCH_WITHOUT_APP
                else -> WatchStatus.NOT_CONNECTED
            }
        }
    } catch (e: Exception) {
        WatchStatus.UNAVAILABLE       // no Wear OS on this phone (no Galaxy Wearable / Pixel Watch app), or Play services too slow
    }

    override suspend fun putSnapshot(bytes: ByteArray) =
        withTimeout(limitMs) { DataLayerWrite.put(Wearable.getDataClient(ctx), SyncFormat.PATH_SNAPSHOT, bytes, urgent = true) }

    override suspend fun putSettings(bytes: ByteArray) =
        withTimeout(limitMs) { DataLayerWrite.put(Wearable.getDataClient(ctx), SyncFormat.PATH_SETTINGS, bytes, urgent = false) }
}
