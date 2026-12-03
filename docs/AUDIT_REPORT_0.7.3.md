# RBSB-Weather for Android 0.7.3: final test report

Created By Shane BlackbuRn

**Status: release candidate, waiting for Shane's phone test.** Not merged, not released. The
release candidate is commit `656a05a` (GitHub Actions run 46934084795). Its test-signed APK has
SHA-256 `3c83d1679e7a0d9798297da2ce72d03bf427770c02e9e655aa71eaebef46a81f`. Shane signs it on his
own computer (docs/HOW_TO_UPDATE_0.7.3.md). Report date: 3 Dec 2026.

## What 0.7.3 changes

- **The Sun and Moon where they really are.** They are placed from their real direction and
  height, with the view looking towards the equator. In New Zealand they rise on the right.
- **The Moon's lit side and its parallax.**
- **Daylight and twilight** come from the Sun's height.
- **Clouds** drift the right way in both hemispheres.
- **Playback** shows the true sky for each moment.
- **Found while preparing the release candidate:** the app still said it was 0.7.2 (About,
  Updates, and the version the updater compares). Fixed, with `VersionTest`.

Nothing else in the app changed. Settings, saved places, widgets, permissions, the manifest and how
data is stored are the same as 0.7.2.

## Summary

| Check | Result |
|---|---|
| Automated tests (commit 656a05a) | **246 of 246 pass** |
| Lint | 0 errors |
| Sun and Moon accuracy | Against PyEphem/Astropy over 2,520 moments: Sun within 0.01°, Moon within 0.003° |
| Emulator walk-through (Android 14) | Passed. Every step worked, with 3 suburbs and 8 world places named correctly |
| Widget check (Android 12 and 14) | Every widget tap kept the app open. 0 of 30 cold starts crashed on each |
| Stability audit: walk-through, 2,500 random events and the audit scenarios | **Commit 656a05a: passed on Android 10, 12, 14 and 15, the 5" phone and the 10" tablet. Final commit 8167078: passed on Android 10, 12, 14 and 15 and the tablet; the 5" phone was NOT passed (inconclusive five times; section 2a), accepted by Shane on the side-by-side evidence** |
| Memory | No leak (memory soak below) |
| Update and rollback rehearsal (throwaway key) | **Passed on Android 10, 12, 14 and 15** |
| Signing script | Signs correctly. Stops, writing nothing, on every failure tried |
| On Shane's phone | **Not tested yet:** the next step |

## 1. Automated tests

246 run, 246 passed, 0 failed (run 46934084795). The new tests in 0.7.3:

- **`SkyPositionsTest`** checks the Sun's and Moon's positions, bright limb, parallactic angle and
  illumination against `sky_reference.json`. That's 2,520 moments: 7 places × 5 dates × every
  20 minutes.
- **`SkyProjectionTest`:**
  - 2,553 placements and 1,137 Moon turns;
  - the rising side in each hemisphere;
  - seasons, polar day and night;
  - no jumps;
  - playback and wind.
- **`MoonLitSideTest`** measures the lit side from the real Moon picture's pixels.
- **`SkyMomentsTest`** draws 50 fixed moments for review.
- **`LocationCleanupTest`** checks every location request is closed again, on Android 10 and 14.
- **`VersionTest`** checks that the version shown is the version installed.

## 2. Stability audit (run 46934084777, commit 656a05a)

| Device | Walk-through | Random use | Audit | Memory held after a trim, rounds 6→12 / 12→18 |
|---|---|---|---|---|
| Android 10 | passed | no crash, no ANR | all checks passed | +0 MB / +6 MB |
| Android 12 | passed | no crash, no ANR | all checks passed | +3 MB / +2 MB |
| Android 14 | passed | no crash, no ANR | all checks passed | +2 MB / +2 MB |
| Android 15 | passed | no crash, no ANR | all checks passed | +2 MB / +4 MB |
| 5" phone (Nexus 5) | — | no crash, no ANR | all checks passed | +4 MB / +1 MB |
| 10" tablet | — | no crash, no ANR | all checks passed | +1 MB / +1 MB |

**Android 14 and 15 needed a second attempt.** The first time, the emulator itself stopped
responding. On 14 the system UI crashed and the launcher froze. No crash or freeze of the app
was recorded. Both were rerun, as attempt 2 of the same run, and passed.

**The 5" phone passed for the first time.** Its emulator had stopped responding in earlier runs on
both 0.7.2 and 0.7.3.

**Audit scenarios:**
- restart and process death;
- offline use and recovery;
- location and notification permissions taken away;
- large text and dark mode;
- 90 tab changes;
- frame timing;
- nothing left running in the background (location requests, wake locks).

**Note seen on every Android 13+ run, on 0.7.2's code as well:** "notification note not seen". The
app shows "Notifications are turned off" in Settings only when the status-bar temperature is
switched on. At that point in the audit it's off, so the message isn't expected. This is the audit
check, not a fault.

## 2a. The final commit, and the 5" phone (Nexus 5) emulator

**The final pull-request commit `8167078`** has the same app code as 656a05a. It adds only the
Rollback build workflow, scripts and documents. Its checks, from run 47035819340 and the
build, emulator and widget runs:
- **Passed:**
  - the build and all 246 tests;
  - lint;
  - the emulator walk-through;
  - the widget check;
  - the stability audit on Android 10, 12 and 14 and the tablet;
  - Android 15, on its second attempt. On the first, Android's own quick-settings panel, opened by
    the random taps, stayed over the app, so the audit couldn't reach it. No app crash or freeze
    was recorded.
- **Not passed: the 5" phone (Nexus 5 profile), inconclusive in all five attempts.** Each time,
  the emulator process itself disappeared ("device not found") during the third of five
  random-use rounds, between ordinary taps. No app crash, "isn't responding" or low-memory
  warning was recorded first: the device had about 1.4 GB free and the app used about 205 MB.
  This official job is **not** counted as passed.

**Side-by-side check (run 47141180286, branch `repro/nexus5-diag`, not for merging, no app
change).** The same 5" phone test, twice each on the released 0.7.2 and on 0.7.3:

| App | Run 1 | Run 2 |
|---|---|---|
| 0.7.2 (released) | **the emulator vanished in round 3**, the same failure | passed all 5 rounds |
| 0.7.3 | passed all 5 rounds, no crash or freeze | passed all 5 rounds, no crash or freeze |

The runner had about 15 GB of memory available throughout, so the emulator wasn't killed for
lack of memory. The disappearing emulator also happens with the released 0.7.2, so it is a fault
of this emulator profile, not of 0.7.3. Why the official job hits it every time while the
side-by-side runs mostly don't is **not known**.

Only random use was rerun side by side. The 5" phone's full audit last passed on 656a05a.

**Decision:** Shane accepted the release candidate on this evidence (4 Dec 2026, 07:17), knowing
the official 5" phone job had not passed.

## 3. Memory

**One audit run (2 Dec) failed "memory still growing".** A single reading was 31 MB higher at the
end (188 MB). That is within what 0.7.2 also shows.

**To check it, a memory soak was run on Android 14,** twice on 0.7.2 and twice on 0.7.3. Each run
did 48 rounds of tab changes and read memory every 6 rounds. The result: **no leak in either
version.** Memory levels off. Single readings swing 20 to 40 MB as Android frees unused memory, and
after a memory trim memory is back to where it started (0.7.3: 131 → 133 MB and 166 → 167 MB).

**The audit now reads the memory still held after a trim at each check point.** It fails on
15 MB or more of growth in the last 6 rounds, or 20 MB from round 6 to 18. The old check allowed
25 MB on a single reading, so the new one is stricter. On the tablet, a raw reading jumped 47 MB
(which the old check would have failed) while the memory held grew 1 MB.

## 4. Updating from 0.7.2, and the rollback

Run 46937869215, branch `repro/upgrade-rehearsal`, not for merging. The rehearsal used a throwaway
key in place of Shane's:

- 0.7.2 was signed as the Release workflow signs it.
- 0.7.3 and the 0.7.2.1 rollback were signed by `sign-0.7.3-rc.sh`'s signing step with Linux Mint's
  apksigner.

Each was installed over the last on Android 10, 12, 14 and 15. The sequence was 0.7.2 → 0.7.3 →
0.7.2.1 → a later build.

At every step:
- **installed as an update**, with the same package name;
- **settings and places byte for byte the same;**
- **the home-screen widget still there, still bound, and tapping it opened the app** (not checked
  on Android 10, where the automation can't place a widget);
- no crash.

Also checked:
- **The original 0.7.2 is refused over 0.7.3** ("version downgrade"). That's why the rollback is
  0.7.2.1.
- **A build signed only with the test key is refused,** so the release identity holds.

**Limits of the rehearsal:**
- The last run's settings had one saved place, plus 19 settings. The first run had two (My
  location and Auckland), also byte for byte the same.
- API keys weren't set.

## 5. The rollback build, 0.7.2.1

Branch `claude/android-0.7.2.1-rollback`, not for merging. It is the 0.7.2 app (tag v0.7.2) with
versionCode 16 and versionName 0.7.2.1. Its app code differs from 0.7.2 only in `Version.kt`. It
also has two test changes: a test fix taken from 0.7.3 (sample earthquakes in a test had aged out
of the one-week window) and `VersionTest`.

| Check | Result |
|---|---|
| Automated tests | 227 of 227 pass (run 46939608194) |
| Emulator walk-through | passed |
| Widget check (Android 12) | passed. The Android 14 job couldn't start: the emulator download was corrupt |
| Stability audit (run 46939608115) | passed on Android 10 and 14 and the tablet. Android 12: **one "isn't responding"** (below). 5" phone: inconclusive (the emulator stopped responding) |

**The Android 12 "isn't responding" on 0.7.2's code.** It is the second one seen on 0.7.2's code
under random use on Android 12 (the first was on 2 Dec, on main):

- The reason was "Input dispatching timed out (no focused window)".
- The app's main thread was idle in Android's own event loop, not in app code.
- The emulator was overloaded at the time (load 7, the display server using 39% CPU, graphics
  errors logged).
- 0.7.3 hasn't shown it in any Android 12 run (four repeat runs and every audit).
- It's 0.7.2's existing behaviour, which Shane has used on his phone without problems. It doesn't
  affect 0.7.3. It matters only if he rolls back, and then it's the same app he has now.
- Still open: the cause isn't proven.

## 6. Signing script

`scripts/sign-0.7.3-rc.sh` and `scripts/sign-candidate.sh` were tested with a throwaway key.

- **Success:** both files signed and checked. The certificate history and capabilities are the same
  as the published 0.7.2.
- **It stops, writing no installable file, on:**
  - a wrong password;
  - the wrong key;
  - an input whose checksum doesn't match;
  - an input that is already production-signed;
  - output files already present.
- **If the key isn't at `~/rbsb-release-key/rbsb-release.p12`,** it asks for its path.
- **It signs the rollback first,** so a READY-TO-INSTALL file only exists once the rollback does.

The Release workflow and the GitHub `release` environment are unchanged.

## Not tested

- **Shane's phone:** his launcher, his widgets and data, real GPS, battery over a day, smoothness.
- **Real phones from other makers.**
- **Reinstalling the GitHub release over the release candidate.** The release would be rebuilt from
  the same code, with the same versionCode 15. Android allows a same-version reinstall with the same
  signature, but this hasn't been tried.
