package com.madeso.guru

import com.madeso.guru.data.DuplicateRepository
import android.app.Application
import android.content.Context
import com.madeso.guru.data.ActivityRepository
import com.madeso.guru.data.ActivityTypeRepository
import com.madeso.guru.data.ActivityTransferRepository
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.GearRepository
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.OfflineMapRepository
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.RouteRepository
import com.madeso.guru.data.StartPresetRepository
import com.madeso.guru.data.TimeEstimateRepository
import com.madeso.guru.data.WeatherRepository
import com.madeso.guru.data.db.GuruDatabase
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.TileProvider
import com.madeso.guru.export.GpxExporter
import com.madeso.guru.export.GpxImporter
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.heartrate.HeartRateLink
import com.madeso.guru.heartrate.HeartRateSensors
import com.madeso.guru.location.LocationSourceFactory
import com.madeso.guru.location.onWifi
import com.madeso.guru.routing.OsrmRouter
import com.madeso.guru.steps.EnvironmentSensors
import com.madeso.guru.steps.StepCounter
import com.madeso.guru.tracking.TrackingService
import com.madeso.guru.tracking.TrackingStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.config.Configuration
import java.io.File

/** Manual dependency container shared across the app. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val database = GuruDatabase.create(context)
    val settingsRepository = SettingsRepository(context)
    val errorLog = ErrorLogRepository(context, database.errorLogDao(), appScope)

    /** Loaded eagerly so maps can start with the configured tile provider; null until read. */
    val tileProvider: StateFlow<TileProvider?> = settingsRepository.settings
        .map { it.tileProvider }
        .distinctUntilChanged()
        .stateIn(appScope, SharingStarted.Eagerly, null)
    val mapColors: StateFlow<MapColors> = settingsRepository.settings
        .map { it.mapColors }
        .distinctUntilChanged()
        .stateIn(appScope, SharingStarted.Eagerly, MapColors.NORMAL)
    val mapLineColors: StateFlow<MapLineColors> = settingsRepository.settings
        .map { it.mapLineColors }
        .distinctUntilChanged()
        .stateIn(appScope, SharingStarted.Eagerly, MapLineColors())
    val activityRepository = ActivityRepository(database.activityDao()) { settingsRepository.current().profile() }
    val routeRepository = RouteRepository(database.routeDao())
    val gearRepository = GearRepository(database.gearDao())
    val timeEstimates = TimeEstimateRepository(database.timeEstimateDao())
    val startPresetRepository = StartPresetRepository(database.startPresetDao())
    val intervalRepository = IntervalRepository(database.intervalDao())
    val planRepository = PlanRepository(database.planDao(), database.intervalDao(), intervalRepository)
    val router = OsrmRouter(userAgent = context.packageName)
    val weatherRepository = WeatherRepository(
        database.weatherDao(),
        database.activityDao(),
        settingsRepository,
        errorLog,
        userAgent = context.packageName,
    )
    val locationSourceFactory = LocationSourceFactory(context)
    val heartRateSensors = HeartRateSensors(context)

    /** The one sensor connection, shared by the start screen and tracking so starting doesn't drop it. */
    val heartRateLink = HeartRateLink(heartRateSensors, appScope)
    val stepCounter = StepCounter(context)
    val environmentSensors = EnvironmentSensors(context)
    val trackingState = TrackingStateHolder()
    /** Whether maps may download tiles right now: the offline maps setting and whether the phone is on Wi-Fi. */
    val mapDownloadsAllowed: StateFlow<Boolean> = combine(
        settingsRepository.settings.map { it.mapDataMode },
        context.onWifi(),
    ) { mode, wifi -> mode.allowsDownload(wifi) }
        .stateIn(appScope, SharingStarted.Eagerly, true)

    /** Downloaded areas and imported map files; osmdroid reads archives from this folder (see [configureOsmdroid]). */
    val offlineMaps = OfflineMapRepository(
        database.offlineAreaDao(),
        mapFolder = mapFolder(context),
        tileCacheFolder = tileCacheFolder(context),
        errorLog = errorLog,
        scope = appScope,
        userAgent = context.packageName,
    )
    val gpxExporter = GpxExporter(context.contentResolver, activityRepository, errorLog)
    val gpxImporter = GpxImporter(context.contentResolver, activityRepository, routeRepository, settingsRepository)
    val activityTransfer = ActivityTransferRepository(database, routeRepository)
    val healthConnect = HealthConnectManager(context, database, settingsRepository, errorLog)
    val duplicates = DuplicateRepository(database, healthConnect, errorLog)
    val activityTypes = ActivityTypeRepository(database.activityTypeDao(), appScope)
}

class GuruApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        recordCrashes()
        TrackingService.createNotificationChannel(this)
        configureOsmdroid()
        // A new process cannot have a running tracker, so anything unfinished was interrupted.
        container.appScope.launch { container.activityRepository.finalizeOrphans() }
        container.appScope.launch { runCatching { container.healthConnect.refreshWeight() } }
    }

    /** Records uncaught exceptions in the error log before the default handler ends the process. */
    private fun recordCrashes() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                runBlocking {
                    withTimeoutOrNull(CRASH_RECORD_TIMEOUT_MS) {
                        container.errorLog.record("Crash", throwable, details = "Thread: ${thread.name}")
                    }
                }
            } catch (_: Throwable) {
                // Never let recording hide the original crash.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun configureOsmdroid() {
        Configuration.getInstance().apply {
            userAgentValue = packageName
            // Map files (downloaded areas, imports) are read from the base path, so it is in app storage,
            // which the system doesn't clear; the browsing cache stays in the cache folder.
            osmdroidBasePath = mapFolder(this@GuruApplication)
            osmdroidTileCache = tileCacheFolder(this@GuruApplication)
        }
    }

    private companion object {
        const val CRASH_RECORD_TIMEOUT_MS = 2_000L
    }
}

/** Where downloaded map areas and imported map files are kept. */
fun mapFolder(context: Context): File = File(context.filesDir, "osmdroid")

/** Tiles cached while browsing maps; the system may clear it when space runs low. */
fun tileCacheFolder(context: Context): File = File(context.cacheDir, "osmdroid/tiles")
