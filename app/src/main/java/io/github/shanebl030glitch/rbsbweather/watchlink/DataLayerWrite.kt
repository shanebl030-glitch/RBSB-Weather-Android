// 0.8.0: the one call that writes a payload to the Wear OS Data Layer: plain Play services, no other
// phone code, so the cross-device test runs this exact file inside RBSB-Weather Watch's own tests.
// The payload is the data item's data bytes, as the watch reads them (docs/DATA_LAYER.md).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.PutDataRequest
import kotlinx.coroutines.tasks.await

object DataLayerWrite {
    suspend fun put(client: DataClient, path: String, bytes: ByteArray, urgent: Boolean) {
        val req = PutDataRequest.create(path)
        req.data = bytes
        if (urgent) req.setUrgent()
        client.putDataItem(req).await()
    }
}
