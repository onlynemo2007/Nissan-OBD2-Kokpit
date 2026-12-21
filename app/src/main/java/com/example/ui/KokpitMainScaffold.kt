package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.obd.ObdPid
import com.example.obd.formatSpeed
import com.example.obd.formatTemp
import com.example.ui.navigation.KokpitRoutes
import com.example.ui.screens.AccelTimerScreen
import com.example.ui.screens.BatteryTestScreen
import com.example.ui.screens.ConnectionSettingsScreen
import com.example.ui.screens.ConnectionStatusScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.DtcCatalogScreen
import com.example.ui.screens.EngineAlertsAndThemeScreen
import com.example.ui.screens.FuelAndBlackboxScreen
import com.example.ui.screens.GaugeSixScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.NissanConsultScreen
import com.example.ui.screens.ObdPortGuideScreen
import com.example.ui.screens.ProHeadUnitCockpitScreen
import com.example.ui.screens.SensorsScreen
import com.example.ui.screens.TripAndGarageScreen
import com.example.ui.screens.UnitsAndWidgetsScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale

private data class BottomNavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KokpitMainScaffold(viewModel: ObdViewModel) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: KokpitRoutes.DASHBOARD

  val prefs by viewModel.preferences.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
  val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
  val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
  val serviceRecords by viewModel.serviceRecords.collectAsStateWithLifecycle()
  val trips by viewModel.tripRecords.collectAsStateWithLifecycle()
  val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
  val blackboxCaptures by viewModel.blackboxCaptures.collectAsStateWithLifecycle()
  val diagnosticsState by viewModel.diagnosticsState.collectAsStateWithLifecycle()
  val catalogQuery by viewModel.catalogSearchQuery.collectAsStateWithLifecycle()
  val catalogResults by viewModel.catalogResults.collectAsStateWithLifecycle()
  val pairedDevices by viewModel.pairedDevices.collectAsStateWithLifecycle()
  val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()
  val compatibilityReport by viewModel.compatibilityReport.collectAsStateWithLifecycle()
  val selectedSingleSensor by viewModel.selectedSingleSensor.collectAsStateWithLifecycle()
  val singleHistory by viewModel.singleSensorHistory.collectAsStateWithLifecycle()
  val selectedMultiPids by viewModel.selectedMultiPids.collectAsStateWithLifecycle()
  val multiSeries by viewModel.multiSensorSeries.collectAsStateWithLifecycle()
  val batteryTest by viewModel.batteryTest.collectAsStateWithLifecycle()
  val blackboxBuffer by viewModel.blackboxBuffer.collectAsStateWithLifecycle()
  val activeTrip by viewModel.activeTrip.collectAsStateWithLifecycle()
  val accelTimer by viewModel.accelTimer.collectAsStateWithLifecycle()
  val livinaTestResult by viewModel.livinaTestResult.collectAsStateWithLifecycle()
  val consultProbeReport by viewModel.consultProbeReport.collectAsStateWithLifecycle()
  val isTestingProfile by viewModel.isTestingProfile.collectAsStateWithLifecycle()
  val consultState by viewModel.consultState.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.consumeSnackbar()
    }
  }

  val bottomTabs =
    listOf(
      BottomNavTab(KokpitRoutes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
      BottomNavTab(KokpitRoutes.CONNECTION_STATUS, "Koneksi", Icons.Filled.Router, Icons.Outlined.Router),
      BottomNavTab(KokpitRoutes.SENSORS, "Sensor", Icons.Filled.MonitorHeart, Icons.Outlined.MonitorHeart),
      BottomNavTab(KokpitRoutes.DIAGNOSTICS, "Diagnostik", Icons.Filled.Build, Icons.Outlined.Build),
      BottomNavTab(KokpitRoutes.MORE, "Lainnya", Icons.Filled.Menu, Icons.Outlined.Menu),
    )

  val isTopTab = bottomTabs.any { it.route == currentRoute }

  fun navigateTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val isWideCockpit = maxWidth >= 600.dp

    if (isWideCockpit) {
      // Adaptive Landscape >= 600dp Split Cockpit: persistent left cockpit panel + right feature content
      Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          PersistentLeftCockpitPanel(
            currentRoute = currentRoute,
            telemetry = telemetry,
            nowMs = nowMs,
            useMph = prefs.useMph,
            useFahrenheit = prefs.useFahrenheit,
            onNavigate = { route -> navigateTab(route) },
            modifier = Modifier.width(268.dp).fillMaxHeight().testTag("wide_left_cockpit_panel"),
          )
          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            KokpitNavHost(
              navController = navController,
              viewModel = viewModel,
              prefs = prefs,
              telemetry = telemetry,
              nowMs = nowMs,
              vehicles = vehicles,
              serviceRecords = serviceRecords,
              trips = trips,
              scanHistory = scanHistory,
              blackboxCaptures = blackboxCaptures,
              diagnosticsState = diagnosticsState,
              catalogQuery = catalogQuery,
              catalogResults = catalogResults,
              pairedDevices = pairedDevices,
              terminalLogs = terminalLogs,
              compatibilityReport = compatibilityReport,
              selectedSingleSensor = selectedSingleSensor,
              singleHistory = singleHistory,
              selectedMultiPids = selectedMultiPids,
              multiSeries = multiSeries,
              batteryTest = batteryTest,
              blackboxBuffer = blackboxBuffer,
              activeTrip = activeTrip,
              accelTimer = accelTimer,
              livinaTestResult = livinaTestResult,
              consultProbeReport = consultProbeReport,
              isTestingProfile = isTestingProfile,
              consultState = consultState,
            )
          }
        }
      }
    } else {
      // Portrait / narrow landscape (< 600dp)
      Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
          TopAppBar(
            title = {
              Text(
                text = routeTitle(currentRoute),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            navigationIcon = {
              if (!isTopTab) {
                IconButton(
                  onClick = { navController.popBackStack() },
                  modifier = Modifier.testTag("top_back_button"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
              }
            },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
              ),
          )
        },
        bottomBar = {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            windowInsets = WindowInsets.navigationBars,
            modifier = Modifier.testTag("bottom_nav_bar"),
          ) {
            bottomTabs.forEach { tab ->
              val selected = currentRoute == tab.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("nav_tab_${tab.route}"),
              )
            }
          }
        },
      ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          KokpitNavHost(
            navController = navController,
            viewModel = viewModel,
            prefs = prefs,
            telemetry = telemetry,
            nowMs = nowMs,
            vehicles = vehicles,
            serviceRecords = serviceRecords,
            trips = trips,
            scanHistory = scanHistory,
            blackboxCaptures = blackboxCaptures,
            diagnosticsState = diagnosticsState,
            catalogQuery = catalogQuery,
            catalogResults = catalogResults,
            pairedDevices = pairedDevices,
            terminalLogs = terminalLogs,
            compatibilityReport = compatibilityReport,
            selectedSingleSensor = selectedSingleSensor,
            singleHistory = singleHistory,
            selectedMultiPids = selectedMultiPids,
            multiSeries = multiSeries,
            batteryTest = batteryTest,
            blackboxBuffer = blackboxBuffer,
            activeTrip = activeTrip,
            accelTimer = accelTimer,
            livinaTestResult = livinaTestResult,
            consultProbeReport = consultProbeReport,
            isTestingProfile = isTestingProfile,
            consultState = consultState,
          )
        }
      }
    }
  }
}

@Composable
private fun PersistentLeftCockpitPanel(
  currentRoute: String,
  telemetry: com.example.obd.TelemetrySnapshot,
  nowMs: Long,
  useMph: Boolean,
  useFahrenheit: Boolean,
  onNavigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalKokpitColors.current
  val speed = telemetry.freshValue(ObdPid.SPEED, nowMs)
  val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
  val coolant = telemetry.freshValue(ObdPid.COOLANT, nowMs)
  val volt = telemetry.freshAdapterVoltage(nowMs)

  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, semantic.cardBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxSize().statusBarsPadding().padding(12.dp).verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("KOKPIT OBD", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
      Surface(
        shape = RoundedCornerShape(8.dp),
        color =
          when (telemetry.connectionStatus) {
            com.example.obd.ConnectionStatus.ECU_CONNECTED -> semantic.normal.copy(alpha = 0.16f)
            com.example.obd.ConnectionStatus.ERROR -> semantic.danger.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceVariant
          },
      ) {
        Text(
          text = telemetry.connectionStatus.label,
          style = MaterialTheme.typography.labelMedium,
          color =
            when (telemetry.connectionStatus) {
              com.example.obd.ConnectionStatus.ECU_CONNECTED -> semantic.normal
              com.example.obd.ConnectionStatus.ERROR -> semantic.danger
              else -> MaterialTheme.colorScheme.onSurface
            },
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text(if (useMph) "MPH" else "KM/JAM", style = MaterialTheme.typography.labelSmall)
            Text(
              text = formatSpeed(speed, useMph),
              style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("RPM", style = MaterialTheme.typography.labelSmall)
            Text(
              text = rpm?.let { "${it.toInt()}" } ?: "—",
              style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            )
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("COOLANT", style = MaterialTheme.typography.labelSmall)
            Text(formatTemp(coolant, useFahrenheit), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
          }
        }
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
          Column(modifier = Modifier.padding(8.dp)) {
            Text("ATRV", style = MaterialTheme.typography.labelSmall)
            Text(volt?.let { String.format(Locale.US, "%.1fV", it) } ?: "—", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
          }
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

      val navItems =
        listOf(
          Triple(KokpitRoutes.DASHBOARD, "Dashboard", Icons.Default.Dashboard),
          Triple(KokpitRoutes.HEAD_UNIT_COCKPIT, "Head Unit 5 Area", Icons.Default.Tv),
          Triple(KokpitRoutes.SENSORS, "Sensor & Grafik", Icons.Default.MonitorHeart),
          Triple(KokpitRoutes.DIAGNOSTICS, "Diagnostik DTC", Icons.Default.Build),
          Triple(KokpitRoutes.CONNECTION_STATUS, "Status Koneksi", Icons.Default.Router),
          Triple(KokpitRoutes.NISSAN_CONSULT, "Livina L10 K-Line", Icons.Default.Tune),
          Triple(KokpitRoutes.TRIP_GARAGE, "Perjalanan & Garasi", Icons.Default.DirectionsCar),
          Triple(KokpitRoutes.MORE, "Semua 11 Menu", Icons.Default.Menu),
        )
      navItems.forEach { (route, label, icon) ->
        val selected = currentRoute == route
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
          modifier =
            Modifier.fillMaxWidth()
              .clickable { onNavigate(route) }
              .padding(vertical = 2.dp),
        ) {
          Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
              icon,
              contentDescription = null,
              tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge,
              color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun KokpitNavHost(
  navController: NavHostController,
  viewModel: ObdViewModel,
  prefs: com.example.data.local.AppPreferences,
  telemetry: com.example.obd.TelemetrySnapshot,
  nowMs: Long,
  vehicles: List<com.example.data.local.VehicleEntity>,
  serviceRecords: List<com.example.data.local.ServiceRecordEntity>,
  trips: List<com.example.data.local.TripRecordEntity>,
  scanHistory: List<com.example.data.local.ScanHistoryEntity>,
  blackboxCaptures: List<com.example.data.local.BlackboxCaptureEntity>,
  diagnosticsState: DiagnosticsUiState,
  catalogQuery: String,
  catalogResults: List<com.example.data.dtc.TranslatedDtc>,
  pairedDevices: List<com.example.obd.PairedBluetoothDevice>,
  terminalLogs: List<String>,
  compatibilityReport: String?,
  selectedSingleSensor: SingleChartSensor,
  singleHistory: List<Double>,
  selectedMultiPids: List<ObdPid>,
  multiSeries: List<com.example.obd.MultiSensorSeriesPoint>,
  batteryTest: BatteryTestState,
  blackboxBuffer: List<com.example.obd.BlackboxFrame>,
  activeTrip: ActiveTripState,
  accelTimer: AccelTimerState,
  livinaTestResult: com.example.obd.LivinaTestResult?,
  consultProbeReport: String?,
  isTestingProfile: Boolean,
  consultState: com.example.obd.ConsultSessionState,
) {
  NavHost(navController = navController, startDestination = KokpitRoutes.DASHBOARD) {
    composable(KokpitRoutes.DASHBOARD) {
      DashboardScreen(
        telemetry = telemetry,
        prefs = prefs,
        nowMs = nowMs,
        activeVehicle = vehicles.firstOrNull(),
        activeTrip = activeTrip,
        onOpenGauges = { navController.navigate(KokpitRoutes.GAUGE) },
        onOpenUnits = { navController.navigate(KokpitRoutes.UNITS_WIDGETS) },
        onOpenDiagnostics = { navController.navigate(KokpitRoutes.DIAGNOSTICS) },
        onOpenConnection = { navController.navigate(KokpitRoutes.CONNECTION_SETTINGS) },
        onOpenConnectionStatus = { navController.navigate(KokpitRoutes.CONNECTION_STATUS) },
        onOpenNissanConsult = { navController.navigate(KokpitRoutes.NISSAN_CONSULT) },
        onUseConsultProfile = viewModel::switchToNissanConsultProfile,
        onReconnect = viewModel::connectNow,
        onRescanNissanSensors = viewModel::rescanNissanSensors,
        isRescanning = isTestingProfile,
        onToggleDashboardGauge = viewModel::toggleDashboardGauge,
        onMoveDashboardGauge = viewModel::moveDashboardGauge,
        onSetDashboardGaugeColumns = viewModel::setDashboardGaugeColumns,
        onResetDashboardGauges = viewModel::resetDashboardGauges,
        onApplyVitalDashboardPreset = viewModel::applyVitalDashboardPreset,
        onUpdateGaugeAlerts = viewModel::updateAlerts,
      )
    }
    composable(KokpitRoutes.GAUGE) {
      GaugeSixScreen(telemetry = telemetry, prefs = prefs, nowMs = nowMs)
    }
    composable(KokpitRoutes.DIAGNOSTICS) {
      DiagnosticsScreen(
        state = diagnosticsState,
        telemetry = telemetry,
        nowMs = nowMs,
        history = scanHistory,
        onScanDtc = viewModel::scanDtc,
        onClearMode04 = viewModel::clearDtcMode04,
        onExportPdfUri = viewModel::exportPdfToUri,
        onSharePdf = viewModel::shareLatestPdf,
        onOpenDtcCatalog = { navController.navigate(KokpitRoutes.DTC_CATALOG) },
      )
    }
    composable(KokpitRoutes.BATTERY_TEST) {
      BatteryTestScreen(
        telemetry = telemetry,
        prefs = prefs,
        nowMs = nowMs,
        batteryState = batteryTest,
        onStartTest = viewModel::startBatteryTest,
        onStopTest = viewModel::stopBatteryTest,
        onMarkCondition = viewModel::markBatteryCondition,
      )
    }
    composable(KokpitRoutes.SENSORS) {
      SensorsScreen(
        telemetry = telemetry,
        prefs = prefs,
        nowMs = nowMs,
        selectedSingleSensor = selectedSingleSensor,
        singleHistory = singleHistory,
        selectedMultiPids = selectedMultiPids,
        multiSeries = multiSeries,
        isRescanning = isTestingProfile,
        onSelectSingleSensor = viewModel::selectSingleSensor,
        onToggleFavorite = viewModel::toggleFavoritePid,
        onToggleMultiPid = viewModel::toggleMultiSensorPid,
        onExportCsvUri = viewModel::exportCsvToUri,
        onRescanNissanSensors = viewModel::rescanNissanSensors,
        onApplyVitalDashboardPreset = viewModel::applyVitalDashboardPreset,
      )
    }
    composable(KokpitRoutes.CONNECTION_STATUS) {
      ConnectionStatusScreen(
        telemetry = telemetry,
        compatibilityReport = compatibilityReport,
        terminalLogs = terminalLogs,
        livinaTestResult = livinaTestResult,
        consultProbeReport = consultProbeReport,
        isTestingProfile = isTestingProfile,
        onRunCompatibility = viewModel::runCompatibilityTest,
        onSendTerminal = viewModel::sendTerminalCommand,
        onRunLivinaTest = viewModel::runLivinaOdbTest,
        onApplyLivinaProtocol = viewModel::applyLivinaRecommendedProtocol,
        onRunConsultProbe = viewModel::runExperimentalConsultProbe,
        onOpenNissanConsult = { navController.navigate(KokpitRoutes.NISSAN_CONSULT) },
        onOpenSettings = { navController.navigate(KokpitRoutes.CONNECTION_SETTINGS) },
        onCopiedMessage = viewModel::showMessage,
      )
    }
    composable(KokpitRoutes.CONNECTION_SETTINGS) {
      ConnectionSettingsScreen(
        prefs = prefs,
        telemetry = telemetry,
        pairedDevices = pairedDevices,
        onSelectTransport = viewModel::selectConnectionTransport,
        onRefreshBluetooth = viewModel::refreshPairedBluetoothDevices,
        onSelectBluetoothDevice = viewModel::selectBluetoothDevice,
        onSaveWifi = viewModel::saveWifiConfig,
        onSaveProtocol = viewModel::saveProtocolSettings,
        onConnect = viewModel::connectNow,
        onDisconnect = viewModel::disconnectNow,
      )
    }
    composable(KokpitRoutes.TRIP_GARAGE) {
      TripAndGarageScreen(
        prefs = prefs,
        telemetry = telemetry,
        activeTrip = activeTrip,
        trips = trips,
        vehicles = vehicles,
        serviceRecords = serviceRecords,
        onFinishTrip = viewModel::finishAndSaveActiveTrip,
        onAddVehicle = viewModel::addVehicle,
        onUpdateOdometer = viewModel::updateOdometer,
        onDeleteVehicle = viewModel::deleteVehicle,
        onAddService = viewModel::addServiceRecord,
        onDeleteService = viewModel::deleteServiceRecord,
        onBackupJsonUri = viewModel::exportBackupJsonToUri,
        onRestoreJsonUri = viewModel::restoreBackupJsonFromUri,
        onMediaKey = viewModel::sendMediaKey,
      )
    }
    composable(KokpitRoutes.MORE) {
      MoreMenuScreen(onNavigate = { route -> navController.navigate(route) })
    }
    composable(KokpitRoutes.UNITS_WIDGETS) {
      UnitsAndWidgetsScreen(
        prefs = prefs,
        onUpdateUnits = viewModel::updateUnits,
        onToggleWidget = viewModel::toggleWidget,
        onToggleDashboardGauge = viewModel::toggleDashboardGauge,
        onSetDashboardGaugeColumns = viewModel::setDashboardGaugeColumns,
        onApplyVitalDashboardPreset = viewModel::applyVitalDashboardPreset,
      )
    }
    composable(KokpitRoutes.ENGINE_ALERTS) {
      EngineAlertsAndThemeScreen(
        prefs = prefs,
        onUpdateAlerts = viewModel::updateAlerts,
        onUpdateAppearance = viewModel::updateAppearance,
      )
    }
    composable(KokpitRoutes.HEAD_UNIT_COCKPIT) {
      ProHeadUnitCockpitScreen(
        telemetry = telemetry,
        prefs = prefs,
        nowMs = nowMs,
        batteryState = batteryTest,
        blackboxBuffer = blackboxBuffer,
        blackboxCaptures = blackboxCaptures,
        diagnosticsState = diagnosticsState,
        activeTrip = activeTrip,
        onSaveBlackbox = viewModel::saveManualBlackbox,
        onMarkBattery = viewModel::markBatteryCondition,
        onScanDtc = viewModel::scanDtc,
        onSharePdf = viewModel::shareLatestPdf,
        onMediaKey = viewModel::sendMediaKey,
      )
    }
    composable(KokpitRoutes.DTC_CATALOG) {
      DtcCatalogScreen(
        query = catalogQuery,
        results = catalogResults,
        onQueryChange = viewModel::searchDtcCatalog,
      )
    }
    composable(KokpitRoutes.FUEL_BLACKBOX) {
      FuelAndBlackboxScreen(
        telemetry = telemetry,
        prefs = prefs,
        nowMs = nowMs,
        activeTrip = activeTrip,
        blackboxBuffer = blackboxBuffer,
        blackboxCaptures = blackboxCaptures,
        onSaveBlackbox = viewModel::saveManualBlackbox,
      )
    }
    composable(KokpitRoutes.ACCEL_TIMER) {
      AccelTimerScreen(
        telemetry = telemetry,
        nowMs = nowMs,
        timerState = accelTimer,
        onArm = viewModel::armAccelTimer,
        onReset = viewModel::resetAccelTimer,
      )
    }
    composable(KokpitRoutes.OBD_PORT_GUIDE) {
      ObdPortGuideScreen()
    }
    composable(KokpitRoutes.NISSAN_CONSULT) {
      NissanConsultScreen(
        state = consultState,
        telemetry = telemetry,
        onSelectModule = viewModel::selectConsultModule,
        onConnectSession = viewModel::connectConsultSession,
        onDisconnectSession = viewModel::disconnectConsultSession,
        onReadLive2101 = viewModel::readConsultLive2101,
        onToggleLivePolling = viewModel::toggleConsultLivePolling,
        onReadDtcs = viewModel::readConsultDtcs,
        onClearDtcs = viewModel::clearConsultDtcs,
        onRunIavl = viewModel::runIdleAirVolumeLearning,
        onRescanSensors = viewModel::rescanNissanSensors,
        onExitScreen = viewModel::onExitNissanConsultScreen,
      )
    }
  }
}

private fun routeTitle(route: String): String =
  when (route) {
    KokpitRoutes.DASHBOARD -> "Kokpit OBD"
    KokpitRoutes.GAUGE -> "6 Gauge Instrumen"
    KokpitRoutes.DIAGNOSTICS -> "Diagnostik ECU"
    KokpitRoutes.BATTERY_TEST -> "Uji Aki"
    KokpitRoutes.SENSORS -> "Sensor Live"
    KokpitRoutes.CONNECTION_STATUS -> "Status Koneksi"
    KokpitRoutes.CONNECTION_SETTINGS -> "Pengaturan Koneksi"
    KokpitRoutes.TRIP_GARAGE -> "Perjalanan & Garasi"
    KokpitRoutes.MORE -> "Menu Lainnya"
    KokpitRoutes.UNITS_WIDGETS -> "Satuan & Widget"
    KokpitRoutes.ENGINE_ALERTS -> "Peringatan & Tema"
    KokpitRoutes.HEAD_UNIT_COCKPIT -> "Pro Head Unit Cockpit"
    KokpitRoutes.DTC_CATALOG -> "Kamus DTC (JSON)"
    KokpitRoutes.FUEL_BLACKBOX -> "Analisa BBM & Blackbox"
    KokpitRoutes.ACCEL_TIMER -> "Timer Akselerasi"
    KokpitRoutes.OBD_PORT_GUIDE -> "Panduan Port OBD-II"
    KokpitRoutes.NISSAN_CONSULT -> "Livina L10 K-Line (Consult)"
    else -> "Kokpit OBD"
  }
