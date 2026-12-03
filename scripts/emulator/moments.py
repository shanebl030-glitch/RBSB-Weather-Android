# Moments for the 0.7.3 visual review, with PyEphem's Sun and Moon positions for the captions.
# Created By Shane BlackbuRn
import ephem, math, json, datetime as dt
from zoneinfo import ZoneInfo
C = {"Auckland": (-36.8485, 174.7633, "Pacific/Auckland", "Auckland, New Zealand"),
     "Sydney": (-33.8688, 151.2093, "Australia/Sydney", "Sydney"),
     "London": (51.5074, -0.1278, "Europe/London", "London"),
     "New York": (40.7128, -74.0060, "America/New_York", "New York")}
def obs(c, utc):
    la, lo, tz, _ = C[c]; o = ephem.Observer(); o.lat = str(la); o.lon = str(lo); o.elevation = 0; o.pressure = 0
    o.date = ephem.Date(utc); return o
def pos(c, utc):
    o = obs(c, utc); s = ephem.Sun(o); m = ephem.Moon(o)
    # bright-limb position angle (Meeus 48.5) for the caption
    sa, sd, ma, md = float(s.g_ra), float(s.g_dec), float(m.g_ra), float(m.g_dec)
    chi = math.degrees(math.atan2(math.cos(sd)*math.sin(sa-ma), math.sin(sd)*math.cos(md)-math.cos(sd)*math.sin(md)*math.cos(sa-ma))) % 360
    return dict(sun_alt=round(math.degrees(s.alt),1), sun_az=round(math.degrees(s.az),1),
                moon_alt=round(math.degrees(m.alt),1), moon_az=round(math.degrees(m.az),1),
                moon_illum=round(m.moon_phase*100), moon_limb_pa=round(chi))
def local(c, y, mo, d, h, mi):
    z = ZoneInfo(C[c][2]); t = dt.datetime(y, mo, d, h, mi, tzinfo=z); return t.astimezone(dt.timezone.utc)
plan = []
def add(key, c, y, mo, d, h, mi, what):
    u = local(c, y, mo, d, h, mi); la, lo, tz, _ = C[c]
    lt = u.astimezone(ZoneInfo(tz))
    plan.append(dict(key=key, city=c, lat=la, lon=lo, tz=tz, what=what,
                     local=lt.strftime("%a %d %b %Y %H:%M %Z"), utc=u.strftime("%Y-%m-%d %H:%M UTC"),
                     epoch_ms=int(u.timestamp()*1000), **pos(c, u.strftime("%Y/%m/%d %H:%M:%S"))))
for c, (r, n, s) in {"Auckland": ((6,15),(13,10),(20,10)), "Sydney": ((5,55),(12,45),(19,35)),
                     "London": ((8,10),(11,50),(15,35)), "New York": ((7,25),(11,46),(16,10))}.items():
    k = c.lower().replace(" ", "")
    add(f"{k}-1-sunrise", c, 2026,12,4, *r, "just after sunrise")
    add(f"{k}-2-midday", c, 2026,12,4, *n, "solar noon")
    add(f"{k}-3-sunset", c, 2026,12,4, *s, "just before sunset")
    add(f"{k}-4-night", c, 2026,12,4, 23,0, "night")
# Moon phases (Auckland, and London for the Northern Hemisphere's view)
add("moon-1-waning-crescent-auckland", "Auckland", 2026,12,5, 5,0, "waning crescent before dawn")
add("moon-2-waxing-crescent-auckland", "Auckland", 2026,12,12, 21,45, "waxing crescent after sunset")
add("moon-3-first-quarter-auckland", "Auckland", 2026,12,17, 21,45, "first quarter")
add("moon-4-waxing-gibbous-auckland", "Auckland", 2026,12,20, 23,30, "waxing gibbous")
add("moon-5-full-auckland", "Auckland", 2026,12,25, 0,30, "full Moon")
add("moon-6-last-quarter-auckland", "Auckland", 2026,12,31, 6,30, "last quarter, morning")
add("moon-7-first-quarter-london", "London", 2026,12,17, 18,0, "first quarter (Northern Hemisphere)")
add("moon-8-full-london", "London", 2026,12,24, 23,30, "full Moon (Northern Hemisphere)")
json.dump(plan, open("moments.json", "w"), indent=1)
for p in plan: print(f"{p['key']:36s} {p['local']:28s} sun {p['sun_alt']:6.1f}/{p['sun_az']:5.1f}  moon {p['moon_alt']:6.1f}/{p['moon_az']:5.1f} {p['moon_illum']:3d}%")
