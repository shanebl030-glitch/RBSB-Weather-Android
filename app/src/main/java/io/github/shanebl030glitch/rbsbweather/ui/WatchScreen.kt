// 0.8.0: Settings → Galaxy Watch. Whether the weather goes to RBSB-Weather Watch, how it's going,
// how often it refreshes in the background, "Send to watch now", and what is sent.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.shanebl030glitch.rbsbweather.data.ClockFormat
import io.github.shanebl030glitch.rbsbweather.data.WatchLinkSettings
import io.github.shanebl030glitch.rbsbweather.watchlink.DataLayerTransport
import io.github.shanebl030glitch.rbsbweather.watchlink.LinkState
import io.github.shanebl030glitch.rbsbweather.watchlink.Reason
import io.github.shanebl030glitch.rbsbweather.watchlink.WatchLink
import io.github.shanebl030glitch.rbsbweather.watchlink.WatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the status line says (plain words). */
fun watchStatusText(s: WatchStatus?): String = when (s) {
    WatchStatus.CONNECTED -> "Connected to RBSB-Weather Watch"
    WatchStatus.WATCH_WITHOUT_APP -> "A watch is connected, but RBSB-Weather Watch isn't installed on it"
    WatchStatus.NOT_CONNECTED -> "No watch connected"
    WatchStatus.UNAVAILABLE -> "Wear OS isn't available on this phone (Galaxy Wearable or a similar app is needed)"
    null -> "Checking…"
}

@Composable
fun WatchScreen(state: UiState, model: AppModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val s = state.settings
    val w = s.watchLink
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<WatchStatus?>(null) }
    var link by remember { mutableStateOf<LinkState?>(null) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    // Checked every few seconds only while this screen is open (local calls, no network).
    LaunchedEffect(Unit) {
        while (true) {
            status = withContext(Dispatchers.IO) { DataLayerTransport(ctx).status() }
            link = withContext(Dispatchers.IO) { WatchLink.stateStore(ctx).load() }
            delay(5_000)
        }
    }
    val fmt = DateTimeFormatter.ofPattern(if (s.units.clock == ClockFormat.H12) "EEE h:mm a" else "EEE HH:mm")
    fun at(ms: Long) = if (ms <= 0) "never" else fmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).testTag("watchSettings")) {
        SwitchRow("Send the weather to my watch",
            "RBSB-Weather Watch on your Galaxy Watch shows this phone's weather. The watch needs no weather service or key of its own.",
            w.enabled, "watchSwitch") { model.setWatchLink(w.copy(enabled = it)) }
        Card(Modifier.fillMaxWidth().padding(top = 16.dp).testTag("watchStatus")) {
            Column(Modifier.padding(14.dp)) {
                Text(watchStatusText(status), fontWeight = FontWeight.Bold)
                val l = link
                if (l != null) {
                    Text("Last sent: ${at(l.lastSentAt)}" + (if (l.lastSentPlace.isNotBlank()) " · ${l.lastSentPlace}" else ""), fontSize = 13.sp)
                    if (l.lastSentFetchedAt > 0) Text("Weather from ${at(l.lastSentFetchedAt)}", fontSize = 13.sp)
                    if (l.lastMessage.isNotBlank()) Text(l.lastMessage, fontSize = 13.sp)
                }
                Text("Place: ${s.widgetPlace()?.label ?: "none yet"} (the same place as your widgets)", fontSize = 13.sp)
            }
        }
        Button(onClick = {
            sending = true; result = null
            scope.launch {
                result = WatchLink.runNow(ctx, Reason.MANUAL).message
                link = withContext(Dispatchers.IO) { WatchLink.stateStore(ctx).load() }
                sending = false
            }
        }, enabled = w.enabled && !sending, modifier = Modifier.padding(top = 12.dp).testTag("watchSendNow")) {
            Text(if (sending) "Sending…" else "Send to watch now")
        }
        result?.let { Text(it, fontSize = 13.sp, modifier = Modifier.testTag("watchResult")) }
        Choice("Refresh in the background while a watch is connected",
            WatchLinkSettings.INTERVALS.map { it to when (it) { 60 -> "Every hour (recommended)"; 120 -> "Every 2 hours"; else -> "Every $it minutes" } },
            w.intervalMinutes) { model.setWatchLink(w.copy(intervalMinutes = it)) }
        Text("While a watch is connected, the phone refreshes the weather in the background at this interval or at " +
            "\"Refresh the weather\", whichever is shorter, also while the phone is locked, and sends it to the watch straight away. " +
            "Android decides the exact moment to save battery, so it can sometimes be a few minutes later.",
            fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text("With no watch connected, the watch's background refresh does nothing and uses no data. Weather the watch already has is never sent again.",
            fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text("On the watch, the weather is marked as ageing after 45 minutes, outdated after 3 hours, and clearly old after 12 hours.",
            fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        Text("What is sent", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text("For one place: its name and position (rounded to about 100 m), the current weather, 48 hours and 7 days of forecast, " +
            "wind, the warnings you see here (muted ones are left out), sunrise and sunset, the Moon, and your units and clock. " +
            "It goes only to your own watch through Wear OS, never to the internet.", fontSize = 13.sp)
    }
}
