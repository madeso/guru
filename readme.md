# GUstavs Running Utility

Hello, this is my training and health app. Focus is on local storage without a need to connect to a external service (but possible)

## Features

- **Track**: choose an activity type and record time and GPS route. Types are grouped into foot (run, hike, trail run, wheelchair, walk), cycle (ride, e-bike, mountain bike, gravel, velomobile, handcycle and more), winter (skating, skiing, snowboard, snowshoe) and other sports (golf, racket sports, team sports, gym, yoga, dance and more). You can pause and resume, and tracking keeps running in the background through a foreground service notification. You can also pick the gear you use (for example shoes or a bike). By default the app selects the gear used on your last activity of the same type.
- **Heart rate**: pair a Bluetooth LE heart rate sensor (a chest strap or a watch that broadcasts heart rate using the standard Heart Rate Profile) in Settings. While tracking, the current BPM is shown live and recorded (not while paused). Activities show average and maximum heart rate and a heart rate chart. GPX exports include heart rate on track points (Garmin `TrackPointExtension`).
- **Steps, calories and water loss**: steps are counted with the phone's step counter for on-foot and other activity types. Calories are estimated from heart rate (when a sensor is connected and birth year and sex are set) or from the activity type and speed, and water loss is estimated from calories. All of these are approximate.
- **Routes**: plan a named route on an OpenStreetMap map by tapping points or drawing freehand, with undo and clear. By default new points and strokes become straight lines (strokes are simplified when you lift your finger). You can instead choose Foot or Bike routing: each tap or finished stroke is then snapped to paths with the public OSRM server at routing.openstreetmap.de, falling back to straight lines if that fails. The original taps and strokes are stored alongside the converted line. Any recorded activity can be saved as a route. On the Track screen you can choose a route to follow: it is drawn on the live map with the remaining distance, and a warning appears when you are more than 50 m off route.
- **Activities**: list of recorded activities with totals. Open one to see its stats, gear (each item's total distance, editable afterwards), route, heart rate and any followed route. You can also export it as GPX, save it as a planned route, or delete it.
- **Settings**: units (metric/imperial), theme, map style (simple offline drawing or OpenStreetMap), map servers (the tile URL and the OSRM routing server can be changed, for example to another tile style or a self-hosted server), keep screen on while tracking, profile (weight, birth year and sex for calorie estimates), gear (add shoes, bikes or other gear with the distance already used and an optional replace-at distance; see each item's total distance and activity count, with a warning when it is due for replacement; retire or delete gear), location provider (Android `LocationManager` or Google Play Services), GPS accuracy and update interval, heart rate sensor, export all activities as GPX, and delete all data (activities, planned routes and gear).

All data is stored on the device in a Room database. The only network access is downloading OpenStreetMap tiles (when that map style is selected and in the route planner) and, only when you choose Foot or Bike routing in the planner, sending the planned points to routing.openstreetmap.de.

### Permissions

- Location: needed to record routes.
- Notifications: shows the ongoing tracking notification.
- Physical activity: used only to read the step counter while tracking; optional.
- Nearby devices (Bluetooth): used only to find and connect to a heart rate sensor; never used to derive location.
- Internet: used only for OpenStreetMap tiles and opt-in route planner routing.

