# RBSB-Weather for Android

Created By Shane BlackbuRn

## Getting started

Tap **+** at the top to add a city or town. Type at least two letters, then tap the place you want. You can save up to 50 places.

## Moving around

The tabs along the bottom: **Forecast**, **Moon**, **Earth**, **Wind** and **Warnings**. Everything else is in the menu (⋮).

## Your places

* Swipe left and right to move between your places. The dots at the top show which one you're on.
* Menu (⋮) → **My places** lists them. Tap one to show it, use the arrows to change the order, or the bin to remove it.

## 📍 My location

* Menu (⋮) → **Settings** → **📍 Use my location**. Android asks for location access: **approximate** is enough.
* **My location** is added to your places, shown with 📍. When you travel to another suburb, town or country (more than 1 km), it moves and gets that place's weather.
* **Its name** is the most specific local area there is, wherever you are in the world: the suburb, neighbourhood, quarter or district (whatever the country calls it), for example "East Tāmaki, Auckland", "Kreuzberg, Berlin" or "Trastevere, Rome". Where nothing smaller is named, it's the village, town or city ("Waiuku", "Marfa, Presidio County, Texas"). Your phone's own maps are asked first, and OpenStreetMap when the phone doesn't know the local area. If neither can name it (no internet, say), it shows **My location** with its coordinates until a name is found.
* It updates when you open the app. **Update my location now** updates it straight away.
* **Widgets show my location** (on by default): the home-screen widgets and the status-bar temperature show My location instead of the place you last looked at.
* **While the app is closed:** for the widget to follow you without opening the app, tap **Allow all the time…** and choose **Allow all the time** for Location. Then about every 15 minutes (when Android allows; it may wait longer to save battery) My location and the widget follow you.
* **Privacy:** your location stays on your phone. Only the rounded position (about 100 m) is sent, to your weather providers, the same as for any saved place, and to OpenStreetMap only when your phone can't name the spot.
* To stop, turn **Use my location** off, or remove 📍 My location in My places.

## Reading the screen

* **The sky** is the same animated sky as RBSB-Weather on the desktop. Its colour follows the Sun there, including dawn and dusk (and the long twilight of polar winters).
* **The Sun and Moon** are where they really are in that place's sky, as if you were looking towards the equator: north from New Zealand, Australia and the rest of the Southern Hemisphere, south from the Northern Hemisphere.
  * The whole horizon fits across the sky: the direction you're facing is in the middle, and the direction behind you is at both edges.
  * So from the Southern Hemisphere the Sun and Moon rise on the right (east) and set on the left (west); from the Northern Hemisphere they rise on the left and set on the right.
  * How high they climb, and where they rise and set, changes with the seasons. Near the poles the midnight Sun circles low through the sky; in polar winter the Sun stays below the horizon and the sky shows only twilight at midday.
  * If the Sun or Moon goes behind you, it slides off one edge and comes back in at the other.
* **The Moon** is shown in its real phase, lit on the side it really is lit in that sky (even when the Sun has set), whenever it's really above the horizon, so you'll often see both. By day it's pale, like the real daytime Moon. Stars come out at night.
* **Clouds** drift the way the wind is blowing towards, matching the view: east is on the right in the Southern Hemisphere and on the left in the Northern. The stronger the wind, the faster they go: about 2½ minutes to cross the sky in calm air, 70 seconds at 10 km/h, 30 seconds at 40 km/h, and no faster than 19 seconds in a gale. When the wind changes, they ease into it.
* **Rain** is slanted by the wind and splashes, **snow** drifts down, **fog** rolls past, and **thunderstorms** flash with lightning. When the weather changes, the sky blends into the new weather.
* In the sky: the temperature, the conditions, what it **feels like**, and today's **high and low**.
* **Mini forecast**: the bottom-right corner of the sky shows the next days: the name (Today, Tomorrow, then the weekday), an **animated icon**, the high and low, and the chance of rain. As many days fit as there's room for.
* Under the sky: when the weather was downloaded, or what went wrong.
* **Forecast playback**: under the sky, tap ▶ to play the next 24 hours at an hour a second (⏸ pauses), or drag the slider to any time in 15-minute steps. The sky shows that hour's weather, with the Sun and Moon exactly where they'll be at that moment. The card shows that hour's temperature, weather and chance of rain, marked "▶ Forecast for …". The clouds keep today's wind, because the hourly forecast has none. Tap **Now** to go back. Some providers have no hourly forecast, and the bar says so.
* **Details**: humidity, wind and gusts with the direction they come from, pressure, cloud cover, rain in the last hour, the UV index and sunrise and sunset.
* **Next 24 hours**: the orange line is the temperature; blue bars are the chance of rain. Swipe sideways to see later hours.
* **7-day forecast**: each day's animated icon, weather, high and low, chance of rain and how much is expected, and the strongest wind.

## Refreshing

* Pull the screen down, or tap ⟳, to update straight away.
* When the app starts, every saved place updates: the one on screen first, then the others 1½ seconds apart. A place updated in the last 2 minutes is skipped.
* If an update fails, it's tried again after 30 seconds, then 1 and 2 minutes, then every 5 minutes until it works (while automatic refresh is on).
* The weather updates by itself when it's older than your refresh setting (30 minutes unless you change it), while the app is open and when you come back to it.
* **While the phone is locked** (0.8.1), the weather for your widget's place (also the watch's place) still updates when it's older than your refresh setting ("Only when I pull down": every hour), so the widget, the status-bar temperature and the watch are already up to date when you look. It uses one download per refresh interval, the same as with the app open.
* **With a Galaxy Watch** (0.8.2): while a watch with RBSB-Weather Watch is connected, the background refresh runs at your refresh setting or the **Galaxy Watch** interval (15, 30, 60 or 120 minutes), whichever is shorter, and the new weather goes to the watch straight away, also while the phone is locked. With no watch connected, only your refresh setting counts, so no extra data is used.
* Android decides the exact moment of background work to save battery, so a refresh can sometimes come a few minutes late, especially when the phone has been lying still for a long time. With the battery **Unrestricted** (below), the refresh is timed exactly; Android allows that, with no extra permission, only for apps you've exempted from battery optimisation.
* If a background refresh fails (no internet, say), it's tried again after 5, then 10, then 15 minutes, and normally again once the phone is back online.
* **Settings → Updates while the phone is locked** says whether Android limits this. If it says **Limited by battery optimisation**, tap **Allow updates while locked** and confirm. On Samsung phones you can also choose Settings → Apps → RBSB-Weather → Battery → **Unrestricted**, and check the app isn't under Battery → Background usage limits → **Sleeping apps** or **Deep sleeping apps**.
* The card shows the **last weather refresh**, when the weather was **last handed to the watch**, the **next background refresh**, the **weather requests sent today** (counted as they're sent, per service) and any service **skipped for want of an API key**. One background download serves the app, the widget, the status-bar temperature and the watch: when two background jobs want the weather at the same moment, the second waits and reuses the first one's download (the log says "weather reused … no new request"). **Show the refresh log** lists each step with its time to the second: refresh scheduled, alarm fired, refresh started, weather service OK or failed, saved on the phone, handed to the watch, widget updated. "Handed to Wear OS" means the phone passed the weather on; the watch's own "Updated … ago" shows that it arrived. The log never contains the weather or your places.
* The last forecast for every place is kept on your phone, so it shows even without internet. It says **saved copy** and how old it is.

## Where the weather comes from

* By default **Open-Meteo** supplies the weather, with **MET Norway** (yr.no) as the backup. Both are free and need no account.
* The bottom of the screen names the service the forecast came from, and says when a backup is in use.

## Weather Providers

Menu (⋮) → **Settings** → **Weather Providers**.

* **Primary and backups:** the primary is asked first. If it fails, the backups are tried in order. Tap **Make primary** on any service, turn **Backup** on or off, and use the arrows to change the order of the backups.
* **Services with your own key:** OpenWeather, WeatherAPI.com, Visual Crossing, Tomorrow.io and Weather Underground. Each has a free plan. Tap **Details, key and test**, then **Get a key** to sign up on their website. Paste the key and tap **Save key**. A service without a key is skipped, even when it's your primary (0.8.3): it isn't asked at all, so there are no pointless attempts or error messages, and it's used as soon as you save its key. Your choice and order are kept. If every service you chose needs a key and none has one, Open-Meteo (free, no key) is used so the weather keeps working.
* **Test connection** asks that service for the place you're viewing and says whether it worked.
* **Usage:** after each update, a service that reports its limits shows them under its name: Tomorrow.io's requests left today and this hour, Visual Crossing's cost of the last update, OpenWeather's plan, or the Weather Underground station used.
* **Details** show each service's coverage, forecast length, hourly detail, free-use limits and credit.
* **Weather Underground** works for people who send data from their own weather station. Enter your station ID to use it; otherwise the nearest reporting station is used. It has no hourly forecast, so the 24-hour chart stays empty.
* **When the primary fails:** try it again at the next update, after 15, 30 or 60 minutes, or stay on the backup until you change something. **Use the primary now** asks the primary first straight away.
* To protect small free allowances, Tomorrow.io is asked at most every 10 minutes per place, and OpenWeather and Visual Crossing at most every 5 minutes; a refresh in between shows the forecast it already has.
* **Planned:** AccuWeather and Weatherbit, with the reasons they aren't in yet.
* **Your keys stay private:** they are kept in their own private storage on your phone, are never shown in messages, and are left out of phone backups.
* Your phone sends only the coordinates of your saved places (and what you type when searching). Nothing else, and there's no tracking.

## Weather warnings

RBSB-Weather shows official severe weather warnings for your saved places, and can also alert you when the forecast passes limits you choose.

* **Where official warnings come from:** New Zealand: MetService. United States: the US National Weather Service. Norway: MET Norway. Most of Europe (UK, Ireland, France, Germany, Spain, Italy and others): MeteoAlarm. Each warning is matched to your places by its own area. Elsewhere there's no official source yet; your own limits still work.
* **Where they show:** a banner across the sky, coloured by level, with when it ends and who issued it (tap it for the full warning); a badge next to the place in My places; tags on the 7-day forecast; shading on the 24-hour chart for the hours a warning is in force; and a line on the widget.
* **The ⚠ Warnings screen** (menu → Warnings) has each warning in full: its area, when it's valid, what's expected, what to do and who issued it. For rain it also shows how much rain RBSB-Weather's forecast has for the same hours. **Open on…** opens it on the issuer's website. **Mute this warning** takes it off the banner, badges and notifications; it stays listed, and comes back if it's upgraded or reissued.
* **Levels:** Red means take action now; Orange, take action; Yellow, be aware; a Watch means severe weather is possible. Warnings are shown as issued; their wording is never changed.
* **Notifications** when a warning is issued, upgraded (for example Orange to Red) or reissued. Each change is notified once, even after a restart. On Android 13 and newer the app asks once for permission to notify.
* **My own limits** (Settings → Weather Alerts): wind gusts, rain in a day, a high or low temperature past your limits, or any snow or thunderstorms. They come from RBSB-Weather's forecast, so they have a grey **MY LIMIT** badge and say "not official". Gust limits need gust forecasts: Open-Meteo gives them for every day, other providers only for today.
* **Settings → Weather Alerts** also lets you turn official warnings off, choose which levels to show, check every 15, 30 or 60 minutes, turn the banner and badges or notifications off, use an alarm sound for Red warnings, and notify only for the place on screen. The top shows which service covers each of your places and whether the last check worked.
* **While the app is closed,** Android checks about every 15 minutes at most (when there's a network), and sometimes later to save battery.
* **Always follow official advice.** RBSB-Weather passes warnings on; it doesn't replace your weather service, Civil Defence or emergency services.

## Earthquakes

Menu (⋮) → **Earthquakes** lists recent quakes (they're also dots on the **Earth** map and globe; **Show on the globe** turns the globe to them):

* **Colour** shows how recent: red in the last hour, orange in the last 6 hours, yellow in the last day, grey if older. **Size** shows the magnitude.
* Each shows its magnitude, place, depth, when, and how far it was from your nearest saved place. Tap it to open its page on GeoNet or USGS.
* **Notifications** for a quake of magnitude 4.5 or more within 300 km of one of your places, and for a major quake (7 or more) anywhere. Each is notified once, and only if it happened in the last 2 hours.
* **Settings → Earthquakes:** the past day or week; magnitude 2.5 and up or 4.5 and up; the notification magnitude and distance; check every 5, 10 or 30 minutes while the app is open.
* **Where quakes come from:** USGS for the whole world, and GeoNet for New Zealand quakes likely to have been felt (GeoNet's version is shown when both report the same quake). Nothing about you is sent: distances are worked out on your phone.
* For a large quake under the sea, the list and notification remind you to check your official tsunami advice. **RBSB-Weather is not an earthquake or tsunami warning service.** In New Zealand, follow Civil Defence and emergency mobile alerts. A long or strong quake near the coast is itself the warning: move to high ground straight away.
* On the **Earth** map and globe, tap a quake's dot for its details. Dots from the last hour pulse. Untick **Earthquakes** under the map to hide them. Tapping an earthquake notification opens the globe turned to that quake.

## Moon

The **Moon** tab shows the Moon as it looks tonight from the place on screen, turned the way you'd see it in that sky:

* the phase, how much is lit, its age in days, and whether it's growing (waxing) or shrinking (waning);
* when it rises and sets, how long it's in the sky, and how far away it is;
* the dates of the next new Moon, first quarter, full Moon and last quarter;
* the next 7 days, each with a small picture.

Tap **Save high-resolution image** to save a large (2048-pixel) picture of the Moon to your Pictures, in an RBSB-Weather folder. Times are shown in that place's time zone. The pictures are made from NASA's Moon images.

## Earth

The **Earth** tab shows day and night across the world as it is right now, with city lights on the night side. The switch at the top changes between **Earth Flat** (a map of the whole world) and **Earth Globe**.

* **Your places** are marked; the place on screen is highlighted with a card showing its time, temperature and whether it's day, twilight or night there. Tap another place to switch to it.
* ☀ marks where the Sun is overhead, and ● where the Moon is.
* **Flat:** pinch to zoom in (up to 4×) and drag to move around; double-tap to go back to the whole world.
* **Globe:** drag with one finger to turn it, pinch or use **+**/**−** to zoom, and double-tap to centre on the place on screen. **Rotate slowly** turns it by itself. Behind the globe are the real Sun, Moon and stars in their real positions, so you can see the Sun set behind the edge of the Earth as the day ends there.
* **Live clouds:** the Earth shows the latest satellite cloud picture. It's checked every hour and only downloaded when there's a newer one, and if it can't be downloaded the last one is kept. The line above the map says how old the clouds are. Untick **Live clouds** to turn them off (and stop the download).
* The picture is redrawn every 5 minutes, so the line between day and night moves on.
* A warning's **Show on Earth map** opens the map at that place.

## Wind

The **Wind** tab shows the world's weather on a globe, from NOAA's Global Forecast System (GFS):

* **🌬 Wind**, **🌡 Temperature** (2 m above the ground) or **🌧 Rain & snow** (the average rate over the few hours before). The key under the globe shows the colours in your units.
* **Moving streaks** follow the wind, whichever layer is showing. They move while **Animated sky** is on in Settings.
* Drag to turn the globe, pinch or use **+**/**−** to zoom, and **tap anywhere** for the wind speed and direction, the temperature and any rain or snow there.
* The line above the globe says which time the forecast is for. GFS gives a forecast every 3 hours, so it's never more than 90 minutes from now.
* About 400 KB is downloaded every 3 hours (from NOAA, or NOAA's copy on Amazon if that's busy). The last one is kept, so the tab works offline, and if a download fails the saved one is shown.

## Home-screen widgets

* Touch and hold an empty part of your home screen → **Widgets** → **RBSB-Weather**.
* The widget shows the same animated sky as the app, with the place and the provider under it, **↻** and the time of the last update (amber, with how long ago, when the weather is getting old), the temperature, conditions, and high and low. When there's room it also shows the mini forecast.
* **Resize it** (touch and hold it, then drag the edges): bigger widgets show more forecast days.
* **About the animation:** Android doesn't let widgets run live animation the way a desktop can. RBSB-Weather draws a few seconds of the sky and the widget loops them. It's redrawn every time the weather updates, so the Sun and Moon move on. If your phone's launcher won't take that many pictures, the widget shows a still picture instead. Turning off **Animated sky** in Settings also makes the widget still.
* The widgets show the place you last looked at in the app, or 📍 My location if you use it (see **📍 My location**). They update when the app does, and in the background whenever the weather is older than your refresh setting, also while the phone is locked (see **Refreshing**). Tap a widget to open the app.

## Galaxy Watch

RBSB-Weather Watch on a Galaxy Watch (or another Wear OS watch) shows this phone's weather. The watch needs no weather service or key of its own: the phone fetches the weather and sends it. Set it up in Menu (⋮) → **Settings** → **Galaxy Watch**.

* **Send the weather to my watch:** on by default. The watch gets the place your widgets show (📍 My location if you use it there), with the current weather, 48 hours and 7 days of forecast, wind, the warnings you see in the app (muted ones are left out), sunrise and sunset, the Moon, and your units and clock.
* **How it stays up to date:** whenever the phone gets new weather for that place (in the app, a widget or the background check), or the warnings change, it is sent within seconds. While a watch with the app is connected, the phone also refreshes in the background **every 15 minutes, every 30 minutes, every hour (the default) or every 2 hours**, or at your refresh setting if that's shorter, also while the phone is locked, and hands each new forecast to the watch in the same step (0.8.2). With no watch connected, the watch's background refresh does nothing and uses no data, and weather the watch already has is never sent again.
* **When the watch reconnects** (back in Bluetooth range, or turned on), it is sent the latest weather straight away, even without internet on the phone (it fetches new weather first only when the phone's copy is old and the phone is online). Wear OS also keeps the last weather and delivers it when the watch comes back.
* **Send to watch now:** fetches fresh weather (at most once a minute) and sends it. Opening the app on the watch with weather over 45 minutes old also asks the phone for fresh weather (at most once every 10 minutes).
* **On the watch:** the weather is marked as ageing after 45 minutes, outdated after 3 hours, and clearly old after 12 hours.
* **The status line** says whether the watch is connected, when the weather was last sent, and if anything stopped it.
* **Privacy:** the place's position is sent rounded to about 100 m. Everything goes only to your own watch through Wear OS, never to the internet.

## Settings

Menu (⋮) → **Settings**: temperature (°C or °F), wind speed (km/h, m/s, mph or knots), rain (mm or inches), 12- or 24-hour time, how often to refresh, and whether the sky is animated (turn it off to save battery).

* **Temperature in the status bar:** keeps the temperature of the place on screen at the top of your phone, as a quiet notification (the phone version of the desktop's tray icon). Tap it to open the app. Android 13 and newer need notifications allowed for RBSB-Weather.
* **Check for updates:** once a day, RBSB-Weather asks GitHub whether there's a newer version, and notifies you once if there is.

## Updates

Menu (⋮) → **Check for updates** shows your version and asks GitHub for the newest release. If there's a newer one, you see what's new, and:

* **Download and install** downloads it and checks it against the release's published checksums (`SHA256SUMS`), and that it really is RBSB-Weather for Android and newer. Then Android asks you to install it. The first time, Android asks you to allow installs from RBSB-Weather ("Install unknown apps"). Your places and settings are kept.
* **Skip this version** stops the reminder for that version.
* With **Check automatically** on (also in Settings), the app checks once a day and notifies you once about each new version.
* Nothing is ever installed without you, and Android refuses an update that isn't signed like the app you have.
* **Google Play Protect** may warn "Harmful app blocked" when you install RBSB-Weather, because it can install its own updates. That needs Android's "install other apps" permission, which Play Protect warns about for any app not from the Play Store. RBSB-Weather only ever installs RBSB-Weather, after checking it. Tap **Install anyway** to continue. The GitHub page explains it in full.

## Test connection

Menu (⋮) → **Test connection** checks how your phone reaches each weather service:

* finding it (DNS);
* connecting over IPv4 and over IPv6;
* the secure handshake;
* a real place search, and a forecast from each provider you use, each timed.

The summary says in plain words what's working and where any delay comes from. **Copy** or **Share** the report to send it to Shane. API keys never appear in it.

## If the weather won't load

* Check your phone has internet (try a web page).
* The screen shows what went wrong, for example "No internet connection".
* The saved copy stays on screen, and the app tries again when you pull down or when the next refresh is due.

## If the app closes unexpectedly

RBSB-Weather saves the reason on your phone. The next time you open it, it shows the details with **Copy** and **Share**, so you can send them to Shane. Nothing is sent unless you choose to send it.

## About

RBSB-Weather for Android is a separate app from RBSB-Weather for the desktop. Menu (⋮) → **About** shows the version and credits. The RBSB-Weather icon was designed by Shane BlackbuRn.

Created By Shane BlackbuRn
