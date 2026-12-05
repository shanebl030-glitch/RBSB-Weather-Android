# RBSB-Weather for Android — Session transcript

Created By Shane BlackbuRn

## 0.6.2 (2026-11-23)

**Shane:** "I was about to say before you made the change to keep it as is but we can mention it on the GitHub page update"

→ The 0.6.0 updater is restored unchanged: the code is exactly 0.6.0's, apart from the version number.
- The Play Protect warning is explained on the GitHub page: the README, and release notes ready to paste.
- The 0.6.1 test that forbade the install permission was removed with the rest of 0.6.1's changes.
- The checks that guard the updater (checksum, this app and newer, GitHub-only addresses) are back.

**Shane:** "okay time to update GitHub"
→ PR #3 was merged into `main` as a merge commit, keeping all the history. GitHub signs the merge commits it makes itself, as it did for PR #2. Claude's own commits stay unsigned.
- Creating the release isn't allowed from Claude's session, so Shane publishes `v0.6.2` himself, as he did for v0.5.2:
  - the notes from `docs/RELEASE_NOTES_0.6.2.md`;
  - `rbsb-weather-android_0.6.2.apk`, the exact file Shane installed (SHA-256 7293b0fa…0b16);
  - `SHA256SUMS`.

**Shane:** "can we add quite a few snapshots of the RBSB-Weather- Android"
→ Added 19 pictures to `docs/screenshots/`. They're shown on the GitHub page (README → Screenshots) and in the release notes.
- **From the emulator check** (Android 14, 0.6.2 code), which now also photographs each Wind layer: Forecast, Moon, Earth Flat and Globe, live clouds, the three Wind layers, Earthquakes, Settings, Weather Providers, Test connection, Check for updates, About, and sideways.
- **From the screen tests:** the warning banner and screen (with an example warning, labelled as such), the widget, and four animated skies.

## 0.6.1 (2026-11-23)

**Shane:** "First time I have had this when installing on the phone. 'Google Play Protect. Harmful app blocked. RBSB-Weather. This app may be harmful. Installing this app may put your device at risk. Learn more about Play Protect. Install anyway'"

**Cause:**
- The one big change from 0.5.2, which installed without a warning, was in-app updating. That meant the `REQUEST_INSTALL_PACKAGES` permission ("install other apps"), downloading APK files, and handing them to Android's installer through a file provider.
- Play Protect treats a sideloaded app that can install other apps as a possible "dropper", even when the only app it installs is itself.

**Decision:** rather than ask Shane to tap "Install anyway", take the capability out.
- The update check and notifications stay.
- The download goes through the phone's browser, the normal way to sideload. The app shows the published SHA-256 so the file can still be checked.
- 0.6.1 has no install permission and never downloads or installs an APK. A test checks the manifest and the code so it can't come back by accident.

**Not provable here:** whether Play Protect will accept 0.6.1. Its rules aren't published, and there's no Play Protect on the test emulator. Only installing on the phone shows it.

## 0.6.0 (2026-11-23)

**Shane:** "perfect." (He released 0.5.2 as v0.5.2.)
→ Following the roadmap, I went on to 0.6, the last desktop features on the list.

**What was done:**
- **Ported from the desktop:**
  - the update checks (`updates.py`), with Android's installer in place of the .deb;
  - Test connection (`diagnostics.py`);
  - the provider usage readouts;
  - the Wind tab (`wind.py`, `grib2.py` and `wind_panel.py`).
- **New for Android:** the temperature in the status bar, as the phone version of the tray icon.
- **The GRIB2 reader** was checked against the desktop's reader on the same 11 NOAA and test files: every sample point, missing-value count and checksum.
- **The emulator check (real Android 14):**
  - downloaded the real wind map from NOAA, showed it, and the streaks moved;
  - switched all three layers;
  - ran Test connection to the end;
  - checked GitHub for updates against the real v0.5.2 release (there was nothing newer).

**Problems found while testing:**
1. **A test of mine compared rows the wrong way round:** the south-first file is reversed on purpose. Fixed to match the desktop's test.
2. **The new Settings switches only answered a tap on the switch**, the same problem as the globe tick boxes. The whole row now works.
3. **Merging note:** PR #2 was merged after the first 0.6 commit had been pushed to that branch. So `main` and the `v0.5.2` tag include that unreleased code; the released APK is the tested 0.5.2 build (its checksum matches). The rest of 0.6 is on a new branch, `claude/android-0.6.0`.

## 0.5.2 (2026-11-23)

**Shane:** "1. the touch and drag to rotate the globe doesn't work. 2. the globe itself doesn't rotate when you tick rotate slowly."

**Causes (from the code, then proved by tests):**
1. **Drag:** the pinch-to-zoom handler also saw one-finger movement and took it before the drag handler.
2. **Rotate slowly:** each new position cancelled the globe picture being drawn in the background. On a phone a picture takes longer than a frame, so none ever finished while it moved. The tests used a simulated clock, so pictures always seemed to finish in time.

**Proof both ways:**
- New checks were run on a temporary copy of 0.5.1 (branch `repro/globe-turn-0.5.1`):
  - the stress test failed: the view turned 32° but only 1 picture was drawn;
  - on the emulator, neither Rotate slowly nor a drag changed the globe on screen.
- On 0.5.2 the drag check passed straight away.
- Rotate slowly first looked unchanged on the emulator. The screenshots showed my script had tapped the words "Rotate slowly", which didn't tick the box. The words can now be tapped too, and the check was run again (see TEST_REPORT.md).

## 0.5.1 (2026-11-22)

**Shane:** "Do a complete audit on the android because when I click on earth globe it crashes"

**How it was found:**
1. **Code review:** checked the globe's drawing, memory use, background work, and every `!!`,
   range and launched job across the app.
2. **Phone-like stress test** under Robolectric:
   - a 3× screen, animation on, earthquakes, four places, live clouds;
   - the Moon tab first, then the globe hard (zoom to the limit, spin, drag, pinch, double-tap).

   It passed, and it also passed on the exact 0.5.0 code. So the crash needed a real Android runtime.
3. **A real Android emulator on GitHub** (Android 14, Pixel 6 profile), driven by a script the way
   Shane uses the app. On the 0.5.0 build, tapping Earth Globe closed the app within 3 seconds.
   Android's log gave the reason: `IllegalArgumentException: ending radius must be > 0` at
   `EarthScreens.kt:434`, the glow round the globe, drawn before the globe had a size.

**Fixed and verified:**
- **The cause:** every radial gradient is now made safe, and the globe doesn't draw until it's measured.
- **On the emulator, the fixed build:**
  - opens the globe, zooms to 300%, spins and drags;
  - shows live clouds and 38 earthquakes;
  - then goes through every other screen, saves a Moon picture, rotates the phone, and leaves
    and reopens the app, all with no crash.
- **The emulator check now runs on every push.**
- **Crash reports:** added so a future crash on Shane's phone can be shared with its exact reason.
- **Memory hardening:** see CHANGELOG.

**Lesson:** Robolectric doesn't check everything real Android does. Drawing code is now also
tested on a real Android emulator.

## 0.5.0 (2026-11-22)

**Shane:** "now the next update"
→ The next stage on the roadmap: the Moon screen and the Earth map and globe,
with live clouds and earthquakes.

**What was done:**
- Ported the desktop's `earth.py` (where the Sun is overhead, day and night,
  twilight), `globe.py` (the globe projection), `sky.py` (the Sun, Moon and
  stars behind the globe) and `clouds.py` (live clouds, downloaded only when
  newer) to Kotlin.
- Built the Moon, Earth Flat and Earth Globe screens and bottom tabs.
- Ported the desktop's tests for these, using its PyEphem reference file.

**Shane, part-way through:** "use the images attached for icon on RBSB-Weather
Destop and Android" and "continue with the upgrade for Android".
→ The round version is the Android icon (it suits round launcher shapes); the
rounded square is the desktop icon (desktop 2.5.1, its own branch). I cut each
out of the black background with clean edges and made every size needed.

**Problems found while testing:**
1. **Bottom tabs took space,** so three older screen tests no longer found items on
   Robolectric's small default screen. Those tests now use a small modern phone's
   size (360 × 760 dp).
2. **The Flat/Globe switch didn't take a real tap** in the screen test (a semantic
   click worked, but a simulated finger tap, slow tap and tapping its text all
   didn't). I couldn't prove whether a phone would have the same problem, so I
   replaced it with standard tabs, which take a real tap in the test.
3. **The first globe picture was blank** (just the glow). The picture was taken
   before the globe had finished drawing in the background. A new test now draws
   the globe directly and checks it's filled and faces the right way, the
   picture waits for it, and the screen says "Drawing the Earth…" until it's ready.
4. **A new map test compared the wrong places** (sunlit ocean against a desert at
   night, which can be equally dark). It now compares the same desert at noon
   and at midnight.

**Tested:**
- 150 tests run, 150 passed (GitHub Actions run 44990253891).
- APK: checksum, version 0.5.0 (code 6), v2 signature, icon resources at every
  density, Earth maps included.
- Screen pictures of the Moon, Earth Flat and Earth Globe checked by eye.
- Not tested on a phone: gestures (pinch, drag, double-tap), speed of the globe
  and the live-cloud download on a real network.

## 0.4.0 (2026-11-22)

**Shane:** "okay, that looking really godd." (the widget now works)
→ Following his roadmap, I went straight on to 0.4: warnings and earthquakes.

**What was done:**
- I ported `alerts.py` and `quakes.py` to Kotlin.
- I added one shared checker, so the open app and the background check never
  notify the same thing twice.
- I added phone notifications, a background check (Android's WorkManager), the
  banner, badges, tags, chart shading, the widget's warning line, and the
  Warnings, Earthquakes and two Settings screens.

**Problems found while testing:**
1. A compile error: a `continue` inside a lambda isn't allowed in this Kotlin
   version. Rewritten.
2. Two screen tests tapped options that are now further down a longer screen.
   They now scroll to them first.
3. One build failed because Maven Central wouldn't send Robolectric's Android
   jars (twice in a row). The next run worked, and CI now caches them.
4. Taking screen pictures with Compose's built-in capture timed out here. The
   pictures are now drawn straight from the window.

**Tested:**
- 136 of 136 pass (run 44985012092).
- I looked at the screen pictures.
- Not tested on a phone. Still to check there:
  - the live warning feeds;
  - notifications, including with the app closed;
  - the permission request on Android 13+.

## 0.3.1 (2026-11-22)

**Shane:** "The widget doesn't work. Say Couldn't add widget".

**Cause:** in 0.3.0 I used a plain `View` as a spacer in the widget layout.
Android only allows a fixed set of view types in widgets, so the launcher
couldn't load it. My earlier tests drew the widget's pictures but never loaded
the layout the way a launcher does, so they missed this.

**Fix and tests:**
- First I added tests that load the widget the way a launcher does, and
  confirmed they failed with the same error (run 44976546841).
- Then I replaced the spacer with a FrameLayout.
- 101 of 101 now pass (run 44976754434).

**Still to check on your phone:**
- that the widget can be added;
- that its frames loop on your launcher.

If your launcher refuses that many pictures, the widget falls back to a still
picture.

## 0.3.0 (2026-11-22)

**Shane:** "the widget doesn't animate like it does on the desktop version. I want
the android to be a replica of RBSB-Weather desktop version. nothing missing."

**What I told him first:**
- Android home-screen widgets can't run live animation. The nearest is a short
  loop of frames drawn from the real sky.
- I'd list every desktop feature in PARITY.md, then build towards all of them.

**What was done:**
- I ported the desktop's animated scene in full instead of keeping the simpler
  Android sky: `scene.py`, `moon.py`, the Moon renderer, `forecast_strip.py`, the
  icons, and the desktop's playback rules.
- The widget became a looping animation drawn from that scene, with the desktop
  widget's text.
- Retries and staggered start-up now work as on the desktop.
- I wrote PARITY.md, which lists everything still to come with its version:
  0.4 warnings and earthquakes; 0.5 Moon and Earth; 0.6 Wind and the rest.

**Problems found while testing:**
1. **First CI run:** compiled first time; 92 of 94 passed. The sky card is now
   taller, so two screen tests had to scroll down to the parts below it.
2. **Looking at the pictures from the build:** the shade behind the mini forecast
   had a hard edge, because the gradient was round but the shape was squashed.
   It's now drawn squashed as a whole, as on the desktop, and blends in.
3. **Final run:** 98 of 98 passed.

**Tested:**
- 98 tests (GitHub Actions run 44974363240).
- I looked at the pictures of the sky, Moon, mini forecast and widget frames
  that the build saves.
- Not tested on a phone. Still to check there: the animation's smoothness,
  battery use, and whether your launcher shows the widget's frames.

## 0.2.0 (2026-11-22)

**Shane:** "It's a good start but there a lot that are missing".
→ I asked what to add first. **Shane** chose: "Warnings + earthquakes, "Moon,
Earth, Globe, Wind", Playback + mini forecast, Weather Providers".
→ Plan: 0.2 Weather Providers, playback and the mini forecast; 0.3 warnings and
earthquakes; 0.4 Moon and Earth; 0.5 Wind.
→ **Shane** (while 0.2 was being built): "The widget are missing as wel".
Widgets were added to 0.2.

**What was done:**
- The five keyed providers were ported from the desktop app's Python, along
  with its normaliser, and tested against the same saved replies the desktop
  tests use.
- Added the provider chain with recovery, the Weather Providers screen, API keys
  in their own private store (excluded from backups), forecast playback, the
  mini forecast in the sky, and the two home-screen widgets.
- Work is on a new branch, `claude/android-0.2.0` (built on 0.1.0). Nothing
  merged or released.

**Problems found while testing:**
1. **First CI run:** didn't compile. Two `kmh` helpers with the same name
   (MET Norway's and the new one). Now there's one.
2. **Second run:** 57 of 60 passed.
   - Tomorrow.io gave 6 days where the desktop app shows 5 (its free plan's
     length). Each provider is now kept to its plan's days. That was a real
     difference from the desktop.
   - Two mistakes in the tests themselves: one read an error that wasn't there,
     and one checked whether a text box was on screen instead of whether it
     existed.
3. **Third run:** 60 of 60 passed.

**Tested:**
- 60 tests run, 60 passed (GitHub Actions run 44970300356).
- The APK was checked here:
  - the checksum matches;
  - version 0.2.0 (code 2), min SDK 29, target SDK 35;
  - both widget receivers and the backup rules are present;
  - it's v2-signed with the test key.
- Not tested on a phone.

## 0.1.0 (2026-11-22)

**Shane:** "mind you a .apk break down for the phone maybe a way to go. is that
possible. don't start just advise me"
→ I recommended a native Android app (Kotlin with Jetpack Compose), staged
0.1 → 0.4.
→ **Shane:** "RBSB-Weather Desktop version and RBSB-Weather Android Version will
be two separate apps".
→ **Shane:** "okay start the android version".

**Decisions (Shane):**
- App ID: `io.github.shanebl030glitch.rbsbweather`.
- Android 10 and newer (minSdk 29).
- Building: he first chose to allow the build sites. claude.ai's network setting
  wasn't available in this kind of session, so GitHub Actions builds it instead.
- He created the empty `RBSB-Weather-Android` repository himself; I'm not
  allowed to create repositories.

**How it's built:** this workspace can't download Android tools (Google and
Gradle are blocked), so every compile and test run happens on GitHub Actions:

1. I push;
2. GitHub runs the unit and Robolectric screen tests;
3. GitHub builds the signed APK;
4. I read the results and the logs through the API.

The `main` branch only has the README. All the work is on
`claude/android-0.1.0`.

**Problems found while testing:**
1. **First CI run:** everything built and 15 of 16 tests passed. The one
   failure was a typo in the test (it set the wrong field name), not in the
   app. Fixed.
2. **Second CI run:** everything compiled first time and 27 of 28 tests
   passed. The failing screen test looked for the credit at the bottom of the
   page without scrolling to it; lists only build what's on screen. The test
   now scrolls down to it first.
3. **Getting the APK out:** GitHub's build files ("artifacts") are stored where
   this workspace can't download them. The workflow now also puts the newest
   test build on a `test-builds` branch. It's replaced each time with no
   history, and it isn't a release. I download it from there to check it, and
   so can you.

**Tested:**
- 31 tests run, 31 passed (unit, app behaviour, Robolectric screens, the sky).
- The APK's checksum, zip, manifest (app ID, version, permission) and test-key
  signature were checked here.
- Not tested on a phone yet: there's no device or emulator here.

Created By Shane BlackbuRn

**Shane (23 Nov):** "buy me a coffee to be $1.47 NZD", not as a new version and not announced. About now shows NZ$1.47 and the PayPal link asks for 1.47 NZD, with a new test for the link. There is no version bump or CHANGELOG entry; it ships with the next release.

## 0.7.0: 📍 My location (25 Nov)

**Shane:** "I'd like to add GPS tracking so if I travel to a different suburb or city or country it updates the widget. This is only for the android not the desktop app."

**What I built** (branch `claude/android-0.7.0`):
- Settings → **📍 Use my location** adds a special place, 📍 My location, that follows the phone. It moves once you're more than 1 km away and is named by Android's geocoder.
- **Widgets show my location** makes the widgets and the status-bar temperature show it.
- It updates when the app opens. With **Allow all the time**, the background check (about every 15 minutes) moves it and refreshes the widget while the app is closed.
- Android's own location service is used (no Google Play services). Coordinates are rounded to about 100 m. The desktop app is unchanged.
- The NZ$1.47 coffee change from 23 Nov ships with this version.

**Tested:** see TEST_REPORT.md: new unit, app and screen tests, plus an emulator step that moves the emulator from Auckland to Wellington. A real phone travelling still needs checking by Shane.

**Shane (25 Nov, testing 0.7.0 on his phone):** "It's just saying My Location not the actual suburb name, city or country."

**Cause:** the phone's own place-name lookup (Android's geocoder) gave no name. The test emulator has a working one, so the emulator check didn't show this.

**Fix:**
- If the phone can't name the spot, OpenStreetMap's Nominatim is asked, with the rounded position only.
- On Android 13 and newer, the phone's lookup uses the newer method with an 8-second limit.
- A My location that is still unnamed is named as soon as a name is found, without having to move.
- The log records where the name came from.
- The credit is in About; the privacy notes are updated.

**Shane (25 Nov):** "It's not showing the suburb that's a must. Also I need you to do a complete crush and bug audit for a stable release."

**Suburb:**
- The phone's geocoder named only the city, so OpenStreetMap was never asked.
- Names now carry how exact they are (suburb, city, region). If the phone doesn't give the suburb, OpenStreetMap is asked, at zoom 17, which includes the suburb.
- A city name already saved is replaced by the suburb next time the app looks, without having to move.

**Audit:**
- A new `Stability audit` workflow runs lint and, on Android 10, 12, 14 and 15, the walk-through plus 12,500 random events each.
- It found:
  - ANRs from making the Moon picture on the main thread;
  - My location getting no position on Android 10;
  - no fresh GPS position on Android 12;
  - 4 lint errors.
- All are fixed; see the CHANGELOG and TEST_REPORT.
- Two things I didn't change, because they're Shane's decision:
  - **The signing key:** the test signing key is in the public repository, so anyone could sign an APK that installs over RBSB-Weather. A private release key is needed for a stable release. Switching keys means one uninstall and reinstall.
  - **The version number** for a stable release.

**Shane (25 Nov):** "The images you just posted only show Auckland city and country New Zealand. not the suburb like Waiuku, Auckland or East Tamaki, Auckland or clarks beach auckland etc..."

**My reply:** those pictures were of the "Auckland" place the test adds by searching, not 📍 My location. The emulator check now moves the phone to his three examples. On Android 10, 12, 14 and 15, My location showed Waiuku, East Tāmaki and Clarks Beach. For Waiuku and Clarks Beach, OpenStreetMap supplied the town name because the phone only gave the wider area. The check also screenshots the My location forecast page.

**Shane (25 Nov):** suburb naming "must work worldwide, not just in New Zealand… tested with realistic location data from multiple countries and verified in the actual Android app". He also asked for a full crash and bug audit covering 11 areas, a detailed report, and no merge, tag or release until he has tested the release candidate on his phone.

**Worldwide naming:**
- OpenStreetMap's local areas are used in Shane's order (suburb, neighbourhood, quarter, city district, district, borough), then village, municipality, and town or city last.
- Administrative units and the city's own name are skipped.
- Tested on real replies from 29 places in 21 countries, and in the app on emulators at 8 world cities and Shane's 3 Auckland suburbs, on Android 10, 12, 14 and 15.

**Audit:** lint; walk-through; 65,000+ random events; restart, offline, permission, large-text, dark-mode, memory, frame and background checks on 4 Android versions and 3 screen sizes. Fixed:
- ANRs from the Moon picture and the cloud images made on the main thread;
- the globes making a 4 MB picture every frame;
- out of memory with a small heap;
- Android 10 and 12 location;
- warnings from the previous place showing after My location moved;
- hourly-at-most background GPS;
- lint errors.

Report: docs/AUDIT_REPORT_0.7.0.md. Release candidate: 0.7.0 from commit fc4d666 (SHA-256 4119fb1d…7d025), not merged, tagged or released.

## 0.7.1 (2026-11-26, test build)

**Shane (26 Nov):** "I've installed and tested 0.7.0 on my actual Android phone and have found several problems… 0.7.0 is not approved for stable release. Please do not merge, tag or publish anything." The desktop widget flickers; tapping the widget opens the app, which then immediately closes; the Moon flickers during the 24-hour playback. He asked for each to be reproduced, its root cause found and fixed properly with regression tests, a comparison with 0.6.2, emulator tests of the widget and animations, and a new APK, keeping the worldwide naming and the audit fixes, with nothing merged or published.

**How it was investigated:**
- A new `Widget check` workflow (Android 14 and 12 emulators) installs the 0.6.2 release and the new build in turn. For each it:
  - places the widget on the home screen through the launcher, as a person would;
  - films it, and measures frame-to-frame change and flashes;
  - taps it with the app closed, in the background, backed out of and already open (real taps and the widget's own intent), and checks the app is still open 2, 5 and 10 seconds later;
  - cold-starts the app from the widget's tap 15 times with the status-bar temperature on, and prints any native crash's backtrace and every thread's stack (from Android's tombstone);
  - films the 24-hour playback and tracks the Moon.
- Every 0.7.0 change was compared with 0.6.2 for the areas Shane listed: opening and closing, widget, Sun and Moon, playback, background and location updates, memory and image caching, activity lifecycle.

**Found and fixed** (details in the CHANGELOG):
- **Moon flicker:** caused by a 0.7.0 audit fix that showed no Moon until each new picture was made. Reproduced in a test (plain Moon in 718 of 720 playback frames) and on film. The last real Moon now stays until the next is ready.
- **Widget tap closing the app:** a native crash in Android's text drawing when two threads draw text into pictures at once. Caught on the emulator with the 0.7.0 candidate (main thread drawing the temperature icon, widget thread drawing its frames) and, once, with 0.6.2. Now no text is drawn into a picture off the main thread.
- **Widget flicker:** 0.7.0 redrew the widget several times within seconds (each redraw restarts its animation), and an approximate position's wobble moved My location. Redraws are now merged and skipped when nothing changed, and My location ignores wobble within the position's uncertainty. The emulator's launcher barely animates widgets, so this one couldn't be seen there; it's covered by tests.

**Later the same day:**
- The emulator's films of the playback turned out to show the sky still at "Now". Logging in a test build showed why: Play was pressed, then stopped within the same frame, because the sky's frame loop still had the playback range of 0 from before the forecast loaded. Each press also flashed the sky to the no-forecast daytime sky. This is a second cause of the Moon flicker, fixed, with a test that fails on the old code.
- The stability audit of the first fix caught an ANR on Android 15: a new cloud being made on the main thread. Fixed: nothing is made on the main thread but the very first cloud. It also caught a rare ANR from 0.4 (the warnings check holding a lock during a download). That one is recorded but not changed, since Shane asked for no unrelated changes.

**Not changed:** the worldwide naming, the 0.7.0 audit fixes, anything else. Nothing merged, tagged or released; PR #7 stays open.

## 0.7.2 (2026-11-27, release candidate)

**Shane (27 Nov, 06:41):** "I'm following the recommendation. I'll install and test 0.7.1 on my actual phone before requesting any further changes." No code changes, no merge, no tag, no release. The warnings-check ANR "must be addressed and tested before we approve a stable release."

**Shane (27 Nov, 06:44):** "I've completed testing 0.7.1 on my actual phone, and it seems quite stable. I'm happy to proceed to the next stage." He asked for four things:
1. Fix the outstanding ANR, with regression tests for slow connections, timeouts and failed downloads.
2. A final stability audit of the entire application: crashes, ANRs, memory, performance, battery, animations, widget, location naming, providers, warnings, offline recovery, background, Android versions, permissions and all features.
3. Regression testing against 0.6.2, 0.7.0 and 0.7.1.
4. A release candidate APK and a detailed report.

Nothing is to be merged, tagged or published until he approves.

**Done:**
- **The ANR:** the warnings and earthquake downloads no longer hold the lock the screen reads warnings under. The tests reproduce the freeze on the old code (the screen waited 2 to 4 minutes) and pass on the new (under 200 ms). They cover hanging, timed-out, trickling and refused connections.
- **Found by the audit:** a widget update could be reported as not responding on a slow connection, because it waited for the weather download. The update is now reported done first. A test covers it.
- **Final run:**
  - 224 of 224 tests pass;
  - lint has 0 errors;
  - the widget check, walk-through and stability audit results are in docs/AUDIT_REPORT_0.7.2.md;
  - the 24-hour playback on the emulator plays through the night with the real Moon in every frame.
- **Release candidate:** 0.7.2 (build 14), from commit 562c992. Nothing is merged, tagged or released.

**Shane (27 Nov, 17:43):** "I've completed testing 0.7.2 on my actual phone, including all the features and fixes, and everything is working great. I'm happy to approve 0.7.2 for the stable release." He asked for:
- production signing with a key he controls and backs up, never in GitHub, and not the public test key, explaining any uninstall and data loss before proceeding;
- the final release checks (tested commit, 224 tests, 0 lint errors, APK and signature, checksums, accurate report and notes);
- PR #7 merged, the tag v0.7.2, and the GitHub release with the APK, SHA256SUMS, audit report and notes;
- no new features or unrelated changes.

**Signing, without a reinstall:** APK key rotation. The release is signed with Shane's key plus a hand-over signed by the old test key, so it updates 0.6.2 and 0.7.x in place and keeps the data. After it, test-key updates are refused. Tested on emulators with a throwaway key; the first try showed Android refuses the hand-over unless the old key keeps the "permission" capability. The key is made by Shane on his own computer (docs/SIGNING.md), and given to the Release workflow only as encrypted secrets of a `release` environment that needs his approval for each run.

Created By Shane BlackbuRn

## 30 Nov – 2 Dec 2026: the Sun and Moon (0.7.3)

**Shane (30 Nov):** sent screenshots of the app and the widget (East Tāmaki, 07:41). The Sun was lower-left and the Moon's lit side faced upper-right, which looked inconsistent, and both rose on the left. Looking north from the Southern Hemisphere they should rise on the right. He asked for an investigation across Desktop, Android, the widget and the Galaxy Watch before any change: root cause, platforms, proposal, files, testing plan, performance, and how it fits the Watch's Stage 3.

**Found:**
- **Root cause:** the Sun and Moon were placed on a fixed arc by time between rise and set, always rising bottom-left, never from their real direction. Every platform shares the design: the desktop's `scene.py`, ported to Android, the widget, and copied to the Watch.
- **The Moon's lit side was in fact right** for the real sky; the Sun was in the wrong place (really low in the ESE, on the right).
- **Accuracy of the astronomy:** within 0.03 degrees of PyEphem, except the Moon's missing parallax (up to 1 degree).
- **Cloud drift** also assumed east was on the right.

**Shane (2 Dec):** approved:
- the Moon as it genuinely appears (true sky);
- the whole horizon;
- order: Android and widget, then Watch, then Desktop;
- versions: Android 0.7.3, Desktop 2.5.2, Watch 0.1.0-dev;
- the Watch's phone link continuing in parallel;
- the corrected sky in the private Watch beta.

He also asked for:
- the NASA Moon and approved look kept;
- wind and rain direction corrected;
- playback checked for the right date and time;
- no jumps at projection boundaries, and performance and battery kept;
- common reference tests on every platform and all six places, with seasonal and polar cases;
- the reference library, its version and the measured accuracy documented;
- before-and-after screenshots and recordings;
- all features and settings kept;
- separate branches, and no merge, release or production key without his approval.

**Done so far (branch `claude/android-astro-sky-0.7.3`):**
- the real positions (`SkyPositions.kt`) and the projection (`SkyProjection.kt`);
- the shared reference and spec (`docs/SKY_PROJECTION.md`, `sky_reference.json`, `scripts/astro/`);
- the scene changes and the tests;
- version 0.7.3 (build 15).

**Before pictures:** branch `claude/astro-before-pictures` adds only the picture test to main, for comparison. It is not for merging.

**Wrap fix (2 Dec):** the first round sky pictures showed a faint copy of the Sun's glow at the far edge for an Auckland sunrise well clear of the seam, because the copy was tested against the glow's width, not the disc's. Now the copy is only drawn while the disc overlaps the seam and fades in with the overlap. New test: `noCopyAtTheFarSideWhileTheDiscIsClearOfTheSeam`. `docs/SKY_PROJECTION.md` updated.

**Stability investigation (2 Dec):** the stability audit for 88f4ddd failed. Findings:
- the tablet emulator reported one location request still open 50 s after the background check started;
- on Android 15 the walkthrough couldn't read the screen at all (Pixel Launcher "isn't responding" from the start), so it also didn't find the temperature switch;
- two emulators stopped responding to adb, as in earlier runs.

To tell a real leak from a slow check: the background check can hold a request for up to about 45 s (20 s fused or network, then up to 20 s GPS). The audit now waits for every request to close and fails only if one is still open 120 s after the check started. It also prints the app's location registrations and log lines, so a leak can be traced. Same run on 0.7.2 (main) for comparison.

**Recordings:** the widget check now also keeps its two screen recordings of the forecast playback (0.6.2 and the new build) on the widget-shots branches, for Shane's visual review.

**Stability comparison (2 Dec):** the new audit was run on this branch (db162b9) and on 0.7.2 + the test fix (2a8097f); the old audit was also run on 0.7.2 (b142412).
- **This branch, wherever the emulator stayed up (Android 10, 12, 14, tablet):** every check passed. That includes no crash or ANR, memory levelling off, and every location request closed (the log shows each closing at its 20 s limit).
- **Emulators stopping responding:** Nexus 5 and Android 15 here; Android 12 and Nexus 5 on 0.7.2. The same environment problem appears on 0.7.2 with the same audit.
- **Added `LocationCleanupTest`,** so a real request leak would fail the unit tests.

**Stability investigation, conclusion (2 Dec):**
- **Location finding:** an audit timing problem, not a leak. Requests close at their 20 s limit; `LocationCleanupTest` passes on Android 10 and 14; the full audit on d936a8e passed on Android 10, 12, 15 and the tablet.
- **Android 15 finding:** a frozen emulator launcher; it passed on the re-runs.
- **New, existing in 0.7.2:** one ANR on Android 12 (main thread waiting for the emulator's software graphics). It didn't reproduce in 8 repeat runs (4 on 0.7.2, 4 on 0.7.3; branches `repro/anr-api31-*`, not for merging) or in the full audits. Left open and reported to Shane, to watch on his phone.
- **Nexus 5 emulator:** stopped responding in most runs on both versions. Random use on a small screen is under-tested.

Created By Shane BlackbuRn


### 3 Dec 2026: Android 14 memory check

Shane put the Galaxy Watch on hold (2 Dec, 20:24) and asked to focus on releasing Desktop 2.5.2 and
Android 0.7.3, including the outstanding stability checks. The Android 14 audit job on d936a8e had
hit its 170-minute limit; rerun, it failed one check: "memory still growing" (+31 MB at the last of
three check points, 188 MB). Not dismissed: every earlier audit's memory readings were compared
(0.7.2 main also reached 187 MB at one point and then dropped), and a memory soak was run on Android
14, twice each for 0.7.2 and 0.7.3 (48 rounds of tab changes, read every 6 rounds, then a memory
trim). Result: no leak in either version; memory levels off and returns to its start level after
the trim. The audit's memory check now reads the memory still held after a trim at each check point
(stricter thresholds: 15 MB / 20 MB). CI rerun on this change.

Created By Shane BlackbuRn

### 3 Dec 2026, 06:36: Option A, release candidate and rollback

Shane chose Option A (0.7.3 installed over 0.7.2 as a normal update: settings, saved places and
widgets kept, same package name, same production signing identity and lineage, no uninstall, all
stability checks passed first). Before proceeding he asked: can a production-signed release
candidate be built from the development branch without merging into main; and a safe rollback that
keeps his settings and saved places. Production signing needs his review and explicit approval.
Desktop: he is testing the supplied 2.5.2 .deb before approving PR #17. Watch stays on hold.

While checking versions for this, found that `Version.kt` on this branch still said 0.7.2 (shown in
About and compared by the updater). Fixed to 0.7.3, with `VersionTest` so it can't drift again.

Created By Shane BlackbuRn

### 3 Dec 2026: answers on the release candidate and rollback

**Signed RC from the branch without merging?** Yes. The Release workflow can't do it without changing
the `release` environment (main only, Shane's approval), which stays unchanged. Instead Shane signs
the CI build on his own PC with `scripts/sign-candidate.sh`, which repeats the workflow's signing and
checks the result. Dry run with a throwaway key: the same certificate history and capabilities as
the published 0.7.2.

**Rollback:** 0.7.2.1 (0.7.2 code, versionCode 16), signed the same way, installed as an update.

**Rehearsal** (throwaway key, Android 10/12/14/15): passed. The first run's FAIL lines were the
rehearsal script's own mistakes (it read Android's widget list wrongly; the second place's search
didn't match; Android 10 can't place a widget by automation); fixed and rerun.

**Stability audit on 656a05a:** Android 10, Android 12, the 5" phone and the tablet passed (the tablet's
single raw memory reading jumped 47 MB at the end while memory held after a trim grew 1 MB: the
new check working as intended). Android 14 and 15 were inconclusive (the emulator stopped responding:
system UI crash and launcher ANR on 14; no app crash or ANR recorded); rerun.

Rollback branch: unit tests failed on the slow-earthquake test's aged fixture (fixed on 0.7.3 in
1c14a44); cherry-picked; 227/227 pass.

Created By Shane BlackbuRn

### 3 Dec 2026, 08:29-08:32: "package conflicts" and a simpler process

Shane tried installing the test-signed 0.7.3 APK from the review files and got "App not installed
as package conflicts with an existing package". This was expected: that file isn't signed with his
key, so Android refused it and changed nothing (0.7.2 and his data untouched). He asked that any APK
meant for installation be clearly marked ready to install, for a straightforward update process
(nothing like the Galaxy Watch install), and simple Linux Mint signing steps including the
rollback, without weakening signing security or the release workflow.

Done: `scripts/sign-0.7.3-rc.sh` (one command, one password, rollback signed first, outputs named
READY-TO-INSTALL_ / ROLLBACK-ONLY-IF-NEEDED_), unsigned inputs renamed NOT-INSTALLABLE_needs-signing_,
and docs/HOW_TO_UPDATE_0.7.3.md. Tested with a throwaway key: success, wrong password, wrong key,
files already present, key in another place; nothing is written on any failure. The release
workflow and the `release` environment are unchanged. The kit is sent only once the Android 14 and
15 stability reruns pass.

Created By Shane BlackbuRn

### 3 Dec 2026, 08:39 to 10:00: all stability checks passed; final files

Shane asked for every file separately (no ZIP), clearly labelled, with SHA-256 checksums,
step-by-step instructions and a final consolidated test report. All remaining stability tests had to
be complete first. No merges or public releases until he has tested 0.7.3 on his phone and approved.

**Stability audit on 656a05a (run 46934084777):**
- Attempt 1: Android 10, Android 12, the 5" phone and the tablet passed.
- Attempt 2: Android 14 and 15 passed (memory held after a trim: +2/+2 MB and +2/+4 MB).
- The whole run succeeded.

**Rollback build audit (run 46939608115):**
- Passed on Android 10 and 14 and the tablet.
- Android 12: one "isn't responding" on 0.7.2's code. It was "no focused window", with the main
  thread idle and the emulator overloaded: the same kind as the one seen on main on 2 Dec. It has
  never been seen on 0.7.3. Recorded as open in the report.
- The 5" phone was inconclusive.

**Final report:** docs/AUDIT_REPORT_0.7.3.md (sent as TEST-REPORT_0.7.3.md). Release notes:
docs/RELEASE_NOTES_0.7.3.md. The guide lists all eight files and adds a checksum step. End-to-end
dry run of the exact files with a throwaway key: passed.

Created By Shane BlackbuRn

### 3 Dec 2026, 10:49 to 11:25: Windows signing (stopped by Shane)

Shane asked for a Windows PowerShell 5.1 version of the signing scripts (at work, no Linux), then
cancelled: he'll sign at home on Linux Mint with the kit sent at about 10:00, which is unchanged.

**Where it stopped (branch `repro/windows-signing`, not for merging; nothing delivered):**
- The first test on a real Windows PowerShell 5.1 machine found that newer apksigner (Android build
  tools 37) prints "V3.0 Signer: certificate ..." instead of "Signer #1 certificate ...", so the
  Windows script rejected the genuine input.
- After the fix, the second test failed on a strict-mode error in the script itself.
- Nothing was signed in either test, and the Windows scripts were never sent.
- The Linux kit is unaffected: Linux Mint's apksigner (31.0.2) prints the older form, and the kit
  was tested end to end with it.
- **Follow-up:** make `sign-candidate.sh` accept both forms, for newer apksigner versions. It was
  written and tested, then not committed, so the repository matches the kit Shane has.

Created By Shane BlackbuRn

### 3 Dec 2026, 17:21: Option 2: merge, then the Release workflow

Shane chose to have GitHub sign the release (no signing by hand), approved merging PR #12 into
main, and asked for these, with Desktop and the Galaxy Watch unchanged:
- all final CI checks passed before the merge;
- the same production signing identity and lineage;
- 0.7.3 installs over 0.7.2, keeping settings, saved places and widgets;
- a properly signed rollback available before he installs;
- the release kept as a private draft until he has tested it on his phone and approved publication;
- step-by-step guidance through the Release workflow.

**For the rollback without signing by hand:** a new "Rollback build" workflow, with the same
protections as Release (by hand, main only, the `release` environment with his approval). It
builds 0.7.2.1 from the fixed commit 1b619f4, checks that the app code is v0.7.2's apart from the
version, runs the tests (227/227), signs exactly as Release does, and makes a private draft
`v0.7.2.1-rollback` that is never published. Dry run with a throwaway key (branch
`repro/rollback-workflow`): passed. `release.yml` is unchanged. This commit runs full CI before the
merge.

Created By Shane BlackbuRn

### 3-4 Dec 2026: the final checks and the merge

**The final PR commit 8167078** (same app code as 656a05a):
- Passed: build and 246/246 tests, lint, emulator walk-through, widget check, and stability on
  Android 10, 12, 14 and the tablet.
- Android 15 failed once because of the test setup: Android's quick-settings panel stayed over the
  app. It passed on rerun.
- **The 5" phone (Nexus 5) was inconclusive five times:** the emulator process vanished in
  random-use round 3, with no app fault recorded.

**Shane chose option 1** (wait and retry), which failed again. A side-by-side check, with no app
change, found that the released 0.7.2 hits the same emulator fault (1 of 2 runs), while 0.7.3
passed 2 of 2. The runner's memory was ample.

**4 Dec, 07:17:** Shane approved proceeding on that evidence. He asked that the official job not
be recorded as passed, and for no more screenshots, videos or unnecessary repeat tests.
Documented in docs/AUDIT_REPORT_0.7.3.md, section 2a, and TEST_REPORT.md. PR #12 merged next.

Created By Shane BlackbuRn

### 4 Dec 2026, 09:24: 0.7.3 approved; README ready (PR #11)

Shane installed the production-signed 0.7.3 from the draft release over 0.7.2 on his Samsung phone,
checked it, and approved it for release.

**PR #11 (README: provider keys and privacy):** GitHub had reported a merge conflict. A trial merge
with main merged cleanly, so main was merged into the branch. Two edits for 0.7.3:
- "The latest release is 0.7.3 (4 December 2026)", with a link to the release notes;
- the updating note now covers 0.7.3 over 0.7.2.

README and transcript only: no app code, no rebuild, nothing published.

Created By Shane BlackbuRn


## 5 Dec 2026: Android 0.8.0, live weather to the Galaxy Watch (Phase D)

Shane approved Phase D (07:14): a separate `.dev` development app with the matching package and test key; production 0.7.3, its settings, places and widgets untouched; the Stage 1 snapshot format with real weather, forecasts, wind, warnings, place and astronomy; automatic sync, a 60-minute default background refresh (30/60/120) and manual refresh from phone and watch with rate limits; the 45-minute, 3-hour and 12-hour indicators kept; the latest weather sent when the watch reconnects; the Sun and Moon calculations and NASA Moon unchanged; tested on paired emulators before APKs for his devices. PR #4 stays unmerged; no production signing, merges or releases without his approval.

Raised at once: a Bluetooth-paired emulator test needs the Wear OS companion app signed in to the Play Store, which CI can't do. Instead: the phone's real payloads through the watch's real receiver on a Wear OS emulator, the .dev app beside a 0.7.3 stand-in on a phone emulator, and the decisive paired test on his own A22 and SM-R950.

Found while building: the watch already marks weather at 45 minutes, 3 hours and 12 hours; versionCode 16 is taken by the 0.7.2.1 rollback, so 0.8.0 is 17; the development branches must not replace `test-builds`.

Created By Shane BlackbuRn

## 5 Dec 2026 (16:05): updates while the phone is locked

Shane: when he opens or unlocks the phone, the widget takes a long time to update. It should update while the phone is locked too, so the watch keeps getting new weather. He asked for an investigation and an upgraded build. The watch scrolling work is on hold.

Found in the code: no background work fetched the weather reliably while the phone slept. The widget's 30-minute update downloaded after reporting itself done, so it was cut off and blocked from the network in Doze. The 15-minute check only read the saved forecast. The watch link's hourly fetch didn't redraw the widget. Background redraws were delayed past the end of the work, when Android may freeze the process.

Done (0.8.1, branch `claude/android-0.8.1`): an allow-while-idle alarm and an expedited job fetch the widget's place at the refresh setting while locked. Widgets and the status-bar temperature are redrawn before background work ends. The 15-minute check is a refresh backstop. Settings shows whether battery optimisation limits it, with a button to allow it. Covered by unit tests and an emulator test (locked, deep Doze, Android 13 and 14, app active and "rare").

Created By Shane BlackbuRn

Results (5 Dec, about 17:20): all tests pass (286), and the emulators fetched the weather while locked in deep Doze on Android 13 and 14. CI also found a real bug, fixed in this branch: the version comparison read "0.8.1-dev" as 0.8.0. In the emulator test the widget showed its placeholder text, and 0.8.0-dev did the same, so that comes from the test setup; the widget redraw is to be checked on Shane's phone. Delivered `rbsb-weather-android_0.8.1-dev_debug.apk` (SHA-256 2bcce360…) with a test guide. The stability audit was still running.

Created By Shane BlackbuRn


## 5 Dec 2026 (17:30 to 18:10): new session; stability audit completed and analysed

A new session continued from the handover package v1.0. Shane approved: complete the stability audit, rerun failed jobs once, analyse and compare, update the test reports, documentation-only commits, and handover v1.1. He asked that a rerun passing should not count as proof, and that the Nexus 5 memory failure be investigated properly. At 17:51 he questioned spending time on an emulator-specific problem; after the explanation he approved stopping the Nexus 5 investigation and **not** rerunning (17:58).

Result of run 47474529036: lint, Android 10, 12 and 14 and the tablet passed (the first conclusive Android 14 result since 0.8.0). Android 15 and the Nexus 5 did not pass one check, memory still growing after a trim. Both readings fell 21-27 MB within seconds of being taken, neither job grew steadily, no screens were leaked, and the 0.8.1 changes aren't on the path the check uses; compared with 0.8.0 on the same jobs, 0.8.1's memory is the same or lower except the Nexus 5 (+7 MB) and the tablet, both inside run-to-run variation. Recorded as not passed, interpreted as a measurement artefact; a better-settled reading and a test phone closer to the A22 are proposed for approval. The earlier Nexus 5 failures (0.7.3, the rollback, 0.8.0's first attempt) were the emulator freezing, not memory.

Documentation only: no app code, no test scripts, no builds or reruns (this commit skips CI). Shane tests 0.8.1-dev on his A22 next.

Created By Shane BlackbuRn

## 5 Dec 2026 (18:29 to 19:30): 0.8.2, the watch every 15 minutes while the phone is locked

Shane asked for the Galaxy Watch to keep getting updated weather about every 15 minutes while the phone is locked, the screen is off and the app is closed, investigated first and proposed, then (18:32) a fully working, tested update with all deliverables, and not to count it complete until he has tested and approved it on his phone and watch.

Investigation (code only, handover `24`): 15 minutes was already selectable for the phone's refresh, and the locked-phone fetch worked on emulators. The gap: the hand-off to the watch after a background fetch was a separate ordinary job, which Doze defers, so the watch could wait while the phone was up to date. Also: a reconnect waited for internet, the watch's interval had no 15, retries came every 5 minutes, and the log couldn't separate the steps. Confirmed that the refresh interval isn't part of the settings sent to the watch, so 15 minutes needs no watch update.

Shane approved items 1–5 and the emulator test extension (18:37), with diagnostics that separate scheduled, started, provider result, saved, widget updated, sent to the watch, and received by the watch where verifiable (a send is not a receipt).

Done (branch `claude/android-0.8.2`): the hand-off inside the background job; 15/30/60/120 for the watch with the shorter interval used only while a watch is connected; reconnects without internet, expedited with the watch's requests; retries in 5/10/15 minutes; the step-by-step refresh log with seconds and the card's last refresh / last handed to the watch / next refresh. Unit tests, and an emulator round that measures real 15-minute intervals in deep Doze. No new permissions, services, notifications or wake locks. The watch app is unchanged.

Created By Shane BlackbuRn

Measured (5 Dec, about 19:00 to 21:30): on Android 13 and 14 emulators locked in forced deep Doze at 15 minutes, every refresh handed the weather to the watch inside its job, with the phone idle and no crash. But Android held the ordinary allow-while-idle alarm back 5 to 11 minutes: gaps of 20:29 and 17:14 (Android 13) and 26:13 and 15:03 (Android 14) even with battery Unrestricted. With battery optimised, there were longer gaps and, on Android 14, no network for the app after about 25 minutes (the retries went 5, 10, 15 minutes as designed). Android's rules let apps exempted from battery optimisation set exact allow-while-idle alarms without any permission, so with Unrestricted the refresh alarm is now exact (no new permission; inexact as before otherwise). The emulator test's interval parser was fixed (an alarm logged during a running refresh had split it in two). The emulator walk-through was cancelled once because the emulator itself disappeared (infrastructure); it was re-run.

Created By Shane BlackbuRn

## 6 Dec 2026 (to about 00:45): 0.8.2-dev tested and delivered

Final code 46009b6. Build and test 293/293; Watch link, widget check passed; stability passed on Android 10, 12 (re-run after a Maven Central HTTP 429), 15, the Nexus 5 (every check, memory included) and the tablet. Android 14 stability was inconclusive: the emulator's own launcher stopped responding hundreds of times (environment), random use passed. The standalone emulator walk-through hung in CI three times on 0.8.2 and once on an unchanged-0.8.1 control (environment); the same walk-through passed on 0.8.2 inside the stability jobs.

Measured at 15 minutes, locked in deep Doze, battery Unrestricted: Android 14 refreshed at 15:00, 15:01 and 15:00 with the exact alarm; Android 13 at 15:00, then 23:07 (one exact alarm not delivered; the 15-minute check refreshed). Every refresh handed the weather to the watch inside its job. With battery optimised: about 28-minute gaps and no internet after 20–25 minutes of deep Doze.

Delivered: rbsb-weather-android_0.8.2-dev_debug.apk (SHA-256 a9348b5e…6b94, versionCode 19, test key; no new permissions or components), with install, changelog, test report, device test and diagnostics guides. Next: Shane's test on his A22 and Galaxy Watch6 Classic. Not merged, signed or released.

Created By Shane BlackbuRn

## 6 Dec 2026 (10:45 to about 13:00): 0.8.2 passed on Shane's phone; 0.8.3

Shane tested 0.8.2-dev on his Galaxy A22 and Watch6 Classic: locked from 07:27 to 10:30, refreshes 13:13 to 18:05 minutes apart (average 15:27), automatic recovery after a failure at 08:59:59, the watch showing "Updated just now" and a live Orange Strong Wind Warning for Upper Hutt. Watch battery 100% → 93% over the observed part. Hand-offs to Wear OS are not counted as confirmed receipts; what he saw on the watch is.

Found in his log: the refresh alarm and the watch link's own job sometimes downloaded at the same moment (two requests); error messages cut at 120 characters; Tomorrow.io (his primary, no key) attempted on every refresh. Shane asked for these to be fixed before release, as 0.8.3-dev.

Done (branch `claude/android-0.8.3`): the watch link downloads through the background refresh's shared, one-at-a-time gate and reuses a download under 2 minutes old; real request counts at the HTTP layer (log and Settings); whole error messages up to 600 characters, cleaned of addresses, keys and positions; providers without a key skipped (the primary too), preferences kept, Open-Meteo as the last resort. Tests for each; the emulator test compares the requests the app counted with those the log reports.

Created By Shane BlackbuRn

First CI run of 0.8.3 (99c4173): 299/299 tests; Watch link, widget check and the emulator walk-through passed; stability passed on Android 10, 12, 14 (the first conclusive Android 14 pass in 0.8.x) and the tablet; the Nexus 5 and Android 15 were inconclusive (the emulator stopped answering adb). The locked-phone test's new request check failed, usefully: the app counted more weather requests than the background log reported (4 vs 3, and 11 vs 5 and 18 vs 4 while offline). The cause was the in-app "keep fresh" loop running after the app left the screen, with its own retries. It now runs only while the app is visible. A job no longer retries in the same second after another's failure. Re-tested.

Created By Shane BlackbuRn
