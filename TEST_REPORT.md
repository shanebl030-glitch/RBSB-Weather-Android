# RBSB-Weather for Android — Test report

Created By Shane BlackbuRn

## 0.8.3-dev: one shared background download, request counts, clean errors, keyless providers skipped (6 Dec 2026, not released)

**App code tested:** 4af0734. The final commit, 7f91280, changes only the emulator test script.
**Delivered APK:** built and tested by Watch link run 47592058761 on 7f91280:
- `rbsb-weather-android_0.8.3-dev_debug.apk`, 32,150,181 bytes;
- SHA-256 `81dc7319a945aa2a014759288ab598fbf08a8d0b0b539b7b0b35661e936974ee`.

### 1. The APK

| Check | Result |
|---|---|
| Size and SHA-256 equal CI's | Yes |
| Package / name / version | `io.github.shanebl030glitch.rbsbweather.dev` / "RBSB-Weather dev" / 0.8.3-dev, versionCode 20 |
| Signing certificate | `a9618b32…e87c`, the test key (same as 0.8.2-dev and Watch 0.1.4-dev) |
| Zip integrity | OK (206 entries) |
| Compared with 0.8.2-dev | **No permissions, services, receivers or activities added or removed** |

### 2. What 0.8.3 fixes, and the evidence

| Issue | Evidence it's fixed |
|---|---|
| **Duplicate downloads** (alarm and watch link in the same second; Shane's 0.8.2 log) | **Unit test**, real threads: one download whichever job starts first; the other reuses it. **Emulator:** at 00:03:22 Doze delivered the alarm and the 15-minute check in the same second; one request, and the alarm job then found the weather fresh ("not due (0 min old)") |
| **Unlogged requests** (found by the new request count) | First 0.8.3 build: the app counted more requests than the log reported (18 vs 4, 11 vs 5 offline; 4 vs 3). Cause: the in-app "keep fresh" loop kept running after the app left the screen. After the fix: **counted = logged** in every comparable round (4 = 4, 3 = 3) |
| Instant re-try after a failure (two failures in the same second) | Unit test; after the fix the offline rounds show one failed attempt, then the next try at the next alarm |
| **Error messages cut at 120 characters** | Unit tests: whole message up to 600 characters; web addresses, key=value parameters, saved keys and coordinates removed. Emulator log: `FAILED (2 requests sent): Couldn't get the weather. Open-Meteo: No internet connection (couldn't find the weather service) · MET Norway: …` |
| **Keyless provider attempted** (Tomorrow.io as primary) | Unit tests: skipped (the primary too), preferences and order kept, used once a key is saved, Open-Meteo if nothing else; Weather Providers says "no key yet: skipped until one is saved" |

### 3. Automated suites

| Suite | Run | Result |
|---|---|---|
| Build and test | 47583405160 | **PASS: 300 of 300** (293 in 0.8.2 + 7 new), lint, builds |
| Watch link (push and dispatch) | 47583405192, 47592058761 | **PASS** (sync module identical; `.dev` beside a 0.7.3 stand-in; the Wear OS receiver accepts the phone's data) |
| Widget check | 47583405230 | **PASS**: Android 12; Android 14 on re-run (the first attempt failed on Maven Central HTTP 429 before building) |
| Emulator walk-through | 47583405199 | **PASS** |
| Stability audit | 47583405161 | **PASS:** lint, Android 10, Android 12, Nexus 5 (every check, memory included). **Tablet: not passed**: "1 location request left open". The audit sampled at 00:24:11 during a bounded 30-second My-location lookup (opened 00:24:04, closed 00:24:24); every request the app opened was closed. That's the audit's timing, not a leak; an audit fix (re-check after 30 s) is proposed. **Android 14: inconclusive** (the emulator stopped answering adb). On the first 0.8.3 commit, Android 14 and the tablet **passed** every check. **Android 15: **inconclusive**: the emulator's own launcher stopped responding 396 times (environment, as in 0.8.2's Android 14 job); random use (5 × 2,500 events) passed with no app crash or ANR; cut off at 170 minutes. Not counted as passed** |
| Locked-phone refresh | 47583405125 | See §4 |

**Memory held after a trim** (MB, rounds 6 / 12 / 18), all "levels off":

| Android 10 | Android 12 | Nexus 5 |
|---|---|---|
| 145 / 148 / 145 | 133 / 135 / 138 | 156 / 159 / 160 |

### 4. Locked phone, 15 minutes, forced deep Doze (emulators, no Wear OS)

**Battery Unrestricted (48 min):**

| Android | Gaps | Requests |
|---|---|---|
| 13 | **15:00, 15:03, 15:00** | 1 per refresh |
| 14 | **15:01, 15:07, 15:01** | 1 per refresh; the 00:03 refresh came from the 15-minute check in the same second as the alarm, which then didn't download |

The CI summary first said FAIL. That was two test-script artefacts, fixed in 7f91280:
- the parser dropped a refresh whose log lines interleaved with another job's;
- the request counter keeps per-day totals, and the round crossed midnight UTC.

The raw logs re-analysed with the fixed parser: **PASS on both**. After midnight the counter and the log agree: 3 and 3.

**Battery optimised (33 min, measured only):** gaps of about 28 minutes, and Android blocked the network after about 20 minutes of deep Doze (one failed attempt, retried at the next alarm). **Counted = logged: 4 = 4 and 3 = 3.**

Every refresh handed the weather to the watch step **inside its own job**, with the phone idle. These emulators have no Wear OS ("Wear OS isn't available"). Delivery to the watch is confirmed on Shane's devices.

### 5. Unchanged on purpose

Opening the app still refreshes the place on screen, as approved ("a saved copy is always refreshed when possible"): one deliberate download when you open the app. The in-app loop now runs only while the app is visible.

### 6. Not tested (Shane's devices)

- The watch receiving and showing the weather.
- Samsung's battery management.
- Real interruptions and restarts.
- Battery use.

The device test guide covers these.

**Status:** development build. Not approved, merged or released.

## 0.8.2-dev: the watch about every 15 minutes while the phone is locked (5–6 Dec 2026, not released)

**Code tested:** app code at **46009b6**. The commit before it, 54fc83d, has the same app code; 46009b6 adds a fix to one unit test.
**Delivered APK:** built and tested by Watch link run 47507704217:
- file `rbsb-weather-android_0.8.2-dev_debug.apk`, 32,133,489 bytes;
- SHA-256 `a9348b5e148fc325f85bab53c866631e76e708c8bb0b65f64b34bca97cde6b94`.

### 1. The APK itself (checked after collection)

| Check | Result |
|---|---|
| Size and SHA-256 equal CI's | Yes |
| Package / name / version | `io.github.shanebl030glitch.rbsbweather.dev` / "RBSB-Weather dev" / 0.8.2-dev, versionCode 19 |
| Signing certificate | SHA-256 `a9618b32…e87c`, the test key (same as 0.8.1-dev and RBSB-Weather Watch 0.1.4-dev) |
| Zip integrity | OK (206 entries) |
| Compared with 0.8.1-dev | **No permissions, services, receivers or activities added or removed** (12 / 5 / 14 / 3) |

### 2. Automated suites (CI)

| Suite | Run | Result |
|---|---|---|
| Build and test | 47499484345 | **PASS: 293 of 293 tests** (286 in 0.8.1, plus 7 new), lint, debug and release builds |
| Watch link (push) | 47499484370 | **PASS**: shared sync module identical to the watch's; payloads; the `.dev` app beside a 0.7.3 stand-in (stand-in untouched); a Wear OS 6 emulator's real receiver accepted the phone's data |
| Watch link (dispatch, APK) | 47507704217 | **PASS**, and the delivered APK |
| Widget check (Android 12, 14) | 47499484373 | **PASS** |
| Stability audit | 47499484296 | Lint, Android 10, **12** (re-run), 15, tablet and **Nexus 5: PASS**, every check including memory (§4). Android 12 and 14 first failed before testing: Maven Central refused a download (HTTP 429, infrastructure); re-run once. Android 14 re-run: ****inconclusive**: the emulator's own launcher ("Pixel Launcher") stopped responding 396 times from the first screen (environment, as in A6); random use (5 rounds × 2,500 events) passed with no app crash or ANR; the audit was cut off by the 170-minute limit. Not counted as passed** |
| Emulator walk-through (standalone, Android 14) | 47485575153, 47499091574, 47499484339 | **Not completed: CI environment.** The emulator stopped answering adb mid-run (no crash log; a 0-byte screenshot); the job then hit its 80-minute limit. **Control:** the same job on unchanged 0.8.1 code (run 47506780295) also hung, with "Pixel Launcher isn't responding" repeatedly. **The same 42-step walk-through script passed on 0.8.2** inside the stability jobs on Android 10, 12 and 15, globe rotate and drag included |
| Locked-phone refresh | 47499484401 | Android 14 **PASS**; Android 13 **FAIL** on the 20-minute rule (§3) |

**New unit tests:**
- `WeatherRefreshTest`:
  - the hand-off runs in the same call, after the save and before the widget;
  - each step is logged once, in order, to the second, without weather or place;
  - retries after 5, 10 and 15 minutes, and the reset after a success;
  - the watch interval shortens the refresh only while a watch is connected;
  - the alarm is exact only with battery Unrestricted;
  - "scheduled" is logged only when the time moves.
- `WatchSyncTest`:
  - a reconnect without network sends cached weather without fetching;
  - a 15-minute periodic run never fetches 10 minutes apart.
- `WatchLinkSettingsTest`: 15 minutes is a valid watch interval.

Three existing tests were updated because the approved requirements changed (the 15-minute interval, a 400-line log, the watch hand-off). No assertion was weakened.

### 3. Measured refresh intervals (emulators, phone locked, screen off, forced deep Doze, 15 minutes)

Every refresh in every round below handed the weather to the watch **inside the same background job**, after it was saved and before the job ended, **with the phone idle**. There was no crash or ANR. These emulators have no Wear OS, so the hand-off says "Wear OS isn't available on this phone". That shows the step ran, **not** delivery. Delivery is checked on Shane's devices.

**Battery Unrestricted (the recommended setting), 48 minutes, the app's own alarms only:**

| Build | Android 13 gaps | Android 14 gaps |
|---|---|---|
| Inexact alarm (run 47490913311) | 20:29, 17:14 (the alarm came 5½ min late) | 26:13, 15:03 (the alarm came 11 min late) |
| **0.8.2, exact alarm** (run 47499484401) | **15:00, 23:07**: the third alarm (due 09:12:02) never fired; the 15-minute backstop check refreshed at 09:20:09 | **15:00, 15:01, 15:00: PASS** (4 refreshes, every alarm on the second) |

**Battery optimised (Android's default), 33 minutes, measured only:**

| Run | Android 13 | Android 14 |
|---|---|---|
| 47490913311 | gap 28:08; 1 attempt with no internet | 1 refresh; 2 attempts with no internet |
| 47499484401 | gap 28:10; 1 attempt with no internet | 1 refresh; 2 attempts with no internet |
| 47485575159 (first run) | gaps 21:19, 13:47 | 1 refresh; 3 attempts with no internet (retries after 5, 10, 15 min as designed) |

**Conclusions (interpretation):**
- With **Unrestricted**, the exact alarm gives on-time 15-minute refreshes on Android 14. On Android 13 one exact alarm was not delivered in deep Doze. The cause is unknown; there was one sample. The backstop limited the gap to 23 minutes.
- With battery **optimised**, Android holds the alarm back, and after about 20–25 minutes of deep Doze it blocks the app's internet. Gaps of about 28 minutes or more follow. This is an operating-system restriction, and it's why "Unrestricted" is recommended.
- Forced deep Doze on an emulator is harsher than normal use: a real phone has maintenance windows and lighter idle stages. **The A22 test is the real measure.**

### 4. Stability audit memory (held after a trim, MB, rounds 6 / 12 / 18)

| Android 10 | Android 12 | Android 15 | Nexus 5 | Tablet |
|---|---|---|---|---|
| 144 / 140 / 142 | 151 / 153 / 152 | 155 / 155 / 155 | 151 / 151 / 150 | 233 / 236 / 234 |

All "memory levels off". No crash or ANR in random use.

### 5. Not tested (needs Shane's devices)

- Delivery to and display on the Galaxy Watch6 Classic.
- Samsung's battery management on the A22.
- Real Bluetooth and network interruptions, restarts, battery use, and a night of normal use.

The physical-device test guide covers these.

### 6. Status

**Development build for Shane's device test. Not approved, not merged, not released.**

### 0.8.2-dev on Shane's devices (6 Dec 2026)

**PASS** (functional; release approval separate): A22 + Watch6 Classic, battery Unrestricted, exact alarms; locked 07:27–10:30; successful saves 07:42:18 … 10:01:20, intervals 13:13 to 18:05, average 15:27; automatic recovery after a failure at 08:59:59; the watch showed "Updated just now" and a live Orange Strong Wind Warning. Observations fixed in 0.8.3: duplicate downloads, cut error messages, the keyless primary attempted.

## 0.8.1-dev: updates while the phone is locked (5 Dec 2026, not released)

Branch `claude/android-0.8.1`; app code as of 1b98f50 (later commits change only the emulator test). Development build "RBSB-Weather dev", versionCode 18, test key. Delivered APK: `rbsb-weather-android_0.8.1-dev_debug.apk`, SHA-256 `2bcce360b85f5d3e200135081a0f039557555c9ccd907aeaba347afadbaa71d8` (run 47476243871, commit 2203669, same app code).

| Check | Result |
|---|---|
| Build and test (run 47474529020) | **286 of 286 tests passed** (277 plus 9 new `WeatherRefreshTest`); lint and both builds passed; sync module identical |
| Earlier runs on this branch | Failed; fixed at the cause: test setup (AppGraph per test; waiting for the worker), and a product bug, the version comparison ("0.8.1-dev" read as 0.8.0), found by the existing `SixTest` |
| Locked phone in deep Doze, emulators Android 13 and 14 (runs 47472073255, 47473085813, 47474529045, 47476243871) | **Passed:** the weather was fetched while locked and idle ("phone idle" logged), about 1–2 minutes after the alarm, with battery optimisation on; with and without the widget placed; no crash or ANR |
| Standby bucket "rare" | Not reached: with the widget placed, Android kept the app in the active bucket (observation) |
| Widget text in the locked-phone test | Placeholder before and after locking. **0.8.0-dev showed the same** in the same steps (run 47476243871 baseline), so it's how the test places the widget, not 0.8.1. The widget redraw isn't verified on an emulator; the real check is Shane's phone |
| Widget check (run 47474529087) | Passed: no flicker; taps with the app closed, in the background or backed out of; playback clean |
| Watch link, emulator walk-through | Passed |
| Stability audit (run 47474529036, final) | **Passed:** lint; Android 10, 12 and **14** (the first conclusive Android 14 result since 0.8.0's stalled job); the tablet. **Not passed (2 jobs), both on the same memory check only**, with every other check passed, no crash, no ANR: **Android 15** ("memory still growing after a trim", round 6 to 18: +31 MB; held after a trim 72, 132, 162, 162 MB) and the **5" Nexus 5** (round 12 to 18: +22 MB; held 83, 167, 146, 169 MB). **Not re-run** (Shane, 5 Dec 17:58). **Recorded as not passed**, for Shane's acceptance |
| Memory analysis of the two not-passed jobs (5 Dec) | **Interpretation: a measurement artefact of the check, not an app leak.** Evidence: (1) the "held after a trim" reading is taken 12 s after Android's low-memory signal and is not settled: the meminfo printed seconds later was 21 MB lower on the Nexus 5 (147 MB) and 27 MB lower on Android 15 (135 MB); earlier audits show the same 4-21 MB fall (0.8.0 Nexus 5: 20 MB), while the check fails on +15 MB; (2) neither job grew steadily: Nexus 5 round 6 to 18 +2 MB; Android 15 one step, then flat; (3) 1 Activity, 13 Views, 5 AppContexts at the end: no leaked screens; (4) none of the 0.8.1 changes is on the path the memory rounds use (tab switching), and the refresh alarm wasn't due during them; (5) settled memory compared with 0.8.0 on the same jobs: Android 15 135 vs 151 MB, Android 12 held 136-138 vs 158-165 MB, Android 10 held 136-142 vs 153-159 MB, Android 14 held 137-139 MB (0.7.3: 138-150; 0.8.0 never completed), Nexus 5 147 vs 140 MB, tablet 345 vs 318 MB (the tablet varies 128-345 MB between runs of one build). Earlier Nexus 5 failures (0.7.3 five times, the rollback, 0.8.0's first attempt) were the emulator not responding to adb, not memory. **Not proven:** a small difference (under about 10 MB) can't be seen with this check. **Proposed (needs approval; test scripts only):** settle the reading (several readings, the lowest) and replace the Nexus 5 profile with a phone closer to Shane's A22 |
| Shane's A22 (Samsung battery management, a real locked period) | **Not yet tested** |

## 0.8.0-dev: live weather to the Galaxy Watch (5 Dec 2026, not released)

Branch `claude/android-0.8.0` (= `claude/watchlink-0.8.0`), commit 34a4302. Development build "RBSB-Weather dev" (`…rbsbweather.dev`, versionCode 17, test key).

| Check | Result |
|---|---|
| Build and test (run 47408307424) | **277 of 277 tests passed** (246 before, plus 31 new watch-link tests) |
| Shared sync module | identical to RBSB-Weather Watch's (`claude/watch-installer`, 7f053fa); its own tests passed |
| Watch link, phone side | the phone's real sync engine produced the payload from a real Open-Meteo reply: 1,635 bytes compressed, 48 hours, 7 days, 2 warnings |
| Watch link, Wear OS 6 emulator (432 px), real Google Play services | the phone's exact bytes, written with the phone's own `DataLayerWrite`, reached RBSB-Weather Watch 0.1.3-dev's real listener in about 100 ms; saved unchanged; °F settings applied; a repeat changed nothing; the watch screen showed "Auckland · 62° · Partly cloudy · Updated 5 min ago" |
| Watch link, phone emulator (Android 14, Google APIs) | the .dev app installed beside a 0.7.3 stand-in (production package, test key); the stand-in's version and install times unchanged; it opened and kept running exactly as before the .dev app existed; the .dev app ran without a crash and its background sync ran ("No place to send yet") |
| Lint, emulator walk-through, widget check | passed |
| Stability audit (run 47408307499): Android 10, 12 and 15, the tablet | passed |
| Stability audit: 5" phone (Nexus 5) | first attempt inconclusive (the emulator stopped responding before the 4th random-use round; no app crash, ANR or memory warning first, the same fault as in 0.7.3); **re-run passed**: no crash, no ANR, all checks passed |
| Stability audit: Android 14 | first attempt inconclusive in the same way (app memory 298 MB, 1.4 GB free; 0.7.3 used up to 344 MB on the same test and passed); **re-run still running when the build was delivered: result to follow, not counted as passed** |
| Not testable in CI | a Bluetooth-paired phone and watch (needs the Wear OS companion app signed in to the Play Store). The paired test is on Shane's Galaxy A22 and SM-R950. |

APKs delivered for testing (from Watch link run 47403255929, the same app code): `rbsb-weather-android_0.8.0-dev_debug.apk` SHA-256 978773b0…ac4930; `rbsb-weather-watch_0.1.3-dev_debug.apk` SHA-256 1d56614d…dc1789. Both `…rbsbweather.dev`, certificate a9618b32 (test key).

| Item | Result |
|---|---|
| Version | 0.7.3 (release candidate, not released; 0.7.2 released 27 Nov) |
| Date | 2026-12-03 |
| Where | GitHub Actions: Ubuntu 26.04 runner, JDK 17 (Temurin), Gradle 8.14.3, Android Gradle Plugin 8.10.1, Kotlin 2.1.21, Compose BOM 2025.05.01, compile/target SDK 35, min SDK 29 |
| Command | `./gradlew testDebugUnitTest`, then `./gradlew assembleRelease` |
| Tests | 246 run, 246 passed (GitHub Actions run 46934084795, commit 656a05a). Final report: docs/AUDIT_REPORT_0.7.3.md. (0.7.2: 224 of 224, docs/AUDIT_REPORT_0.7.2.md) |
| Earlier | 180+ run, all passed on GitHub Actions (see the CI run for this commit), plus the emulator check (run 45069457909): every step passed, no crash |

## What's tested

**0.7.3: final report** (every result in docs/AUDIT_REPORT_0.7.3.md):
- 246 of 246 automated tests pass, including the new sky accuracy tests and `VersionTest`. Lint has 0 errors.
- Stability audit on commit 656a05a: passed on Android 10, 12, 14 and 15, the 5" phone and the tablet. Android 14 and 15 passed on the second attempt; the first time, the emulator itself stopped responding.
- **Final commit 8167078:** everything passed except the 5" phone stability job. It was inconclusive five times: the emulator vanished. It is not counted as a pass. A side-by-side check found the same fault with the released 0.7.2 and none with 0.7.3 (2 of 2 runs passed). Shane accepted this evidence on 4 Dec. Details in docs/AUDIT_REPORT_0.7.3.md, section 2a.
- Memory: no leak in a 48-round soak on both 0.7.2 and 0.7.3. The audit now reads the memory held after a trim, a stricter check.
- Update and rollback rehearsal on Android 10, 12, 14 and 15 (0.7.2 → 0.7.3 → 0.7.2.1 → later): every step installed as an update; settings and places were byte for byte the same; the widget stayed.
- Not tested yet: Shane's phone.

**0.7.2: the final audit** (details and every result in docs/AUDIT_REPORT_0.7.2.md):
- **New tests:**
  - `SlowNetworkTest`: the screen stays responsive while the warnings or quake download hangs; this fails on the old code, where the screen waited 2 to 4 minutes. Also: timed-out downloads, two checks at once, and real hanging, trickling and refused connections.
  - `WidgetStabilityTest`: a widget update is reported done before a hanging download.
- **Final run (562c992):**
  - widget check on Android 14 and 12: every tap kept the app open, and 0 of 30 cold starts crashed;
  - emulator walk-through: everything worked, and Auckland showed 17°C, the same as Open-Meteo;
  - stability audit (walk-through, 12,500 random events and the audit scenarios) passed on Android 10, 12 and 14, the 5" phone and the tablet. Android 15: see the report.


**0.7.1: Shane's phone test of 0.7.0** (widget flicker, the app closing after a widget tap, the Moon flickering in playback):
- **New unit tests:**
  - `PlaybackFlickerTest`: the 24-hour playback, 720 frames: the Moon is never the plain stand-in, and clouds never go missing or pop in.
  - `WidgetStabilityTest`:
    - a burst of 10 widget requests gives at most one redraw, and an unchanged widget isn't redrawn;
    - the widget's words and the temperature icon are drawn on the main thread only, and the words really are on the frames;
    - no other code draws text into pictures;
    - a busy main thread makes the widget keep its picture, not crash.
  - `ScreensTest`: pressing Play plays (the hour moves on every half second, Pause shows), also when the sky appeared before its forecast loaded. The second case fails on the old code: the playback stays at "Now".
  - `HereJitterTest`: ±2 km wobble doesn't move My location; a 3 km move does; a precise fix moves after 1 km.
  - `SevenTest`: the Moon picture is made in the background, with the last real one shown meanwhile, never nothing.
- **Widget check** (new workflow, Android 14 and 12 emulators, 0.6.2 release against the new build):
  - the widget placed through the launcher;
  - filmed (flashes counted);
  - tapped in every state, real taps and its own intent, checked open after 2, 5 and 10 s;
  - 15 cold starts by its tap per version with the status-bar temperature on, with native crash backtraces;
  - the 24-hour playback filmed and the Moon's brightness tracked.
- **Results** (commit cfb94cb, and the same in two earlier runs): every tap kept the app open, and 0 of 15 cold starts crashed on either Android version. 0.6.2 crashed in 1 of 15 on Android 12 (and once on Android 14 in an earlier run), with the same native text-drawing crash. There were no flashes in the widget's film. Pressing Play now plays on the emulator; 0.6.2 stops at once.
- **Stability audit** (lint, walk-through, 12,500 random events and the restart/offline/permission/memory audit on Android 10, 12, 14, 15, a small phone and a tablet):
  - commit ce54d01 (everything except the last playback fix): every job passed;
  - commit cfb94cb (adds only the playback fix, a few lines in the sky card): Android 10, 12 and the tablet passed; the random testing on Android 14 and 15 found no crash and no ANR. The rest didn't finish because GitHub's emulators stopped responding or ran out of time (the small phone twice, Android 14's audit after its network didn't come back, Android 15 by time). One run on Android 12 caught a "not responding" with the app's main thread waiting for Android's graphics thread, while the emulator logged graphics errors ("bad color buffer handle"); its rerun passed.
- **Emulator walk-through** (Android 14): every screen with no crash; Shane's three suburbs and the 8 world places named as before.


**Stability audit (0.7.0, for a stable release):**

Shane asked for "a complete crash and bug audit for a stable release". These run in the new `Stability audit` workflow on every push:
- **Android lint:** release build, all checks; errors fail the build. Result: 0 errors. 39 warnings remain, none of them crash risks: newer library versions available, `SDK_INT` checks that are always true on Android 10+, Kotlin style suggestions, small text in the widget.
- **On emulators of Android 10, 12, 14 and 15** (Pixel 6, x86_64, Google APIs):
  - the full walk-through, as in the emulator check;
  - then 5 rounds of 2,500 random events each: taps, swipes, rotation, back and menu. Each round runs with two places, My location, warnings and the status-bar temperature on.
  - Android's crash and ANR logs are checked after each round, and an ANR's main-thread trace is printed.
- **Code review** of crash paths:
  - null assertions (`!!`, 23 checked);
  - bitmap decoding and out-of-memory handling;
  - main-thread work in drawing;
  - threads and executors;
  - pending intents (all immutable);
  - exported components (only the launcher activity);
  - network timeouts (15 s connect, 20 s read, size-limited);
  - settings and cache files (atomic writes; a damaged settings file reads as the defaults instead of crashing);
  - duplicate keys in lists (removed when settings are read).
- **The suburb, with Shane's examples** (all four Android versions):
  - the emulator was moved to Waiuku, East Tāmaki and Clarks Beach;
  - My location showed "Waiuku, Franklin, New Zealand", "East Tāmaki, Auckland, New Zealand" and "Clarks Beach, Franklin, New Zealand";
  - for Waiuku and Clarks Beach the phone's geocoder gave only the wider area, and OpenStreetMap gave the town (the app's log says which was used).
- **Results and fixes:** see the 0.7.0 CHANGELOG. In short:
  - ANRs on Android 12 and 15 (Moon picture on the main thread), fixed;
  - Android 10 had no position for My location, fixed;
  - GPS position on Android 12, fixed;
  - out-of-memory with the Moon picture, guarded;
  - 4 lint errors, fixed.
- **Not covered:** real phones from other makers (Samsung, Xiaomi and so on change Android's battery and location rules), and Play Protect.

**New in 0.7 (📍 My location):**
- **When it moves** (HereTest): a first fix makes My location, rounded to 3 decimals and named; under 1 km changes nothing and doesn't ask for a name; 1.5 km, another city and another country move it; NaN, out-of-range, older than 30 minutes or vaguer than 5 km fixes are ignored; without a name it keeps the old name nearby, else "My location".
- **Down to the suburb** (after Shane's phone showed only the city):
  - the phone's suburb is used as is;
  - a city or region from the phone is replaced by OpenStreetMap's suburb, keeping the phone's spelling of the country;
  - a city name is replaced by the suburb later, without moving, and the level is saved;
  - names are remembered for 6 hours (30 minutes when none was found).
- **Naming from OpenStreetMap** (after Shane's phone showed only "My location"): suburb, town, city, region and country read from Nominatim's reply; only the rounded position and the phone's language are sent; errors, the sea, no internet and junk give no name. An unnamed My location is named later without moving, then small moves change nothing again. The emulator check also asks Nominatim for Auckland, Wellington and Sydney to confirm its live replies have the fields used.
- **Settings:** saved and read back; first in the list when new, keeps its spot after that; the widget's place with each switch; settings from before 0.7 still read.
- **Saved forecast:** Auckland's saved weather isn't shown after My location moves to Wellington; its file is kept while it's in use.
- **The app** (SevenTest): off by default and never looks; on, it adds My location and fetches its weather; a few hundred metres changes nothing; driving to Wellington renames it, fetches Wellington's weather, says "📍 Now at …" and updates the widget; no fix explains why and keeps the last place; turning it off or the bin removes it and its saved forecast; the widget shows 📍 My location or the place on screen.
- **Choosing a position:** the newest fix from any of Android's providers wins (so a cached position from before you moved isn't used), then the most accurate; if the newest is over a minute old (an hour in the background check, to spare the battery), GPS is asked too. The first emulator runs showed why: the fused position stayed at Auckland after the emulator moved to Wellington.
- **The background check:** without "Allow all the time" it never looks; with it, it moves My location and gets the weather; unchanged, it does nothing; with the app open it hands the place to the app instead; turned off, it never looks.
- **The Settings section** (Robolectric, with Android's location permission granted): the switch, the status ("Now: …"), the approximate-location note, Update my location now, Widgets show my location, the "while the app is closed" text with and without background access, and turning it off. My places shows 📍 and the bin asks "Stop using your location?".
- **Emulator check:** location permissions granted, the emulator's position set to Auckland and then Wellington (`adb emu geo fix`); the step passes only if My location changes.
- **Not testable here:** a real phone travelling, Android's battery limits on the background check, and the geocoder names on your phone (the test emulator may not have one).

**0.6.2:**
- The same code and tests as 0.6.0. 0.6.1 had removed the in-app installer, and Shane chose to keep it and explain the Play Protect warning instead.
- **Not testable here:** Play Protect itself. The test emulator doesn't have it.

**New in 0.6:**
- **GRIB2 reader** (Grib2Test), checked on the desktop's 11 files (real NOAA GFS and synthetic files in every supported packing) against the desktop's reader, itself checked against ECMWF's ecCodes:
  - every sample point, missing-value count, sum and weighted sum;
  - real GFS winds are plausible;
  - a south-first file reads reversed;
  - damaged files fail cleanly;
  - sign-magnitude integers.
- **Wind data** (WindTest), as the desktop's test_wind:
  - which run and forecast hour to use; the NOMADS and AWS addresses;
  - index byte ranges, including shared messages;
  - the direction convention; interpolation, wrapping and the poles;
  - the temperature and rain layers; the colours; rain see-through where dry.
  - **Store:** download, then NOMADS down so AWS is used, then everything down so the saved map is kept and it waits 20 minutes; nothing saved gives a clear error.
- **Wind tab** (WindScreenTest, a 2× screen, NOAA's real sample):
  - the globe draws, and the streaks move (20+ frames in 2 s);
  - the temperature and rain layers switch;
  - a tap gives the wind, temperature and rain there in your units.
  - The texts and the coloured map (more than 5,000 colours) are checked, and the Pacific counts as sea for the coastlines.
- **Updates** (UpdatesTest, SixTest):
  - versions and tags; reading GitHub's reply; only the exact APK name is offered;
  - drafts, pre-releases, unknown tags, odd links and huge notes are handled;
  - SHA256SUMS; GitHub-only hosts; the daily and 3-hour schedule; the stored state.
  - **Download:** checked against its checksum (a wrong one is deleted, one not listed isn't downloaded) and by the this-app-and-newer check.
  - **On screen:** found, then downloaded, checked and handed to the installer; up to date; a bad checksum is refused; skip a version.
- **Test connection** (DiagnosticsTest, SixTest):
  - each server once; IPv6 failures; no DNS;
  - the summary wording; keys removed;
  - Android's errors in plain words.
- **Provider usage:**
  - Tomorrow.io's headers;
  - Visual Crossing's cost (from the reply);
  - OpenWeather's plan;
  - recorded by the repository.
- **Temperature notification:** the icon text in °C and °F; the title and text; the icon really drawn.
- **Settings:** the new switches are saved, older settings get the defaults, and the rows take a tap.
- **Emulator check (real Android 14):**
  - the Wind tab downloaded the real map from NOAA, showed it, and the streaks moved (2.8% of the globe changed in 2 s);
  - all three layers and a tap worked;
  - Test connection finished its report;
  - Check for updates asked GitHub (the newest release was v0.5.2: up to date);
  - the temperature notification was posted;
  - every other step passed, with no crash.
- **Not tested here:**
  - installing a real update: there's no newer release on GitHub yet, and 0.5.2 has no update checker. The first real download-and-install will be the release after 0.6.2, installed from 0.6.2;
  - the speed of the wind streaks on a phone (the emulator draws in software).


**New in 0.5.2 (the globe must really turn):**
- **Stress test** (GlobeStressTest, a simulated phone):
  - with Rotate slowly, the globe's picture must be redrawn at least 4 times in 4 seconds and turn 12–45° east;
  - a one-finger drag to the right must turn it west by more than 10°, the picture must follow within 0.5°, and the zoom must not change;
  - an upward drag turns it north and south.
- **ScreensTest:** tapping the words "Live clouds" ticks the box.
- **Emulator check (real Android 14)**, comparing screenshots of the globe:

| | 0.5.1 (temporary branch `repro/globe-turn-0.5.1`) | 0.5.2 |
|---|---|---|
| Nothing moving | 0.10% changed | 0.03% changed |
| Rotate slowly, 5 s | 0.06%: **didn't move** | 12.2%: moved |
| One-finger drag | 0.10%: **didn't move** | 19.3%: moved |
| Stress test | **failed**: the view turned 32°, but only 1 picture was drawn | passed |

(The first 0.5.2 emulator run showed no movement for Rotate slowly. Its screenshot showed the script had tapped the words, which didn't tick the box then. The words now tick it, and the numbers above are from the run after that.)


**New in 0.5.1:**
- **Emulator check: real Android 14 on a Pixel 6 emulator** (`.github/workflows/emulator.yml`, `scripts/emulator/drive.sh`).
  - Installs the release APK and adds Auckland by searching for it.
  - Moon tab; Earth Flat; **Earth Globe**; zoom to 300%; Rotate slowly; drag; Flat and back.
  - Leaving and returning to Earth.
  - The Warnings tab; My places, Earthquakes, Settings (Weather Alerts, Earthquakes, Weather Providers), User guide and About.
  - Saving a Moon picture.
  - Landscape and back.
  - Home and reopen; pull to refresh.
  - It checks the app is still running after every step, and prints Android's crash log if not.
  - **The 0.5.0 build crashed on tapping Earth Globe** (`ending radius must be > 0`). **0.5.1 passed every step.**
- **SafeDrawingTest:** no radius below 0.5 reaches Android, and no code calls `Brush.radialGradient` directly.
- **GlobeStressTest:** a phone-like setup under Robolectric.
  - A 3× screen, animation on, earthquakes, four places, live clouds, the Moon tab first.
  - Then a real tap on Earth Globe; zoom to both limits; spin; drag; pinch; double-tap; Flat and back; leave and return; open from a quake notification.
- **Crash report:** saved with the app version and stack trace, shown once, and removed when closed.
- **Note:** the emulator uses software graphics, so its slow frames don't say how fast the app is on a phone.


**New in 0.5 (14 tests):**
- **The Earth** (mirroring the desktop's `test_earth.py`, same PyEphem reference file):
  - where the Sun is overhead, within 0.05°; the Sun's height anywhere, within 0.1°;
  - equinox and solstices; day, twilight and night (Auckland and London at set times);
  - the map projection both ways; the day/night masks (day where the Sun is overhead, night opposite).
- **The globe** (`test_globe.py`): the centre, the far side hidden, east and north, and 3,000 random points there and back.
- **The sky behind the globe** (`test_sky.py`): the distances behind the Earth, east on the right and north up, the Sun touching the Earth's edge exactly at sunset there, the Moon's lit side facing the Sun on screen (within 1°), and the stars turning with time.
- **Live clouds** (`test_clouds.py`): first download, "not modified" (the app sends If-Modified-Since and the ETag), a newer map, the hourly check, and three kinds of bad download (garbage, HTTP 404, wrong shape) that keep the last map and wait 15 minutes; a corrupt record is ignored.
- **Drawing:** the globe is filled (within 3% of a perfect disc), faces the right way and is darker at the edge; the Earth map from the real textures is bright at noon and dark at midnight over the same desert.
- **Screens:** the Moon, Earth Flat and Earth Globe tabs open; a real tap switches to the globe; the Live clouds box takes a tap below it; and back to the forecast.
- **Pictures** of the Moon, Earth Flat and Earth Globe (the globe picture waits until it's drawn).
- **APK:** checksum, version 0.5.0 (code 6), v2 signature, the new icon at every density (108–432 px foregrounds) and the About logo, and the Earth maps.

**Not tested here:** a real phone (pinch, drag and double-tap gestures, the globe's speed, the live-cloud download over a real network, saving the Moon picture to the gallery, and how the new icon looks on your launcher).


**New in 0.4 (35 tests), mirroring the desktop's test_alerts.py and test_quakes.py with the same fixture files:**
- **Warning geometry:**
  - point in polygon, including across the date line (Chatham Islands);
  - bad polygons are ignored;
  - circles, and GeoJSON with a hole.
- **Warning levels:**
  - MetService's colour beats its lower CAP severity;
  - CAP severity, MeteoAlarm awareness levels and titles.
- **Parsing:**
  - the MetService CAP document (level, title, hazard, area, in force);
  - tests and cancellations are dropped;
  - NWS and MET Norway;
  - DOCTYPE and entities are refused;
  - garbage never crashes;
  - only web links survive.
- **Sources:**
  - every country goes to the right service, including a place saved without a country;
  - every source matches the right places;
  - CAP documents are fetched once;
  - one failing source keeps the others;
  - a country without a feed, and no warnings at all.
- **Own limits:** the defaults, your units, later days, validation, today's gust when there's no daily gust, and rain between times.
- **Showing and notifying:**
  - each level, and muting;
  - notified once, then again when upgraded or reissued, but not for an extension of the same issue.
- **The warnings store:** round trip, clean-up, a damaged file. Alert and quake settings round trip, and bad values fall back.
- **Earthquakes:**
  - USGS and GeoNet parsing, and the merge preferring GeoNet;
  - garbage and round trip;
  - colours, sizes and text;
  - the period and magnitude filters;
  - near-a-place and major-anywhere notification rules, once only and only for recent quakes;
  - the feeds and GeoNet's Accept header;
  - a failed source keeping its quakes.
- **The shared check:**
  - notified once across a restart;
  - "notify" and "only for the place on screen";
  - checks spaced out, and a failed check keeping the old warnings;
  - quakes notified once;
  - the period setting.
- **Screens:** banner → Warnings → Mute (off the banner, still listed) → Earthquakes → Weather Alerts → Red alarm switch.
- **Quota guard:** Tomorrow.io isn't asked again within 10 minutes; Open-Meteo has no limit.


**New in 0.3.1 (3 tests): the widget loads as a launcher loads it.**
- Only views Android allows in widgets are used.
- The launcher's first and preview layouts load.
- The full widget loads, with its 20 frames, place and temperature, and also with no place yet.

These three failed on 0.3.0 with the launcher's error, which is the "Couldn't add widget" you saw, and pass after the fix.


**New in 0.3 (38 tests):**
- **Moon:** compared with the desktop's PyEphem reference values:
  - rise and set within 90 s (Tromsø within 300 s);
  - illumination within 0.3 percentage points;
  - new, quarter and full moon times within 2 minutes;
  - the tilt (parallactic angle) within 2.5°.
- **Moon, other checks:**
  - phase names, and a principal phase named only on its own day;
  - waxing and waning, and the bright limb pointing towards the setting Sun;
  - the polar always-up/always-down case;
  - time zones, the next phases, the north/south views, "now or at its highest", and the current pass.
- **Scene conditions:**
  - every weather code classified;
  - day, night, dusk and dawn;
  - the Sun's progress, and the clock moving on since download;
  - falling back to day/night from the forecast when there are no sun times;
  - wind direction to drift, and hemisphere;
  - the desktop's cloud-speed table;
  - cloud amounts in order;
  - the Moon up or down at real times in Auckland;
  - playback using that hour's weather.
- **Moving parts:**
  - rain, snow, cloud and fog stay in bounds for 10 simulated minutes;
  - lightning only in storms;
  - rain slants with the wind;
  - the wind eases in;
  - fades finish, and are instant when animation is off.
- **Real drawing (Robolectric native graphics):**
  - every weather code draws by day and by night;
  - day and night skies differ;
  - the Sun and Moon follow their arcs, and the Moon isn't drawn below the horizon;
  - the NASA Moon picture is lit for full and new moon;
  - the widget makes 20 moving frames, or 1 with animation off.
- **Pictures:** seven skies and three widget frames are saved as PNGs and checked not to be blank. I looked at them.
- **Widget text:**
  - the provider and "(backup)";
  - "↻ time", turning amber with its age at the desktop's thresholds;
  - age texts;
  - the frames fit the picture budget.
- **Playback:** an hour a second, 96 steps, the time stamp (12- and 24-hour), that hour's forecast, and why playback is unavailable.
- **Refreshing:**
  - retries after 30 s, 1, 2 and 5 minutes, back to normal once it works;
  - at start-up the visible place first, then the others 1.5 s apart.


**New in 0.2 (29 tests):**
- **Providers.** OpenWeather (One Call; and the free-key fallback, which isn't asked again), WeatherAPI.com, Visual Crossing, Tomorrow.io and Weather Underground (nearest station; your own station offline; a 5-hour-old report). These use the saved replies from the desktop app's provider fixtures, with the same expected values as the desktop tests.
- **Every provider passes the desktop app's common checks:**
  - the current time and today's date;
  - lows no higher than highs;
  - sunrise and sunset on each day;
  - percentages from 0 to 100;
  - hours in order;
  - the UTC offset.
- **Keys:**
  - a missing key, a rejected key (the key isn't in the message) and running out of quota each give a clear message;
  - a key is never in the forecast or the settings;
  - pasted keys are checked.
- **Weather codes:** every code each service can send maps to one the app knows.
- **The normaliser:**
  - impossible values are dropped;
  - a swapped high and low is put right;
  - missing sunrise and weather symbols are worked out.
- **The chain:**
  - the backup takes over;
  - the primary rests for 30 minutes, "stay on the backup" works, and so does "next update";
  - every error is reported;
  - backups without keys are skipped;
  - settings round-trip and bad values are rejected.
- **App behaviour:**
  - make primary, backups on and off, order, and the primary can't be removed or passed;
  - recovery;
  - keys saved apart from the settings and then used;
  - Test connection;
  - the station-ID check;
  - Back from Weather Providers goes to Settings.
- **Playback:**
  - labels;
  - temperature eased between hours;
  - times outside the forecast;
  - the sky changes for a clear night and a rainy afternoon.
- **The mini forecast** fits the width (3 to 7 days).
- **Widgets:**
  - no place, and no weather yet;
  - the chosen units and five days;
  - an old forecast is marked "Saved copy".
- **Screens (Robolectric):**
  - Settings → Weather Providers → Make primary → Details shows the key box → Back;
  - the mini forecast and playback controls show.


**Data (plain JVM):**
- Open-Meteo and MET Norway parsing, using the same sample responses as the desktop app's test server.
- Damaged replies: empty, not JSON, missing parts, NaN, error messages.
- Place search, with duplicates and bad entries dropped.
- MET symbol codes.
- The backup: MET Norway is used when Open-Meteo fails, and when both fail you get a clear message.
- The offline cache: round trip, a damaged file, cleaning up removed places.
- Settings: round trip, bad values falling back one by one, the 50-place limit.
- Units: °C/°F, wind, rain, compass, 12/24-hour time, no "-0°".
- The Sun: Auckland sunrise and sunset within 3 minutes of Open-Meteo's, polar night, day and night.

**App behaviour:**
- Adding a place saves it and fetches its weather.
- Refreshing happens only when due (10 minutes: no; 31: yes; forced: yes; "only when I pull down": no).
- A failure keeps the saved forecast and says why; it clears when the weather is back.
- Saved forecasts show at start-up while offline.
- Remove, reorder and change units.
- A download that finishes after its place was removed is ignored.
- Search waits for a pause in typing, and shows a clear error.

**Screens (Robolectric, headless):**
- First start → Add a place → search → pick Auckland → the weather shows (17°C, the details, the credit).
- Switching to °F shows 62°F.
- Removing a place asks first.
- Offline shows the saved copy and what went wrong.
- The user guide and About, with the credit lines.

**The sky:**
- The Sun's arc follows the day.
- Night colours are darker than day colours.
- Wind direction turns the clouds.
- Every kind of weather (clear, cloud, fog, rain, snow, thunder, unknown) draws for 2 seconds of animation without a problem.

## The APK

`rbsb-weather-android_0.4.0.apk` (about 22 MB with the Moon images) was downloaded from the
`test-builds` branch and checked here:

- its SHA-256 matches `SHA256SUMS`;
- the zip is intact;
- the manifest has the app ID `io.github.shanebl030glitch.rbsbweather`, version 0.4.0 (code 5), min SDK 29, target SDK 35, MainActivity and the INTERNET permission;
- both widget receivers are there, and so are the backup rules that keep API keys out of backups;
- it's signed (APK Signature Scheme v2) with the RBSB-Weather test key.

## Not tested: needs your phone

There's no Android device or emulator here. These need checking on a real phone:

- installing, and the app opening;
- the live Open-Meteo and MET Norway services;
- the look of the animated sky and its smoothness;
- swiping between places and pull to refresh;
- rotation, dark mode, and battery use with the sky animated;
- each keyed provider with your real keys (the tests use saved replies);
- playback and the slider by touch;
- the live warning feeds (MetService etc.) and earthquake feeds, notifications with the app closed, the Android 13+ permission request, and the Red alarm sound;
- the widget's looping animation on your launcher (some launchers may refuse many frames; it then shows a still picture), its battery use, and smoothness of the sky in the app;
- the widgets on your launcher: adding them, their size and look, the 30-minute self-update (Android decides exactly when), and tapping to open the app.

## Latest run

GitHub Actions run 44985012092: `TEST TOTALS: 136 run, 136 passed, 0 failed, 0 errors, 0 skipped`. The APK was built and published to `test-builds`. This report was updated afterwards (docs only), so the delivered APK comes from the next run of the same code.
