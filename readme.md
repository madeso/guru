# GUstavs Running Utility

Hello, this is my training and health app. Focus is on local storage without a need to connect to a external service (but possible)

## Features

- **Track**: choose an activity type and record time and GPS route. Types are grouped into foot (run, hike, trail run, wheelchair, walk), cycle (ride, e-bike, mountain bike, gravel, velomobile, handcycle and more), winter (skating, skiing, snowboard, snowshoe) and other sports (golf, racket sports, team sports, gym, yoga, dance and more). You can pause and resume, and tracking keeps running in the background through a foreground service notification.
- **Activities**: list of recorded activities with totals. Open one to see its stats and route, export it as GPX, or delete it.
- **Settings**: units (metric/imperial), theme, map style (simple offline drawing or OpenStreetMap), keep screen on while tracking, location provider (Android `LocationManager` or Google Play Services), GPS accuracy and update interval, export all activities as GPX, and delete all data.

All data is stored on the device in a Room database. The only network access is downloading OpenStreetMap tiles when that map style is selected.

### Permissions

- Location: needed to record routes.
- Notifications: shows the ongoing tracking notification.
- Internet: used only for OpenStreetMap tiles.

