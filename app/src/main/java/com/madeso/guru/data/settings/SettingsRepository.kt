package com.madeso.guru.data.settings

import com.madeso.guru.domain.AlertSound
import com.madeso.guru.domain.SoundKind
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.domain.ActivityMerge
import com.madeso.guru.domain.ExistingMatch
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.madeso.guru.domain.Speech
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.GoalReachedAction
import com.madeso.guru.domain.SpeechPart
import com.madeso.guru.domain.ActivityCalendar
import com.madeso.guru.domain.ActivityRowSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.BodyProfile
import com.madeso.guru.domain.CalendarMode
import com.madeso.guru.domain.DuplicateRules
import com.madeso.guru.domain.GhostMode
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HomeAgain
import com.madeso.guru.domain.HomeAgainAction
import com.madeso.guru.domain.HomeAgainNotify
import com.madeso.guru.domain.HomeAgainTrigger
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.HealthDeleteBehavior
import com.madeso.guru.domain.MapDataMode
import com.madeso.guru.domain.OverlapBasis
import com.madeso.guru.domain.PointEditSettings
import com.madeso.guru.domain.ServerUrls
import com.madeso.guru.domain.Sex
import com.madeso.guru.domain.TileProvider
import com.madeso.guru.domain.TileProviders
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeekStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Year

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class LocationProviderType(val label: String) {
    PLATFORM("Android"),
    FUSED("Play Services"),
}

enum class MapStyle(val label: String) { SIMPLE("Simple"), OSM("OpenStreetMap") }

enum class GpsAccuracy(val label: String) { HIGH("High"), BALANCED("Balanced") }

/** A paired Bluetooth LE heart rate sensor. */
data class HeartRateSensor(val address: String, val name: String)

/** The chosen week start, or the phone region's when none was chosen. */
fun AppSettings.effectiveWeekStart(locale: java.util.Locale = java.util.Locale.getDefault()): WeekStart =
    weekStart ?: WeekStart.forFirstDay(java.time.temporal.WeekFields.of(locale).firstDayOfWeek)

/** How a list of activities or routes is shown. Persisted by [name]. */
enum class CollectionView(val label: String) {
    LIST("List"),
    MAP("Map"),

    /** Activities only. */
    CALENDAR("Calendar"),
}

/** Health Connect sharing; everything is off until the user opts in. */
data class HealthConnectSettings(
    val enabled: Boolean = false,
    val writeTypes: Set<HealthDataType> = emptySet(),
    /** Export activities automatically when they finish. */
    val autoSync: Boolean = false,
    /** Use the latest weight from Health Connect for calorie estimates. */
    val readWeight: Boolean = false,
    val deleteBehavior: HealthDeleteBehavior = HealthDeleteBehavior.ASK,
    val lastSyncAt: Long? = null,
    /** App whose version wins when several apps recorded the same workout; null prefers versions with a route. */
    val preferredSourceApp: String? = null,
    /** When workouts of different apps are the same workout, for import and Choose source. */
    val duplicateRules: DuplicateRules = DuplicateRules(),
    /** Package names of apps whose workouts are never imported. */
    val skippedApps: Set<String> = emptySet(),
    /** What an import does with a workout that is the same as an activity already in Guru. */
    val existingMatch: ExistingMatch = ExistingMatch.FLAG,
    /** Line colours (ARGB) of the first and second activity on the duplicate compare screen. */
    val compareColors: Pair<Int, Int> = ActivityMerge.DEFAULT_COLORS,
)

data class AppSettings(
    val units: UnitSystem = UnitSystem.METRIC,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** First day of a statistics week; null follows the phone's region. */
    val weekStart: WeekStart? = null,
    /** Show weeks in statistics by number ("Week 48, 2026") rather than by dates. */
    val statsWeekNumbers: Boolean = false,
    val locationProvider: LocationProviderType = LocationProviderType.PLATFORM,
    val mapStyle: MapStyle = MapStyle.SIMPLE,
    val gpsAccuracy: GpsAccuracy = GpsAccuracy.HIGH,
    val gpsIntervalSeconds: Int = 2,
    val keepScreenOn: Boolean = true,
    /** Overlay with GPS details on the live tracking map. */
    val showGpsDetails: Boolean = false,
    /** Matching activities: show a map in every match. */
    val matchMaps: Boolean = true,
    /** Matching activities: leave out activities already linked to a route. */
    val matchOnlyUnlinked: Boolean = true,
    /** Panel with the heart rate sensor connection details while tracking, for troubleshooting. */
    val showSensorDetails: Boolean = false,
    /** While tracking or paused: only the numbers, without the map. */
    val trackDataView: Boolean = false,
    /** While tracking or paused on the map: the stats card shrunk to a small pill. */
    val trackStatsCollapsed: Boolean = false,
    /** Seconds counted down before an activity starts; 0 starts right away. */
    val startCountdownSeconds: Int = 0,
    /** Opt-in: look up each activity's weather on Open-Meteo, sending its rounded start position and time. */
    val weatherEnabled: Boolean = false,
    /** Turn the live tracking map so the direction of travel points up. */
    val rotateMap: Boolean = false,
    /** When maps may download tiles (offline maps). */
    val mapDataMode: MapDataMode = MapDataMode.ALWAYS,
    /** How the Activities and Routes tabs open; the menu switches between list and map. */
    val activitiesView: CollectionView = CollectionView.LIST,
    val routesView: CollectionView = CollectionView.LIST,
    /** Activity calendar: layout, weeks before and after this one in the recent view, and ghost activities. */
    val calendarMode: CalendarMode = CalendarMode.RECENT,
    val calendarPastWeeks: Int = ActivityCalendar.DEFAULT_PAST_WEEKS,
    val calendarFutureWeeks: Int = ActivityCalendar.DEFAULT_FUTURE_WEEKS,
    /** Show week numbers (numbered as for [statsWeekNumbers]) in front of each calendar week. */
    val calendarWeekNumbers: Boolean = false,
    val ghostMode: GhostMode = GhostMode.ALL,
    /** Types without ghosts when [ghostMode] is [GhostMode.SOME]. */
    val ghostHiddenTypes: Set<ActivityType> = emptySet(),
    /** Title and info slots of the rows in the activity list. */
    val activityRow: ActivityRowSettings = ActivityRowSettings(),
    /** Info slots and map of the rows in the route list. */
    val routeRow: com.madeso.guru.domain.RouteRowSettings = com.madeso.guru.domain.RouteRowSettings(),
    /** Point size and color on the editing map, and how far proportional moves reach. */
    val pointEdit: PointEditSettings = PointEditSettings(),
    /** When an interval moves to the next section: speak its prompt, and/or play a short sound. */
    val intervalVoice: Boolean = true,
    val intervalSound: Boolean = true,
    /** What [intervalSound], [goalSound] and [encouragementSound] play; see [alertSound]. */
    val intervalAlert: AlertSound = AlertSound(SoundKind.NOTIFICATION),
    val goalAlert: AlertSound = AlertSound(SoundKind.BEEP),
    val encouragementAlert: AlertSound = AlertSound(SoundKind.BEEP),
    /** Home again's repeated reminders; the first notification uses its channel's sound. */
    val homeAgainRepeatSound: Boolean = true,
    val homeAgainAlert: AlertSound = AlertSound(SoundKind.NOTIFICATION),
    /** Alerts when the GPS signal is lost and comes back while tracking, with their sounds. */
    val gpsAlerts: com.madeso.guru.domain.GpsAlertSettings = com.madeso.guru.domain.GpsAlertSettings(),
    val gpsLostAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}fall"),
    val gpsRegainedAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}rise"),
    /** Guidance while following a route: leaving and rejoining it, and turns ahead. */
    val routeAlerts: com.madeso.guru.domain.RouteAlertSettings = com.madeso.guru.domain.RouteAlertSettings(),
    val routeOffAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}fall"),
    val routeBackAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}rise"),
    val routeLeftAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}left"),
    val routeRightAlert: AlertSound = AlertSound(SoundKind.MELODY, melody = "${com.madeso.guru.domain.Songs.BUILT_IN_PREFIX}right"),
    /** The user's own melodies, which every [SoundUse] can play. */
    val songs: List<com.madeso.guru.domain.Song> = emptyList(),
    /** What is said when a section starts; see [Speech.render]. */
    val intervalSpeech: List<SpeechPart> = Speech.DEFAULT_PATTERN,
    /** The wording of spoken values, such as "heart rate {min} to {max}". */
    val speechPhrases: com.madeso.guru.domain.SpeechPhrases = com.madeso.guru.domain.SpeechPhrases.DEFAULT,
    /** The example section the voice settings preview. */
    val speechSample: com.madeso.guru.domain.SpeechSample = com.madeso.guru.domain.SpeechSample(),
    /** Text-to-speech rate and pitch, 1 = normal. */
    val speechRate: Float = 1f,
    /** When a start screen goal's time and distance are reached: notify, speak [goalSpeech], beep, then [goalAction]. */
    val goalNotify: Boolean = true,
    val goalVoice: Boolean = true,
    val goalSpeech: String = ActivityGoals.DEFAULT_SPEECH,
    val goalSound: Boolean = true,
    val goalAction: GoalReachedAction = GoalReachedAction.KEEP_GOING,
    /** The start screen goal kept for next time; only when [rememberGoal]. */
    val rememberGoal: Boolean = false,
    val savedGoal: ActivityGoal? = null,
    val speechPitch: Float = 1f,
    /**
     * Encouragement while tracking: every [encouragementDistanceMeters] and/or [encouragementMinutes] (0 = off),
     * speak [encouragementText] and/or play a sound.
     */
    val encouragementEnabled: Boolean = false,
    val encouragementDistanceMeters: Int = com.madeso.guru.domain.Encouragement.DEFAULT_DISTANCE_METERS,
    val encouragementMinutes: Int = com.madeso.guru.domain.Encouragement.DEFAULT_MINUTES,
    val encouragementVoice: Boolean = true,
    val encouragementSound: Boolean = true,
    val encouragementText: String = com.madeso.guru.domain.Encouragement.DEFAULT_TEXT,
    /** "Home again": react when the phone joins one of [homeWifis], after [homeAgainMinutes] of tracking. */
    val homeAgainEnabled: Boolean = false,
    /** Names of the home Wi-Fi networks, sorted. */
    val homeWifis: List<String> = emptyList(),
    val homeAgainMinutes: Int = HomeAgain.DEFAULT_MINUTES,
    val homeAgainAction: HomeAgainAction = HomeAgainAction.DEFAULT,
    val homeAgainNotify: HomeAgainNotify = HomeAgainNotify.DEFAULT,
    /** Seconds between notifications for [HomeAgainNotify.REPEAT]. */
    val homeAgainNotifySeconds: Int = HomeAgain.DEFAULT_NOTIFY_SECONDS,
    val homeAgainTrigger: HomeAgainTrigger = HomeAgainTrigger.DEFAULT,
    /** Whether Guru keeps [knownWifis]; off by default. */
    val rememberWifis: Boolean = false,
    /** Networks Guru saw the phone connect to, newest first, offered when choosing homes. */
    val knownWifis: List<String> = emptyList(),
    val startScreen: StartScreen = StartScreen.TRACK,
    /** Open Track instead of [startScreen] while an activity is being recorded. */
    val trackWhileRecording: Boolean = true,
    /** Bottom bar tab shown most recently, for [StartScreen.LAST_USED]. */
    val lastTab: StartScreen? = null,
    /** The Track start screen's last choices ([com.madeso.guru.domain.StartPresets.encodeLast]), restored on reopening. */
    val lastStartSelection: String? = null,
    val heartRateSensor: HeartRateSensor? = null,
    val weightKg: Double? = null,
    val birthYear: Int? = null,
    val sex: Sex? = null,
    /** All map tile providers: built-in (possibly edited) followed by the user's own. */
    val tileProviders: List<TileProvider> = TileProviders.builtIn,
    /** The provider used for OpenStreetMap maps and the route planner. */
    val tileProvider: TileProvider = TileProviders.builtIn.first(),
    /** Recoloring applied to OpenStreetMap tiles. */
    val mapColors: MapColors = MapColors.NORMAL,
    /** Colours of the track, planned route and GPS accuracy drawn on maps. */
    val mapLineColors: MapLineColors = MapLineColors(),
    /** OSRM server used by the route planner's Foot and Bike routing. */
    val routingServerUrl: String = ServerUrls.DEFAULT_ROUTING_URL,
    val healthConnect: HealthConnectSettings = HealthConnectSettings(),
) {
    /** The sound chosen for [use]. */
    fun alertSound(use: SoundUse): AlertSound = when (use) {
        SoundUse.INTERVAL -> intervalAlert
        SoundUse.GOAL -> goalAlert
        SoundUse.ENCOURAGEMENT -> encouragementAlert
        SoundUse.HOME_AGAIN -> homeAgainAlert
        SoundUse.GPS_LOST -> gpsLostAlert
        SoundUse.GPS_REGAINED -> gpsRegainedAlert
        SoundUse.ROUTE_OFF -> routeOffAlert
        SoundUse.ROUTE_BACK -> routeBackAlert
        SoundUse.ROUTE_LEFT -> routeLeftAlert
        SoundUse.ROUTE_RIGHT -> routeRightAlert
    }

    /** Whether [use] plays its sound at all. */
    fun soundOn(use: SoundUse): Boolean = when (use) {
        SoundUse.INTERVAL -> intervalSound
        SoundUse.GOAL -> goalSound
        SoundUse.ENCOURAGEMENT -> encouragementSound
        SoundUse.HOME_AGAIN -> homeAgainRepeatSound
        SoundUse.GPS_LOST -> gpsAlerts.lostSound
        SoundUse.GPS_REGAINED -> gpsAlerts.regainedSound
        SoundUse.ROUTE_OFF -> routeAlerts.cue(com.madeso.guru.domain.RouteAlert.OFF_ROUTE).sound
        SoundUse.ROUTE_BACK -> routeAlerts.cue(com.madeso.guru.domain.RouteAlert.BACK_ON_ROUTE).sound
        SoundUse.ROUTE_LEFT -> routeAlerts.cue(com.madeso.guru.domain.RouteAlert.TURN_LEFT).sound
        SoundUse.ROUTE_RIGHT -> routeAlerts.cue(com.madeso.guru.domain.RouteAlert.TURN_RIGHT).sound
    }

    fun profile(currentYear: Int = Year.now().value): BodyProfile = BodyProfile(
        weightKg = weightKg ?: BodyProfile.DEFAULT_WEIGHT_KG,
        age = birthYear?.let { currentYear - it }?.takeIf { it in 1..120 },
        sex = sex,
    )

    companion object {
        val GPS_INTERVAL_OPTIONS = listOf(1, 2, 5, 10)
        val COUNTDOWN_OPTIONS = com.madeso.guru.domain.StartCountdowns.OPTIONS
    }
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val dataStore = context.settingsDataStore

    private object Keys {
        val UNITS = stringPreferencesKey("units")
        val THEME = stringPreferencesKey("theme")
        val WEEK_START = stringPreferencesKey("week_start")
        val STATS_WEEK_NUMBERS = booleanPreferencesKey("stats_week_numbers")

        /** Replaced by [WEEK_START]; read once so an earlier choice is kept. */
        val LEGACY_WEEK_END = stringPreferencesKey("week_end")
        val PROVIDER = stringPreferencesKey("location_provider")
        val MAP_STYLE = stringPreferencesKey("map_style")
        val ACCURACY = stringPreferencesKey("gps_accuracy")
        val INTERVAL = intPreferencesKey("gps_interval_seconds")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_GPS_DETAILS = booleanPreferencesKey("show_gps_details")
        val MATCH_MAPS = booleanPreferencesKey("match_maps")
        val MATCH_ONLY_UNLINKED = booleanPreferencesKey("match_only_unlinked")
        val SHOW_SENSOR_DETAILS = booleanPreferencesKey("show_sensor_details")
        val TRACK_DATA_VIEW = booleanPreferencesKey("track_data_view")
        val TRACK_STATS_COLLAPSED = booleanPreferencesKey("track_stats_collapsed")
        val START_COUNTDOWN = intPreferencesKey("start_countdown_seconds")
        val WEATHER_ENABLED = booleanPreferencesKey("weather_enabled")
        val ROTATE_MAP = booleanPreferencesKey("rotate_map")
        val MAP_DATA_MODE = stringPreferencesKey("map_data_mode")
        val ACTIVITIES_VIEW = stringPreferencesKey("activities_view")
        val ROUTES_VIEW = stringPreferencesKey("routes_view")
        val CALENDAR_MODE = stringPreferencesKey("calendar_mode")
        val CALENDAR_PAST = intPreferencesKey("calendar_past_weeks")
        val CALENDAR_WEEK_NUMBERS = booleanPreferencesKey("calendar_week_numbers")
        val CALENDAR_FUTURE = intPreferencesKey("calendar_future_weeks")
        val GHOST_MODE = stringPreferencesKey("ghost_mode")
        val GHOST_HIDDEN = stringSetPreferencesKey("ghost_hidden_types")
        val ROW_TIME_OF_DAY = booleanPreferencesKey("row_title_time_of_day")
        val ROW_ROUTE_NAME = booleanPreferencesKey("row_title_route_name")
        val ROW_BOTTOM_LEFT = stringPreferencesKey("row_bottom_left")
        val ROW_TOP_RIGHT = stringPreferencesKey("row_top_right")
        val ROW_BOTTOM_RIGHT = stringPreferencesKey("row_bottom_right")
        val ROW_MAP = stringPreferencesKey("row_map")
        val ROUTE_ROW_BOTTOM_LEFT = stringPreferencesKey("route_row_bottom_left")
        val ROUTE_ROW_TOP_RIGHT = stringPreferencesKey("route_row_top_right")
        val ROUTE_ROW_BOTTOM_RIGHT = stringPreferencesKey("route_row_bottom_right")
        val ROUTE_ROW_MAP = stringPreferencesKey("route_row_map")
        val ROUTE_ROW_TRACK_COLOR = booleanPreferencesKey("route_row_track_color")
        val EDIT_POINT_SIZE = floatPreferencesKey("edit_point_size")
        val EDIT_POINT_COLOR = stringPreferencesKey("edit_point_color")
        val EDIT_INFLUENCE = doublePreferencesKey("edit_influence_meters")
        val EDIT_LINE_COLOR = intPreferencesKey("edit_line_color")
        val INTERVAL_VOICE = booleanPreferencesKey("interval_voice")
        val INTERVAL_SOUND = booleanPreferencesKey("interval_sound")
        val INTERVAL_SOUND_KIND = stringPreferencesKey("interval_sound_kind")
        val INTERVAL_NOTIFICATION_SOUND = stringPreferencesKey("interval_notification_sound")
        val INTERVAL_MELODY = stringPreferencesKey("interval_melody")
        val GOAL_SOUND_KIND = stringPreferencesKey("goal_sound_kind")
        val GOAL_NOTIFICATION_SOUND = stringPreferencesKey("goal_notification_sound")
        val GOAL_MELODY = stringPreferencesKey("goal_melody")
        val ENCOURAGEMENT_SOUND_KIND = stringPreferencesKey("encouragement_sound_kind")
        val ENCOURAGEMENT_NOTIFICATION_SOUND = stringPreferencesKey("encouragement_notification_sound")
        val ENCOURAGEMENT_MELODY = stringPreferencesKey("encouragement_melody")
        val HOME_AGAIN_REPEAT_SOUND = booleanPreferencesKey("home_again_repeat_sound")
        val HOME_AGAIN_SOUND_KIND = stringPreferencesKey("home_again_sound_kind")
        val HOME_AGAIN_NOTIFICATION_SOUND = stringPreferencesKey("home_again_notification_sound")
        val HOME_AGAIN_MELODY = stringPreferencesKey("home_again_melody")
        val GPS_ALERTS = booleanPreferencesKey("gps_alerts_enabled")
        val GPS_LOST_SECONDS = intPreferencesKey("gps_lost_seconds")
        val GPS_LOST_SOUND = booleanPreferencesKey("gps_lost_sound")
        val GPS_LOST_VOICE = booleanPreferencesKey("gps_lost_voice")
        val GPS_LOST_TEXT = stringPreferencesKey("gps_lost_text")
        val GPS_REGAINED_SOUND = booleanPreferencesKey("gps_regained_sound")
        val GPS_REGAINED_VOICE = booleanPreferencesKey("gps_regained_voice")
        val GPS_REGAINED_TEXT = stringPreferencesKey("gps_regained_text")
        val GPS_LOST_SOUND_KIND = stringPreferencesKey("gps_lost_sound_kind")
        val GPS_LOST_NOTIFICATION_SOUND = stringPreferencesKey("gps_lost_notification_sound")
        val GPS_LOST_MELODY = stringPreferencesKey("gps_lost_melody")
        val GPS_REGAINED_SOUND_KIND = stringPreferencesKey("gps_regained_sound_kind")
        val GPS_REGAINED_NOTIFICATION_SOUND = stringPreferencesKey("gps_regained_notification_sound")
        val GPS_REGAINED_MELODY = stringPreferencesKey("gps_regained_melody")
        val INTERVAL_SONGS = stringPreferencesKey("interval_songs")
        val INTERVAL_SPEECH = stringPreferencesKey("interval_speech_pattern")
        val SPEECH_PHRASES = stringPreferencesKey("speech_phrases")
        val SPEECH_SAMPLE = stringPreferencesKey("speech_sample")
        val ENCOURAGEMENT = booleanPreferencesKey("encouragement_enabled")
        val ENCOURAGEMENT_DISTANCE = intPreferencesKey("encouragement_distance_meters")
        val ENCOURAGEMENT_MINUTES = intPreferencesKey("encouragement_minutes")
        val ENCOURAGEMENT_VOICE = booleanPreferencesKey("encouragement_voice")
        val ENCOURAGEMENT_SOUND = booleanPreferencesKey("encouragement_sound")
        val ENCOURAGEMENT_TEXT = stringPreferencesKey("encouragement_text")
        val GOAL_NOTIFY = booleanPreferencesKey("goal_notify")
        val GOAL_VOICE = booleanPreferencesKey("goal_voice")
        val GOAL_SPEECH = stringPreferencesKey("goal_speech")
        val GOAL_SOUND = booleanPreferencesKey("goal_sound")
        val GOAL_ACTION = stringPreferencesKey("goal_action")
        val GOAL_REMEMBER = booleanPreferencesKey("start_goal_remember")
        val GOAL = stringPreferencesKey("start_goal")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val HOME_AGAIN = booleanPreferencesKey("home_again_enabled")
        /** The single home network of older versions, read as one of [HOME_WIFIS]. */
        val HOME_WIFI = stringPreferencesKey("home_again_wifi")
        val HOME_WIFIS = stringSetPreferencesKey("home_again_wifis")
        val HOME_AGAIN_MINUTES = intPreferencesKey("home_again_minutes")
        val HOME_AGAIN_ACTION = stringPreferencesKey("home_again_action")
        val HOME_AGAIN_NOTIFY = stringPreferencesKey("home_again_notify")
        val HOME_AGAIN_NOTIFY_SECONDS = intPreferencesKey("home_again_notify_seconds")
        val HOME_AGAIN_TRIGGER = stringPreferencesKey("home_again_trigger")
        val KNOWN_WIFIS = stringPreferencesKey("home_again_known_wifis")
        val REMEMBER_WIFIS = booleanPreferencesKey("home_again_remember_wifis")
        val START_SCREEN = stringPreferencesKey("start_screen")
        val TRACK_WHILE_RECORDING = booleanPreferencesKey("track_while_recording")
        val LAST_TAB = stringPreferencesKey("last_tab")
        val LAST_START_SELECTION = stringPreferencesKey("last_start_selection")
        val HR_ADDRESS = stringPreferencesKey("heart_rate_sensor_address")
        val HR_NAME = stringPreferencesKey("heart_rate_sensor_name")
        val WEIGHT = doublePreferencesKey("weight_kg")
        val BIRTH_YEAR = intPreferencesKey("birth_year")
        val SEX = stringPreferencesKey("sex")
        /** Single tile URL stored before providers existed; migrated on the next provider change. */
        val TILE_URL = stringPreferencesKey("tile_server_url")
        val TILE_PROVIDER = stringPreferencesKey("tile_provider")
        val TILE_PROVIDERS = stringPreferencesKey("tile_providers")
        val MAP_COLORS = stringPreferencesKey("map_colors")
        val MAP_TRACK_COLOR = intPreferencesKey("map_track_color")
        val MAP_ROUTE_COLOR = intPreferencesKey("map_route_color")
        val MAP_ACCURACY_COLOR = intPreferencesKey("map_accuracy_color")
        val ROUTING_URL = stringPreferencesKey("routing_server_url")
        val HC_ENABLED = booleanPreferencesKey("health_connect_enabled")
        val HC_TYPES = stringSetPreferencesKey("health_connect_write_types")
        val HC_AUTO_SYNC = booleanPreferencesKey("health_connect_auto_sync")
        val HC_READ_WEIGHT = booleanPreferencesKey("health_connect_read_weight")
        val HC_DELETE = stringPreferencesKey("health_connect_delete_behavior")
        val HC_LAST_SYNC = longPreferencesKey("health_connect_last_sync")
        val HC_PREFERRED_APP = stringPreferencesKey("health_connect_preferred_source_app")
        val HC_DUPLICATES = booleanPreferencesKey("health_connect_duplicate_detection")
        val HC_OVERLAP_BASIS = stringPreferencesKey("health_connect_overlap_basis")
        val HC_OVERLAP_PERCENT = intPreferencesKey("health_connect_overlap_percent")
        val HC_SKIPPED_APPS = stringSetPreferencesKey("health_connect_skipped_apps")
        val HC_EXISTING_MATCH = stringPreferencesKey("health_connect_existing_match")
        val COMPARE_COLOR_FIRST = intPreferencesKey("compare_color_first")
        val COMPARE_COLOR_SECOND = intPreferencesKey("compare_color_second")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val defaults = AppSettings()
        val (savedProviders, providerId) = prefs.tileProviders()
        val providers = TileProviders.merge(savedProviders)
        AppSettings(
            units = prefs[Keys.UNITS].toEnum(defaults.units),
            themeMode = prefs[Keys.THEME].toEnum(defaults.themeMode),
            weekStart = prefs[Keys.WEEK_START]?.let { name -> WeekStart.entries.firstOrNull { it.name == name } }
                ?: when (prefs[Keys.LEGACY_WEEK_END]) {
                    "SATURDAY" -> WeekStart.SUNDAY
                    "SUNDAY" -> WeekStart.MONDAY
                    else -> null
                },
            statsWeekNumbers = prefs[Keys.STATS_WEEK_NUMBERS] ?: defaults.statsWeekNumbers,
            locationProvider = prefs[Keys.PROVIDER].toEnum(defaults.locationProvider),
            mapStyle = prefs[Keys.MAP_STYLE].toEnum(defaults.mapStyle),
            gpsAccuracy = prefs[Keys.ACCURACY].toEnum(defaults.gpsAccuracy),
            gpsIntervalSeconds = prefs[Keys.INTERVAL] ?: defaults.gpsIntervalSeconds,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            showGpsDetails = prefs[Keys.SHOW_GPS_DETAILS] ?: defaults.showGpsDetails,
            matchMaps = prefs[Keys.MATCH_MAPS] ?: defaults.matchMaps,
            matchOnlyUnlinked = prefs[Keys.MATCH_ONLY_UNLINKED] ?: defaults.matchOnlyUnlinked,
            showSensorDetails = prefs[Keys.SHOW_SENSOR_DETAILS] ?: defaults.showSensorDetails,
            trackDataView = prefs[Keys.TRACK_DATA_VIEW] ?: defaults.trackDataView,
            trackStatsCollapsed = prefs[Keys.TRACK_STATS_COLLAPSED] ?: defaults.trackStatsCollapsed,
            startCountdownSeconds = prefs[Keys.START_COUNTDOWN] ?: defaults.startCountdownSeconds,
            weatherEnabled = prefs[Keys.WEATHER_ENABLED] ?: defaults.weatherEnabled,
            rotateMap = prefs[Keys.ROTATE_MAP] ?: defaults.rotateMap,
            mapDataMode = prefs[Keys.MAP_DATA_MODE].toEnum(defaults.mapDataMode),
            activitiesView = prefs[Keys.ACTIVITIES_VIEW].toEnum(defaults.activitiesView),
            routesView = prefs[Keys.ROUTES_VIEW].toEnum(defaults.routesView),
            calendarMode = prefs[Keys.CALENDAR_MODE].toEnum(defaults.calendarMode),
            calendarPastWeeks = prefs[Keys.CALENDAR_PAST] ?: defaults.calendarPastWeeks,
            calendarWeekNumbers = prefs[Keys.CALENDAR_WEEK_NUMBERS] ?: defaults.calendarWeekNumbers,
            calendarFutureWeeks = prefs[Keys.CALENDAR_FUTURE] ?: defaults.calendarFutureWeeks,
            ghostMode = prefs[Keys.GHOST_MODE].toEnum(defaults.ghostMode),
            ghostHiddenTypes = prefs[Keys.GHOST_HIDDEN].orEmpty().map(::ActivityType).toSet(),
            activityRow = ActivityRowSettings(
                timeOfDay = prefs[Keys.ROW_TIME_OF_DAY] ?: defaults.activityRow.timeOfDay,
                routeName = prefs[Keys.ROW_ROUTE_NAME] ?: defaults.activityRow.routeName,
                bottomLeft = prefs[Keys.ROW_BOTTOM_LEFT].toEnum(defaults.activityRow.bottomLeft),
                topRight = prefs[Keys.ROW_TOP_RIGHT].toEnum(defaults.activityRow.topRight),
                bottomRight = prefs[Keys.ROW_BOTTOM_RIGHT].toEnum(defaults.activityRow.bottomRight),
                map = prefs[Keys.ROW_MAP].toEnum(defaults.activityRow.map),
            ),
            routeRow = com.madeso.guru.domain.RouteRowSettings(
                bottomLeft = prefs[Keys.ROUTE_ROW_BOTTOM_LEFT].toEnum(defaults.routeRow.bottomLeft),
                topRight = prefs[Keys.ROUTE_ROW_TOP_RIGHT].toEnum(defaults.routeRow.topRight),
                bottomRight = prefs[Keys.ROUTE_ROW_BOTTOM_RIGHT].toEnum(defaults.routeRow.bottomRight),
                map = prefs[Keys.ROUTE_ROW_MAP].toEnum(defaults.routeRow.map),
                trackColor = prefs[Keys.ROUTE_ROW_TRACK_COLOR] ?: defaults.routeRow.trackColor,
            ),
            pointEdit = PointEditSettings(
                pointSizeDp = prefs[Keys.EDIT_POINT_SIZE] ?: defaults.pointEdit.pointSizeDp,
                pointColor = prefs[Keys.EDIT_POINT_COLOR].toEnum(defaults.pointEdit.pointColor),
                influenceMeters = prefs[Keys.EDIT_INFLUENCE] ?: defaults.pointEdit.influenceMeters,
                lineColor = prefs[Keys.EDIT_LINE_COLOR],
            ),
            intervalVoice = prefs[Keys.INTERVAL_VOICE] ?: defaults.intervalVoice,
            intervalSound = prefs[Keys.INTERVAL_SOUND] ?: defaults.intervalSound,
            intervalAlert = readSound(prefs, SoundUse.INTERVAL, defaults.intervalAlert),
            goalAlert = readSound(prefs, SoundUse.GOAL, defaults.goalAlert),
            encouragementAlert = readSound(prefs, SoundUse.ENCOURAGEMENT, defaults.encouragementAlert),
            homeAgainRepeatSound = prefs[Keys.HOME_AGAIN_REPEAT_SOUND] ?: defaults.homeAgainRepeatSound,
            homeAgainAlert = readSound(prefs, SoundUse.HOME_AGAIN, defaults.homeAgainAlert),
            gpsAlerts = com.madeso.guru.domain.GpsAlertSettings(
                enabled = prefs[Keys.GPS_ALERTS] ?: defaults.gpsAlerts.enabled,
                lostSeconds = prefs[Keys.GPS_LOST_SECONDS] ?: defaults.gpsAlerts.lostSeconds,
                lostSound = prefs[Keys.GPS_LOST_SOUND] ?: defaults.gpsAlerts.lostSound,
                lostVoice = prefs[Keys.GPS_LOST_VOICE] ?: defaults.gpsAlerts.lostVoice,
                lostText = prefs[Keys.GPS_LOST_TEXT] ?: defaults.gpsAlerts.lostText,
                regainedSound = prefs[Keys.GPS_REGAINED_SOUND] ?: defaults.gpsAlerts.regainedSound,
                regainedVoice = prefs[Keys.GPS_REGAINED_VOICE] ?: defaults.gpsAlerts.regainedVoice,
                regainedText = prefs[Keys.GPS_REGAINED_TEXT] ?: defaults.gpsAlerts.regainedText,
            ),
            gpsLostAlert = readSound(prefs, SoundUse.GPS_LOST, defaults.gpsLostAlert),
            gpsRegainedAlert = readSound(prefs, SoundUse.GPS_REGAINED, defaults.gpsRegainedAlert),
            routeAlerts = com.madeso.guru.domain.RouteAlertSettings(
                enabled = prefs[RouteAlertKeys.ENABLED] ?: defaults.routeAlerts.enabled,
                offRouteMeters = prefs[RouteAlertKeys.OFF_ROUTE_METERS] ?: defaults.routeAlerts.offRouteMeters,
                turnWarningMeters = prefs[RouteAlertKeys.TURN_WARNING_METERS] ?: defaults.routeAlerts.turnWarningMeters,
                cues = com.madeso.guru.domain.RouteAlert.entries.associateWith { alert ->
                    val d = defaults.routeAlerts.cue(alert)
                    com.madeso.guru.domain.RouteAlertCue(
                        sound = prefs[RouteAlertKeys.sound(alert)] ?: d.sound,
                        voice = prefs[RouteAlertKeys.voice(alert)] ?: d.voice,
                        text = prefs[RouteAlertKeys.text(alert)] ?: d.text,
                    )
                },
            ),
            routeOffAlert = readSound(prefs, SoundUse.ROUTE_OFF, defaults.routeOffAlert),
            routeBackAlert = readSound(prefs, SoundUse.ROUTE_BACK, defaults.routeBackAlert),
            routeLeftAlert = readSound(prefs, SoundUse.ROUTE_LEFT, defaults.routeLeftAlert),
            routeRightAlert = readSound(prefs, SoundUse.ROUTE_RIGHT, defaults.routeRightAlert),
            songs = com.madeso.guru.domain.Songs.decode(prefs[Keys.INTERVAL_SONGS]),
            intervalSpeech = Speech.decode(prefs[Keys.INTERVAL_SPEECH]),
            speechPhrases = Speech.decodePhrases(prefs[Keys.SPEECH_PHRASES]),
            speechSample = Speech.decodeSample(prefs[Keys.SPEECH_SAMPLE]),
            speechRate = prefs[Keys.SPEECH_RATE] ?: defaults.speechRate,
            goalNotify = prefs[Keys.GOAL_NOTIFY] ?: defaults.goalNotify,
            goalVoice = prefs[Keys.GOAL_VOICE] ?: defaults.goalVoice,
            goalSpeech = prefs[Keys.GOAL_SPEECH] ?: defaults.goalSpeech,
            goalSound = prefs[Keys.GOAL_SOUND] ?: defaults.goalSound,
            goalAction = prefs[Keys.GOAL_ACTION].toEnum(defaults.goalAction),
            rememberGoal = prefs[Keys.GOAL_REMEMBER] ?: defaults.rememberGoal,
            savedGoal = if (prefs[Keys.GOAL_REMEMBER] == true) ActivityGoals.decode(prefs[Keys.GOAL]) else null,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: defaults.speechPitch,
            encouragementEnabled = prefs[Keys.ENCOURAGEMENT] ?: defaults.encouragementEnabled,
            encouragementDistanceMeters = prefs[Keys.ENCOURAGEMENT_DISTANCE] ?: defaults.encouragementDistanceMeters,
            encouragementMinutes = prefs[Keys.ENCOURAGEMENT_MINUTES] ?: defaults.encouragementMinutes,
            encouragementVoice = prefs[Keys.ENCOURAGEMENT_VOICE] ?: defaults.encouragementVoice,
            encouragementSound = prefs[Keys.ENCOURAGEMENT_SOUND] ?: defaults.encouragementSound,
            encouragementText = prefs[Keys.ENCOURAGEMENT_TEXT] ?: defaults.encouragementText,
            homeAgainEnabled = prefs[Keys.HOME_AGAIN] ?: defaults.homeAgainEnabled,
            homeWifis = readHomeWifis(prefs),
            homeAgainMinutes = prefs[Keys.HOME_AGAIN_MINUTES] ?: defaults.homeAgainMinutes,
            homeAgainAction = HomeAgain.readSettings(prefs[Keys.HOME_AGAIN_ACTION], prefs[Keys.HOME_AGAIN_NOTIFY]).first,
            homeAgainNotify = HomeAgain.readSettings(prefs[Keys.HOME_AGAIN_ACTION], prefs[Keys.HOME_AGAIN_NOTIFY]).second,
            homeAgainNotifySeconds = prefs[Keys.HOME_AGAIN_NOTIFY_SECONDS] ?: defaults.homeAgainNotifySeconds,
            homeAgainTrigger = prefs[Keys.HOME_AGAIN_TRIGGER].toEnum(defaults.homeAgainTrigger),
            rememberWifis = prefs[Keys.REMEMBER_WIFIS] ?: defaults.rememberWifis,
            knownWifis = HomeAgain.decodeNames(prefs[Keys.KNOWN_WIFIS]),
            startScreen = prefs[Keys.START_SCREEN].toEnum(defaults.startScreen),
            trackWhileRecording = prefs[Keys.TRACK_WHILE_RECORDING] ?: defaults.trackWhileRecording,
            lastTab = StartScreen.tabOrNull(prefs[Keys.LAST_TAB]),
            lastStartSelection = prefs[Keys.LAST_START_SELECTION],
            heartRateSensor = prefs[Keys.HR_ADDRESS]?.let { HeartRateSensor(it, prefs[Keys.HR_NAME] ?: it) },
            weightKg = prefs[Keys.WEIGHT],
            birthYear = prefs[Keys.BIRTH_YEAR],
            sex = Sex.entries.firstOrNull { it.name == prefs[Keys.SEX] },
            tileProviders = providers,
            tileProvider = TileProviders.select(providers, providerId),
            mapColors = prefs[Keys.MAP_COLORS].toEnum(defaults.mapColors),
            mapLineColors = MapLineColors(prefs[Keys.MAP_TRACK_COLOR], prefs[Keys.MAP_ROUTE_COLOR], prefs[Keys.MAP_ACCURACY_COLOR]),
            routingServerUrl = prefs[Keys.ROUTING_URL] ?: defaults.routingServerUrl,
            healthConnect = HealthConnectSettings(
                enabled = prefs[Keys.HC_ENABLED] ?: false,
                writeTypes = prefs[Keys.HC_TYPES].orEmpty()
                    .mapNotNull { name -> HealthDataType.entries.firstOrNull { it.name == name } }
                    .toSet(),
                autoSync = prefs[Keys.HC_AUTO_SYNC] ?: false,
                readWeight = prefs[Keys.HC_READ_WEIGHT] ?: false,
                deleteBehavior = prefs[Keys.HC_DELETE].toEnum(HealthDeleteBehavior.ASK),
                lastSyncAt = prefs[Keys.HC_LAST_SYNC],
                preferredSourceApp = prefs[Keys.HC_PREFERRED_APP],
                duplicateRules = DuplicateRules(
                    enabled = prefs[Keys.HC_DUPLICATES] ?: true,
                    basis = prefs[Keys.HC_OVERLAP_BASIS].toEnum(OverlapBasis.LONGER),
                    minOverlapPercent = (prefs[Keys.HC_OVERLAP_PERCENT] ?: DuplicateRules.DEFAULT_OVERLAP_PERCENT)
                        .coerceIn(DuplicateRules.MIN_OVERLAP_PERCENT, 100),
                ),
                skippedApps = prefs[Keys.HC_SKIPPED_APPS].orEmpty(),
                existingMatch = prefs[Keys.HC_EXISTING_MATCH].toEnum(ExistingMatch.FLAG),
                compareColors = (prefs[Keys.COMPARE_COLOR_FIRST] ?: ActivityMerge.DEFAULT_COLORS.first) to
                    (prefs[Keys.COMPARE_COLOR_SECOND] ?: ActivityMerge.DEFAULT_COLORS.second),
            ),
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setUnits(value: UnitSystem) = dataStore.edit { it[Keys.UNITS] = value.name }
    suspend fun setThemeMode(value: ThemeMode) = dataStore.edit { it[Keys.THEME] = value.name }
    suspend fun setStatsWeekNumbers(value: Boolean) = dataStore.edit { it[Keys.STATS_WEEK_NUMBERS] = value }
    suspend fun setWeekStart(value: WeekStart) = dataStore.edit {
        it[Keys.WEEK_START] = value.name
        it.remove(Keys.LEGACY_WEEK_END)
    }
    suspend fun setLocationProvider(value: LocationProviderType) = dataStore.edit { it[Keys.PROVIDER] = value.name }
    suspend fun setMapStyle(value: MapStyle) = dataStore.edit { it[Keys.MAP_STYLE] = value.name }
    suspend fun setMapColors(value: MapColors) = dataStore.edit { it[Keys.MAP_COLORS] = value.name }

    /** Null colours are removed, so the default applies. */
    suspend fun setMapLineColors(value: MapLineColors) = dataStore.edit {
        fun put(key: Preferences.Key<Int>, color: Int?) {
            if (color == null) it.remove(key) else it[key] = color
        }
        put(Keys.MAP_TRACK_COLOR, value.track)
        put(Keys.MAP_ROUTE_COLOR, value.route)
        put(Keys.MAP_ACCURACY_COLOR, value.accuracy)
    }
    suspend fun setGpsAccuracy(value: GpsAccuracy) = dataStore.edit { it[Keys.ACCURACY] = value.name }
    suspend fun setGpsIntervalSeconds(value: Int) = dataStore.edit { it[Keys.INTERVAL] = value }
    suspend fun setKeepScreenOn(value: Boolean) = dataStore.edit { it[Keys.KEEP_SCREEN_ON] = value }
    suspend fun setShowGpsDetails(value: Boolean) = dataStore.edit { it[Keys.SHOW_GPS_DETAILS] = value }
    suspend fun setMatchMaps(value: Boolean) = dataStore.edit { it[Keys.MATCH_MAPS] = value }
    suspend fun setMatchOnlyUnlinked(value: Boolean) = dataStore.edit { it[Keys.MATCH_ONLY_UNLINKED] = value }
    suspend fun setShowSensorDetails(value: Boolean) = dataStore.edit { it[Keys.SHOW_SENSOR_DETAILS] = value }
    suspend fun setTrackDataView(value: Boolean) = dataStore.edit { it[Keys.TRACK_DATA_VIEW] = value }
    suspend fun setTrackStatsCollapsed(value: Boolean) = dataStore.edit { it[Keys.TRACK_STATS_COLLAPSED] = value }
    suspend fun setStartCountdownSeconds(value: Int) = dataStore.edit { it[Keys.START_COUNTDOWN] = value }
    suspend fun setWeatherEnabled(value: Boolean) = dataStore.edit { it[Keys.WEATHER_ENABLED] = value }
    suspend fun setRotateMap(value: Boolean) = dataStore.edit { it[Keys.ROTATE_MAP] = value }
    suspend fun setMapDataMode(value: MapDataMode) = dataStore.edit { it[Keys.MAP_DATA_MODE] = value.name }
    suspend fun setActivitiesView(value: CollectionView) = dataStore.edit { it[Keys.ACTIVITIES_VIEW] = value.name }
    suspend fun setRoutesView(value: CollectionView) = dataStore.edit { it[Keys.ROUTES_VIEW] = value.name }
    suspend fun setCalendarMode(value: CalendarMode) = dataStore.edit { it[Keys.CALENDAR_MODE] = value.name }
    suspend fun setCalendarPastWeeks(value: Int) = dataStore.edit { it[Keys.CALENDAR_PAST] = value }
    suspend fun setCalendarWeekNumbers(value: Boolean) = dataStore.edit { it[Keys.CALENDAR_WEEK_NUMBERS] = value }
    suspend fun setCalendarFutureWeeks(value: Int) = dataStore.edit { it[Keys.CALENDAR_FUTURE] = value }
    suspend fun setGhostMode(value: GhostMode) = dataStore.edit { it[Keys.GHOST_MODE] = value.name }
    suspend fun setIntervalVoice(value: Boolean) = dataStore.edit { it[Keys.INTERVAL_VOICE] = value }
    suspend fun setIntervalSound(value: Boolean) = dataStore.edit { it[Keys.INTERVAL_SOUND] = value }

    /** The keys holding one [SoundUse]'s [AlertSound]. */
    private class SoundKeys(
        val kind: Preferences.Key<String>,
        val notification: Preferences.Key<String>,
        val melody: Preferences.Key<String>,
    )

    private fun soundKeys(use: SoundUse) = when (use) {
        SoundUse.INTERVAL -> SoundKeys(Keys.INTERVAL_SOUND_KIND, Keys.INTERVAL_NOTIFICATION_SOUND, Keys.INTERVAL_MELODY)
        SoundUse.GOAL -> SoundKeys(Keys.GOAL_SOUND_KIND, Keys.GOAL_NOTIFICATION_SOUND, Keys.GOAL_MELODY)
        SoundUse.ENCOURAGEMENT -> SoundKeys(Keys.ENCOURAGEMENT_SOUND_KIND, Keys.ENCOURAGEMENT_NOTIFICATION_SOUND, Keys.ENCOURAGEMENT_MELODY)
        SoundUse.HOME_AGAIN -> SoundKeys(Keys.HOME_AGAIN_SOUND_KIND, Keys.HOME_AGAIN_NOTIFICATION_SOUND, Keys.HOME_AGAIN_MELODY)
        SoundUse.GPS_LOST -> SoundKeys(Keys.GPS_LOST_SOUND_KIND, Keys.GPS_LOST_NOTIFICATION_SOUND, Keys.GPS_LOST_MELODY)
        SoundUse.GPS_REGAINED -> SoundKeys(Keys.GPS_REGAINED_SOUND_KIND, Keys.GPS_REGAINED_NOTIFICATION_SOUND, Keys.GPS_REGAINED_MELODY)
        // Named after the use's id, like the GPS ones.
        SoundUse.ROUTE_OFF, SoundUse.ROUTE_BACK, SoundUse.ROUTE_LEFT, SoundUse.ROUTE_RIGHT -> SoundKeys(
            stringPreferencesKey("${use.id}_sound_kind"),
            stringPreferencesKey("${use.id}_notification_sound"),
            stringPreferencesKey("${use.id}_melody"),
        )
    }

    private fun readSound(prefs: Preferences, use: SoundUse, default: AlertSound): AlertSound {
        val keys = soundKeys(use)
        return AlertSound(
            kind = prefs[keys.kind].toEnum(default.kind),
            notificationSound = prefs[keys.notification],
            melody = prefs[keys.melody] ?: default.melody,
        )
    }

    /** Turns [use]'s sound on or off. */
    suspend fun setSoundOn(use: SoundUse, value: Boolean) = when (use) {
        SoundUse.INTERVAL -> setIntervalSound(value)
        SoundUse.GOAL -> setGoalSound(value)
        SoundUse.ENCOURAGEMENT -> setEncouragementSound(value)
        SoundUse.HOME_AGAIN -> dataStore.edit { it[Keys.HOME_AGAIN_REPEAT_SOUND] = value }
        SoundUse.GPS_LOST -> dataStore.edit { it[Keys.GPS_LOST_SOUND] = value }
        SoundUse.GPS_REGAINED -> dataStore.edit { it[Keys.GPS_REGAINED_SOUND] = value }
        SoundUse.ROUTE_OFF, SoundUse.ROUTE_BACK, SoundUse.ROUTE_LEFT, SoundUse.ROUTE_RIGHT -> {
            val alert = com.madeso.guru.domain.RouteAlert.entries.first { it.sound == use }
            dataStore.edit { it[RouteAlertKeys.sound(alert)] = value }
        }
    }

    suspend fun setRouteAlerts(value: com.madeso.guru.domain.RouteAlertSettings) = dataStore.edit {
        it[RouteAlertKeys.ENABLED] = value.enabled
        it[RouteAlertKeys.OFF_ROUTE_METERS] = value.offRouteMeters
        it[RouteAlertKeys.TURN_WARNING_METERS] = value.turnWarningMeters
        for (alert in com.madeso.guru.domain.RouteAlert.entries) {
            val cue = value.cue(alert)
            it[RouteAlertKeys.sound(alert)] = cue.sound
            it[RouteAlertKeys.voice(alert)] = cue.voice
            it[RouteAlertKeys.text(alert)] = cue.text
        }
    }

    suspend fun setGpsAlerts(value: com.madeso.guru.domain.GpsAlertSettings) = dataStore.edit {
        it[Keys.GPS_ALERTS] = value.enabled
        it[Keys.GPS_LOST_SECONDS] = value.lostSeconds
        it[Keys.GPS_LOST_SOUND] = value.lostSound
        it[Keys.GPS_LOST_VOICE] = value.lostVoice
        it[Keys.GPS_LOST_TEXT] = value.lostText
        it[Keys.GPS_REGAINED_SOUND] = value.regainedSound
        it[Keys.GPS_REGAINED_VOICE] = value.regainedVoice
        it[Keys.GPS_REGAINED_TEXT] = value.regainedText
    }

    suspend fun setSoundKind(use: SoundUse, value: SoundKind) = dataStore.edit { it[soundKeys(use).kind] = value.name }

    /** Null is the phone's default notification sound. */
    suspend fun setNotificationSound(use: SoundUse, uri: String?) = dataStore.edit {
        val key = soundKeys(use).notification
        if (uri == null) it.remove(key) else it[key] = uri
    }

    suspend fun setMelody(use: SoundUse, id: String) = dataStore.edit { it[soundKeys(use).melody] = id }

    /** Adds or replaces (by id) one of the user's melodies. */
    suspend fun saveSong(song: com.madeso.guru.domain.Song) = dataStore.edit {
        val songs = com.madeso.guru.domain.Songs.decode(it[Keys.INTERVAL_SONGS])
        val updated = if (songs.any { s -> s.id == song.id }) songs.map { s -> if (s.id == song.id) song else s } else songs + song
        it[Keys.INTERVAL_SONGS] = com.madeso.guru.domain.Songs.encode(updated)
    }

    /** Deletes one of the user's melodies; wherever it was chosen, the default melody is used again. */
    suspend fun deleteSong(id: String) = dataStore.edit {
        val songs = com.madeso.guru.domain.Songs.decode(it[Keys.INTERVAL_SONGS]).filterNot { s -> s.id == id }
        it[Keys.INTERVAL_SONGS] = com.madeso.guru.domain.Songs.encode(songs)
        for (use in SoundUse.entries) {
            val key = soundKeys(use).melody
            if (it[key] == id) it.remove(key)
        }
    }
    suspend fun setEncouragementEnabled(value: Boolean) = dataStore.edit { it[Keys.ENCOURAGEMENT] = value }
    suspend fun setEncouragementDistanceMeters(value: Int) = dataStore.edit { it[Keys.ENCOURAGEMENT_DISTANCE] = value.coerceAtLeast(0) }
    suspend fun setEncouragementMinutes(value: Int) = dataStore.edit { it[Keys.ENCOURAGEMENT_MINUTES] = value.coerceAtLeast(0) }
    suspend fun setEncouragementVoice(value: Boolean) = dataStore.edit { it[Keys.ENCOURAGEMENT_VOICE] = value }
    suspend fun setEncouragementSound(value: Boolean) = dataStore.edit { it[Keys.ENCOURAGEMENT_SOUND] = value }
    suspend fun setEncouragementText(value: String) = dataStore.edit { it[Keys.ENCOURAGEMENT_TEXT] = value }
    suspend fun setGoalNotify(value: Boolean) = dataStore.edit { it[Keys.GOAL_NOTIFY] = value }
    suspend fun setGoalVoice(value: Boolean) = dataStore.edit { it[Keys.GOAL_VOICE] = value }
    suspend fun setGoalSpeech(value: String) = dataStore.edit { it[Keys.GOAL_SPEECH] = value }
    suspend fun setGoalSound(value: Boolean) = dataStore.edit { it[Keys.GOAL_SOUND] = value }
    suspend fun setGoalAction(value: GoalReachedAction) = dataStore.edit { it[Keys.GOAL_ACTION] = value.name }

    /** Keeps [goal] for next time when [remember], otherwise forgets any kept goal. */
    suspend fun setRememberedGoal(remember: Boolean, goal: ActivityGoal?) = dataStore.edit {
        it[Keys.GOAL_REMEMBER] = remember
        if (remember && goal != null && goal.isSet) it[Keys.GOAL] = ActivityGoals.encode(goal) else it.remove(Keys.GOAL)
    }
    suspend fun setIntervalSpeech(parts: List<SpeechPart>) = dataStore.edit { it[Keys.INTERVAL_SPEECH] = Speech.encode(parts) }
    suspend fun setSpeechPhrases(value: com.madeso.guru.domain.SpeechPhrases) = dataStore.edit { it[Keys.SPEECH_PHRASES] = Speech.encodePhrases(value) }

    /** Null resets to the default sample. */
    suspend fun setSpeechSample(value: com.madeso.guru.domain.SpeechSample?) = dataStore.edit {
        if (value == null) it.remove(Keys.SPEECH_SAMPLE) else it[Keys.SPEECH_SAMPLE] = Speech.encodeSample(value)
    }
    suspend fun setSpeechRate(value: Float) = dataStore.edit { it[Keys.SPEECH_RATE] = value }
    suspend fun setSpeechPitch(value: Float) = dataStore.edit { it[Keys.SPEECH_PITCH] = value }

    suspend fun setPointEdit(value: PointEditSettings) = dataStore.edit {
        it[Keys.EDIT_POINT_SIZE] = value.pointSizeDp
        it[Keys.EDIT_POINT_COLOR] = value.pointColor.name
        it[Keys.EDIT_INFLUENCE] = value.influenceMeters
        val line = value.lineColor
        if (line == null) it.remove(Keys.EDIT_LINE_COLOR) else it[Keys.EDIT_LINE_COLOR] = line
    }

    suspend fun setRouteRow(value: com.madeso.guru.domain.RouteRowSettings) = dataStore.edit {
        it[Keys.ROUTE_ROW_BOTTOM_LEFT] = value.bottomLeft.name
        it[Keys.ROUTE_ROW_TOP_RIGHT] = value.topRight.name
        it[Keys.ROUTE_ROW_BOTTOM_RIGHT] = value.bottomRight.name
        it[Keys.ROUTE_ROW_MAP] = value.map.name
        it[Keys.ROUTE_ROW_TRACK_COLOR] = value.trackColor
    }

    suspend fun setActivityRow(value: ActivityRowSettings) = dataStore.edit {
        it[Keys.ROW_TIME_OF_DAY] = value.timeOfDay
        it[Keys.ROW_ROUTE_NAME] = value.routeName
        it[Keys.ROW_BOTTOM_LEFT] = value.bottomLeft.name
        it[Keys.ROW_TOP_RIGHT] = value.topRight.name
        it[Keys.ROW_BOTTOM_RIGHT] = value.bottomRight.name
        it[Keys.ROW_MAP] = value.map.name
    }
    suspend fun setGhostHiddenTypes(value: Set<ActivityType>) = dataStore.edit { it[Keys.GHOST_HIDDEN] = value.map { t -> t.name }.toSet() }

    /** Stops showing ghosts of [type]: from all ghosts this switches to some, without that type. */
    suspend fun hideGhostsFor(type: ActivityType) = dataStore.edit {
        // A hidden list left from an earlier "some" only counts while that mode is still on.
        val hidden = if (it[Keys.GHOST_MODE] == GhostMode.SOME.name) it[Keys.GHOST_HIDDEN].orEmpty() else emptySet()
        it[Keys.GHOST_MODE] = GhostMode.SOME.name
        it[Keys.GHOST_HIDDEN] = hidden + type.name
    }
    suspend fun setHomeAgainEnabled(value: Boolean) = dataStore.edit { it[Keys.HOME_AGAIN] = value }
    suspend fun addHomeWifi(value: String?) = dataStore.edit {
        writeHomeWifis(it, HomeAgain.withHome(readHomeWifis(it), value))
    }
    suspend fun removeHomeWifi(value: String) = dataStore.edit {
        writeHomeWifis(it, readHomeWifis(it) - value)
    }

    private fun readHomeWifis(prefs: Preferences): List<String> =
        HomeAgain.withHome(prefs[Keys.HOME_WIFIS].orEmpty(), prefs[Keys.HOME_WIFI])

    private fun writeHomeWifis(prefs: MutablePreferences, homes: List<String>) {
        prefs.remove(Keys.HOME_WIFI)
        prefs[Keys.HOME_WIFIS] = homes.toSet()
    }
    suspend fun setHomeAgainMinutes(value: Int) = dataStore.edit { it[Keys.HOME_AGAIN_MINUTES] = value }
    suspend fun setHomeAgainAction(value: HomeAgainAction) = dataStore.edit {
        // Keeps the notification the older combined action implied.
        it[Keys.HOME_AGAIN_NOTIFY] = HomeAgain.readSettings(it[Keys.HOME_AGAIN_ACTION], it[Keys.HOME_AGAIN_NOTIFY]).second.name
        it[Keys.HOME_AGAIN_ACTION] = value.name
    }
    suspend fun setHomeAgainNotify(value: HomeAgainNotify) = dataStore.edit { it[Keys.HOME_AGAIN_NOTIFY] = value.name }
    suspend fun setHomeAgainNotifySeconds(value: Int) = dataStore.edit { it[Keys.HOME_AGAIN_NOTIFY_SECONDS] = value }
    suspend fun setHomeAgainTrigger(value: HomeAgainTrigger) = dataStore.edit { it[Keys.HOME_AGAIN_TRIGGER] = value.name }

    /** Turning it off also forgets the remembered networks. */
    suspend fun setRememberWifis(value: Boolean) = dataStore.edit {
        it[Keys.REMEMBER_WIFIS] = value
        if (!value) it.remove(Keys.KNOWN_WIFIS)
    }

    /**
     * Remembers [name] as a network the phone connected to, when [AppSettings.rememberWifis] is on; does
     * nothing when it is already the newest.
     */
    suspend fun rememberWifi(name: String?) {
        val network = HomeAgain.normalizeSsid(name) ?: return
        val settings = current()
        if (!settings.rememberWifis || settings.knownWifis.firstOrNull() == network) return
        dataStore.edit {
            if (it[Keys.REMEMBER_WIFIS] != true) return@edit
            it[Keys.KNOWN_WIFIS] = HomeAgain.encodeNames(HomeAgain.remember(HomeAgain.decodeNames(it[Keys.KNOWN_WIFIS]), network))
        }
    }
    suspend fun forgetKnownWifis() = dataStore.edit { it.remove(Keys.KNOWN_WIFIS) }
    suspend fun setStartScreen(value: StartScreen) = dataStore.edit { it[Keys.START_SCREEN] = value.name }
    suspend fun setTrackWhileRecording(value: Boolean) = dataStore.edit { it[Keys.TRACK_WHILE_RECORDING] = value }
    suspend fun setLastStartSelection(value: String) = dataStore.edit {
        if (it[Keys.LAST_START_SELECTION] != value) it[Keys.LAST_START_SELECTION] = value
    }
    suspend fun setLastTab(value: StartScreen) = dataStore.edit {
        if (value.isTab && it[Keys.LAST_TAB] != value.name) it[Keys.LAST_TAB] = value.name
    }
    suspend fun setHeartRateSensor(value: HeartRateSensor?) = dataStore.edit {
        if (value == null) {
            it.remove(Keys.HR_ADDRESS)
            it.remove(Keys.HR_NAME)
        } else {
            it[Keys.HR_ADDRESS] = value.address
            it[Keys.HR_NAME] = value.name
        }
    }
    suspend fun setWeightKg(value: Double?) = dataStore.edit { it.setOrRemove(Keys.WEIGHT, value) }
    suspend fun setBirthYear(value: Int?) = dataStore.edit { it.setOrRemove(Keys.BIRTH_YEAR, value) }
    suspend fun setSex(value: Sex?) = dataStore.edit { it.setOrRemove(Keys.SEX, value?.name) }

    suspend fun setHealthConnectEnabled(value: Boolean) = dataStore.edit { it[Keys.HC_ENABLED] = value }
    suspend fun setHealthConnectWriteTypes(value: Set<HealthDataType>) =
        dataStore.edit { it[Keys.HC_TYPES] = value.map { type -> type.name }.toSet() }
    suspend fun setHealthConnectAutoSync(value: Boolean) = dataStore.edit { it[Keys.HC_AUTO_SYNC] = value }
    suspend fun setHealthConnectReadWeight(value: Boolean) = dataStore.edit { it[Keys.HC_READ_WEIGHT] = value }
    suspend fun setHealthConnectDeleteBehavior(value: HealthDeleteBehavior) =
        dataStore.edit { it[Keys.HC_DELETE] = value.name }
    suspend fun setHealthConnectLastSync(value: Long) = dataStore.edit { it[Keys.HC_LAST_SYNC] = value }
    suspend fun setHealthConnectPreferredApp(value: String?) =
        dataStore.edit { if (value == null) it.remove(Keys.HC_PREFERRED_APP) else it[Keys.HC_PREFERRED_APP] = value }
    suspend fun setHealthConnectDuplicateRules(value: DuplicateRules) = dataStore.edit {
        it[Keys.HC_DUPLICATES] = value.enabled
        it[Keys.HC_OVERLAP_BASIS] = value.basis.name
        it[Keys.HC_OVERLAP_PERCENT] = value.minOverlapPercent
    }
    suspend fun setHealthConnectExistingMatch(value: ExistingMatch) =
        dataStore.edit { it[Keys.HC_EXISTING_MATCH] = value.name }
    suspend fun setCompareColors(first: Int, second: Int) = dataStore.edit {
        it[Keys.COMPARE_COLOR_FIRST] = first
        it[Keys.COMPARE_COLOR_SECOND] = second
    }
    suspend fun setHealthConnectAppSkipped(packageName: String, skipped: Boolean) = dataStore.edit {
        val current = it[Keys.HC_SKIPPED_APPS].orEmpty()
        it[Keys.HC_SKIPPED_APPS] = if (skipped) current + packageName else current - packageName
    }

    /** The user's saved providers (custom ones and edited built-ins) and the selected id. */
    private fun Preferences.tileProviders(): Pair<List<TileProvider>, String> {
        val saved = TileProviders.decode(this[Keys.TILE_PROVIDERS])
        this[Keys.TILE_PROVIDER]?.let { return saved to it }
        val legacyUrl = this[Keys.TILE_URL] ?: return saved to TileProviders.DEFAULT_ID
        val (id, migrated) = TileProviders.fromLegacyUrl(legacyUrl, saved)
        return migrated to id
    }

    /** Applies [change] to the saved providers and selection, migrating the legacy URL on the way. */
    private suspend fun editTileProviders(change: (saved: List<TileProvider>, selected: String) -> Pair<List<TileProvider>, String>) =
        dataStore.edit { prefs ->
            val (saved, selected) = prefs.tileProviders()
            val (newSaved, newSelected) = change(saved, selected)
            prefs.setOrRemove(Keys.TILE_PROVIDERS, TileProviders.encode(newSaved).takeIf { newSaved.isNotEmpty() })
            prefs[Keys.TILE_PROVIDER] = newSelected
            prefs.remove(Keys.TILE_URL)
        }

    suspend fun selectTileProvider(id: String) = editTileProviders { saved, _ -> saved to id }

    /** Adds or updates a provider; an edited built-in provider identical to its default is reset. */
    suspend fun saveTileProvider(provider: TileProvider) =
        editTileProviders { saved, selected -> TileProviders.save(saved, provider) to selected }

    /** Deletes a custom provider or resets an edited built-in one. */
    suspend fun removeTileProvider(id: String) = editTileProviders { saved, selected ->
        val remaining = saved.filterNot { it.id == id }
        val stillExists = TileProviders.isBuiltIn(selected) || remaining.any { it.id == selected }
        remaining to if (stillExists) selected else TileProviders.DEFAULT_ID
    }

    /** Stores a normalized routing server URL; the default is stored as "not set". */
    suspend fun setRoutingServerUrl(value: String) = dataStore.edit {
        it.setOrRemove(Keys.ROUTING_URL, value.takeIf { url -> url != ServerUrls.DEFAULT_ROUTING_URL })
    }
}

private fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
    if (value == null) remove(key) else set(key, value)
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    enumValues<T>().firstOrNull { it.name == this } ?: default

/** Keys of [com.madeso.guru.domain.RouteAlertSettings]; per alert they use [com.madeso.guru.domain.RouteAlert.id]. */
private object RouteAlertKeys {
    val ENABLED = booleanPreferencesKey("route_alerts_enabled")
    val OFF_ROUTE_METERS = intPreferencesKey("route_off_route_meters")
    val TURN_WARNING_METERS = intPreferencesKey("route_turn_warning_meters")
    fun sound(alert: com.madeso.guru.domain.RouteAlert) = booleanPreferencesKey("route_${alert.id}_sound")
    fun voice(alert: com.madeso.guru.domain.RouteAlert) = booleanPreferencesKey("route_${alert.id}_voice")
    fun text(alert: com.madeso.guru.domain.RouteAlert) = stringPreferencesKey("route_${alert.id}_text")
}
