package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.obd.ConnectionConfig
import com.example.obd.ConnectionMode
import com.example.obd.ElmProtocol
import com.example.obd.ObdPid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kokpit_prefs")

enum class ThemeModePref(val label: String) {
  DARK("Gelap Kokpit"),
  LIGHT("Terang"),
  SYSTEM("Ikuti Sistem"),
}

enum class AccentSchemePref(val label: String) {
  CYAN("Cyan Telekom"),
  AMBER("Amber Takometer"),
  EMERALD("Emerald Eco"),
  CRIMSON("Crimson Sport"),
  COBALT("Cobalt Malam"),
  TITANIUM("Titanium Monokrom"),
}

enum class FontFamilyPref(val label: String) {
  SPACE_GROTESK("Space Grotesk"),
  PLUS_JAKARTA("Plus Jakarta Sans"),
  JETBRAINS_MONO("JetBrains Mono"),
}

enum class FontWeightPref(val label: String) {
  NORMAL("Reguler"),
  MEDIUM("Medium"),
  BOLD("Tebal"),
}

enum class FontSizePref(val label: String, val multiplier: Float) {
  SMALL("Kecil", 0.9f),
  STANDARD("Standar", 1.0f),
  LARGE("Besar", 1.12f),
  EXTRA("Ekstra", 1.24f),
}

enum class DashboardWidgetId(val label: String) {
  RPM("RPM Mesin"),
  COOLANT("Suhu Coolant"),
  VOLTAGE("Voltase Adaptor"),
  LOAD("Beban Mesin"),
  THROTTLE("Posisi Throttle"),
  MAF("Aliran Udara (MAF)"),
  STFT("Koreksi BBM (STFT)"),
  IAT("Suhu Intake (IAT)"),
}

enum class DashboardGaugeId(
  val label: String,
  val shortLabel: String,
  val defaultUnit: String,
  val minValue: Double,
  val maxValue: Double,
  val warningThreshold: Double?,
  val linkedPid: ObdPid? = null,
  val extraMetricKey: String? = null,
) {
  RPM("RPM Mesin", "RPM", "rpm", 0.0, 8000.0, 6500.0, linkedPid = ObdPid.RPM),
  SPEED("Kecepatan", "Speed", "km/jam", 0.0, 220.0, null, linkedPid = ObdPid.SPEED),
  COOLANT("Suhu Coolant", "ECT", "°C", 0.0, 130.0, 102.0, linkedPid = ObdPid.COOLANT),
  VOLTAGE("Voltase ECU (0142)", "Volt", "V", 9.0, 16.0, 14.9, linkedPid = ObdPid.ECU_VOLTAGE),
  THROTTLE("Posisi Throttle", "TPS", "%", 0.0, 100.0, null, linkedPid = ObdPid.THROTTLE),
  ENGINE_LOAD("Beban Mesin", "Load", "%", 0.0, 100.0, 90.0, linkedPid = ObdPid.ENGINE_LOAD),
  MAF("Aliran Udara (MAF)", "MAF", "g/s", 0.0, 120.0, null, linkedPid = ObdPid.MAF),
  IAT("Suhu Intake (IAT)", "IAT", "°C", -10.0, 90.0, 65.0, linkedPid = ObdPid.IAT),
  MAP("Tekanan Intake (MAP)", "MAP", "kPa", 0.0, 255.0, null, linkedPid = ObdPid.MAP),
  STFT("Koreksi BBM (STFT)", "STFT", "%", -25.0, 25.0, 18.0, linkedPid = ObdPid.STFT),
  LTFT("Self-Learn (LTFT)", "LTFT", "%", -25.0, 25.0, 18.0, linkedPid = ObdPid.LTFT),
  O2_B1S1("O2 B1S1 (0114/24)", "O2 S1", "V", 0.0, 1.2, null, linkedPid = ObdPid.O2_B1S1),
  FUEL_PRESSURE("Tekanan BBM", "Fuel P", "kPa", 0.0, 500.0, null, linkedPid = ObdPid.FUEL_PRESSURE),
  IGN_TIMING("Timing Pengapian", "Timing", "°BTDC", -15.0, 60.0, null, linkedPid = ObdPid.IGNITION_TIMING, extraMetricKey = "IGN_TIMING"),
  IACV("Katup Idle (IACV)", "IACV", "%", 0.0, 100.0, null, extraMetricKey = "IACV_AAC"),
  INJ_PULSE("Injector Pulse B1", "Injektor", "ms", 0.0, 25.0, null, extraMetricKey = "INJ_PULSE"),
  BASE_FUEL("Base Fuel Schedule", "BaseFuel", "ms", 0.0, 25.0, null, extraMetricKey = "BASE_FUEL"),
  TPS1_VOLT("Tegangan TPS 1", "TPS1 V", "V", 0.0, 5.0, null, extraMetricKey = "TPS1_VOLT"),
  MAF_VOLT("Tegangan MAF", "MAF V", "V", 0.0, 5.0, null, extraMetricKey = "MAF_VOLT"),
  APP1_VOLT("Pedal Gas (APP 1)", "APP1 V", "V", 0.0, 5.0, null, extraMetricKey = "APP1_VOLT"),
  ALT_DUTY("Duty Alternator", "Alt Duty", "%", 0.0, 100.0, null, extraMetricKey = "ALT_DUTY"),
  PURGE_CV("Purge EVAP Valve", "EVAP", "%", 0.0, 100.0, null, extraMetricKey = "PURGE_CV"),
}

data class AppPreferences(
  val connection: ConnectionConfig = ConnectionConfig(),
  val useMph: Boolean = false,
  val useFahrenheit: Boolean = false,
  val useLPer100Km: Boolean = false,
  val enabledWidgets: Set<DashboardWidgetId> =
    setOf(
      DashboardWidgetId.RPM,
      DashboardWidgetId.COOLANT,
      DashboardWidgetId.VOLTAGE,
      DashboardWidgetId.LOAD,
      DashboardWidgetId.THROTTLE,
      DashboardWidgetId.MAF,
    ),
  val dashboardGauges: List<DashboardGaugeId> =
    listOf(DashboardGaugeId.RPM, DashboardGaugeId.SPEED),
  val dashboardGaugeColumns: Int = 2,
  val favoritePids: Set<ObdPid> =
    setOf(ObdPid.RPM, ObdPid.SPEED, ObdPid.COOLANT, ObdPid.THROTTLE, ObdPid.MAF),
  val rpmMaxScale: Int = 8000,
  val speedMaxScale: Int = 220,
  val coolantWarningC: Int = 102,
  val voltageLowWarning: Double = 11.8,
  val voltageHighWarning: Double = 14.9,
  val themeMode: ThemeModePref = ThemeModePref.DARK,
  val accentScheme: AccentSchemePref = AccentSchemePref.CYAN,
  val fontFamily: FontFamilyPref = FontFamilyPref.SPACE_GROTESK,
  val fontWeight: FontWeightPref = FontWeightPref.MEDIUM,
  val fontSize: FontSizePref = FontSizePref.STANDARD,
)

class PreferencesStore(private val context: Context) {

  private object Keys {
    val CONN_TYPE = stringPreferencesKey("conn_type")
    val BT_NAME = stringPreferencesKey("bt_name")
    val BT_ADDRESS = stringPreferencesKey("bt_address")
    val WIFI_HOST = stringPreferencesKey("wifi_host")
    val WIFI_PORT = intPreferencesKey("wifi_port")
    val PROTOCOL = stringPreferencesKey("protocol")
    val TIMEOUT_MS = longPreferencesKey("timeout_ms")
    val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")

    val USE_MPH = booleanPreferencesKey("use_mph")
    val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
    val USE_L100KM = booleanPreferencesKey("use_l100km")
    val WIDGETS = stringPreferencesKey("widgets")
    val DASHBOARD_GAUGES = stringPreferencesKey("dashboard_gauges")
    val DASHBOARD_GAUGE_COLS = intPreferencesKey("dashboard_gauge_cols")
    val FAVORITE_PIDS = stringPreferencesKey("favorite_pids")

    val RPM_MAX = intPreferencesKey("rpm_max")
    val SPEED_MAX = intPreferencesKey("speed_max")
    val COOLANT_WARN = intPreferencesKey("coolant_warn")
    val VOLT_LOW = doublePreferencesKey("volt_low")
    val VOLT_HIGH = doublePreferencesKey("volt_high")

    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT_SCHEME = stringPreferencesKey("accent_scheme")
    val FONT_FAMILY = stringPreferencesKey("font_family")
    val FONT_WEIGHT = stringPreferencesKey("font_weight")
    val FONT_SIZE = stringPreferencesKey("font_size")
  }

  val preferences: Flow<AppPreferences> =
    context.dataStore.data.map { prefs ->
      val rawConnType = prefs[Keys.CONN_TYPE] ?: ConnectionMode.BLUETOOTH.name
      val connMode =
        runCatching { ConnectionMode.valueOf(rawConnType) }.getOrDefault(ConnectionMode.BLUETOOTH)
      val protocol =
        runCatching { ElmProtocol.valueOf(prefs[Keys.PROTOCOL] ?: ElmProtocol.AUTO.name) }
          .getOrDefault(ElmProtocol.AUTO)

      val widgetSet =
        prefs[Keys.WIDGETS]
          ?.split(',')
          ?.mapNotNull { name -> runCatching { DashboardWidgetId.valueOf(name) }.getOrNull() }
          ?.toSet()
          ?.takeIf { it.isNotEmpty() }
          ?: AppPreferences().enabledWidgets

      val gaugeList =
        prefs[Keys.DASHBOARD_GAUGES]
          ?.split(',')
          ?.mapNotNull { name -> runCatching { DashboardGaugeId.valueOf(name) }.getOrNull() }
          ?.distinct()
          ?.takeIf { it.isNotEmpty() }
          ?: AppPreferences().dashboardGauges

      val gaugeCols = (prefs[Keys.DASHBOARD_GAUGE_COLS] ?: 2).coerceIn(1, 3)

      val favSet =
        prefs[Keys.FAVORITE_PIDS]
          ?.split(',')
          ?.mapNotNull { name -> runCatching { ObdPid.valueOf(name) }.getOrNull() }
          ?.toSet()
          ?: AppPreferences().favoritePids

      AppPreferences(
        connection =
          ConnectionConfig(
            mode = connMode,
            btDeviceName = prefs[Keys.BT_NAME] ?: "",
            btDeviceAddress = prefs[Keys.BT_ADDRESS] ?: "",
            wifiHost = prefs[Keys.WIFI_HOST] ?: "192.168.0.10",
            wifiPort = prefs[Keys.WIFI_PORT] ?: 35000,
            protocol = protocol,
            timeoutMs = prefs[Keys.TIMEOUT_MS] ?: 1500L,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
          ),
        useMph = prefs[Keys.USE_MPH] ?: false,
        useFahrenheit = prefs[Keys.USE_FAHRENHEIT] ?: false,
        useLPer100Km = prefs[Keys.USE_L100KM] ?: false,
        enabledWidgets = widgetSet,
        dashboardGauges = gaugeList,
        dashboardGaugeColumns = gaugeCols,
        favoritePids = favSet,
        rpmMaxScale = prefs[Keys.RPM_MAX] ?: 8000,
        speedMaxScale = prefs[Keys.SPEED_MAX] ?: 220,
        coolantWarningC = prefs[Keys.COOLANT_WARN] ?: 102,
        voltageLowWarning = prefs[Keys.VOLT_LOW] ?: 11.8,
        voltageHighWarning = prefs[Keys.VOLT_HIGH] ?: 14.9,
        themeMode =
          runCatching { ThemeModePref.valueOf(prefs[Keys.THEME_MODE] ?: ThemeModePref.DARK.name) }
            .getOrDefault(ThemeModePref.DARK),
        accentScheme =
          runCatching { AccentSchemePref.valueOf(prefs[Keys.ACCENT_SCHEME] ?: AccentSchemePref.CYAN.name) }
            .getOrDefault(AccentSchemePref.CYAN),
        fontFamily =
          runCatching { FontFamilyPref.valueOf(prefs[Keys.FONT_FAMILY] ?: FontFamilyPref.SPACE_GROTESK.name) }
            .getOrDefault(FontFamilyPref.SPACE_GROTESK),
        fontWeight =
          runCatching { FontWeightPref.valueOf(prefs[Keys.FONT_WEIGHT] ?: FontWeightPref.MEDIUM.name) }
            .getOrDefault(FontWeightPref.MEDIUM),
        fontSize =
          runCatching { FontSizePref.valueOf(prefs[Keys.FONT_SIZE] ?: FontSizePref.STANDARD.name) }
            .getOrDefault(FontSizePref.STANDARD),
      )
    }

  suspend fun updateConnection(
    transportMode: ConnectionMode? = null,
    btName: String? = null,
    btAddress: String? = null,
    wifiHost: String? = null,
    wifiPort: Int? = null,
    protocol: ElmProtocol? = null,
    timeoutMs: Long? = null,
    autoReconnect: Boolean? = null,
  ) {
    context.dataStore.edit { prefs ->
      transportMode?.let { prefs[Keys.CONN_TYPE] = it.name }
      btName?.let { prefs[Keys.BT_NAME] = it }
      btAddress?.let { prefs[Keys.BT_ADDRESS] = it }
      wifiHost?.let { prefs[Keys.WIFI_HOST] = it }
      wifiPort?.let { prefs[Keys.WIFI_PORT] = it }
      protocol?.let { prefs[Keys.PROTOCOL] = it.name }
      timeoutMs?.let { prefs[Keys.TIMEOUT_MS] = it }
      autoReconnect?.let { prefs[Keys.AUTO_RECONNECT] = it }
    }
  }

  suspend fun updateUnits(useMph: Boolean? = null, useFahrenheit: Boolean? = null, useL100Km: Boolean? = null) {
    context.dataStore.edit { prefs ->
      useMph?.let { prefs[Keys.USE_MPH] = it }
      useFahrenheit?.let { prefs[Keys.USE_FAHRENHEIT] = it }
      useL100Km?.let { prefs[Keys.USE_L100KM] = it }
    }
  }

  suspend fun toggleWidget(widget: DashboardWidgetId) {
    context.dataStore.edit { prefs ->
      val current =
        prefs[Keys.WIDGETS]
          ?.split(',')
          ?.mapNotNull { runCatching { DashboardWidgetId.valueOf(it) }.getOrNull() }
          ?.toMutableSet()
          ?: AppPreferences().enabledWidgets.toMutableSet()
      if (current.contains(widget) && current.size > 1) {
        current.remove(widget)
      } else {
        current.add(widget)
      }
      prefs[Keys.WIDGETS] = current.joinToString(",") { it.name }
    }
  }

  suspend fun toggleDashboardGauge(gauge: DashboardGaugeId) {
    context.dataStore.edit { prefs ->
      val current =
        prefs[Keys.DASHBOARD_GAUGES]
          ?.split(',')
          ?.mapNotNull { runCatching { DashboardGaugeId.valueOf(it) }.getOrNull() }
          ?.distinct()
          ?.toMutableList()
          ?: AppPreferences().dashboardGauges.toMutableList()
      if (current.contains(gauge)) {
        if (current.size > 1) {
          current.remove(gauge)
        }
      } else if (current.size < 10) {
        current.add(gauge)
      }
      prefs[Keys.DASHBOARD_GAUGES] = current.joinToString(",") { it.name }
    }
  }

  suspend fun moveDashboardGauge(gauge: DashboardGaugeId, delta: Int) {
    context.dataStore.edit { prefs ->
      val current =
        prefs[Keys.DASHBOARD_GAUGES]
          ?.split(',')
          ?.mapNotNull { runCatching { DashboardGaugeId.valueOf(it) }.getOrNull() }
          ?.distinct()
          ?.toMutableList()
          ?: AppPreferences().dashboardGauges.toMutableList()
      val idx = current.indexOf(gauge)
      val target = idx + delta
      if (idx in current.indices && target in current.indices) {
        val item = current.removeAt(idx)
        current.add(target, item)
        prefs[Keys.DASHBOARD_GAUGES] = current.joinToString(",") { it.name }
      }
    }
  }

  suspend fun setDashboardGauges(gauges: List<DashboardGaugeId>, columns: Int? = null) {
    val clean = gauges.distinct().take(10)
    if (clean.isEmpty()) return
    context.dataStore.edit { prefs ->
      prefs[Keys.DASHBOARD_GAUGES] = clean.joinToString(",") { it.name }
      columns?.let { prefs[Keys.DASHBOARD_GAUGE_COLS] = it.coerceIn(1, 3) }
    }
  }

  suspend fun setDashboardGaugeColumns(columns: Int) {
    context.dataStore.edit { prefs ->
      prefs[Keys.DASHBOARD_GAUGE_COLS] = columns.coerceIn(1, 3)
    }
  }

  suspend fun resetDashboardGauges() {
    context.dataStore.edit { prefs ->
      prefs[Keys.DASHBOARD_GAUGES] = AppPreferences().dashboardGauges.joinToString(",") { it.name }
      prefs[Keys.DASHBOARD_GAUGE_COLS] = 2
    }
  }

  suspend fun toggleFavoritePid(pid: ObdPid) {
    context.dataStore.edit { prefs ->
      val current =
        prefs[Keys.FAVORITE_PIDS]
          ?.split(',')
          ?.mapNotNull { runCatching { ObdPid.valueOf(it) }.getOrNull() }
          ?.toMutableSet()
          ?: AppPreferences().favoritePids.toMutableSet()
      if (current.contains(pid)) current.remove(pid) else current.add(pid)
      prefs[Keys.FAVORITE_PIDS] = current.joinToString(",") { it.name }
    }
  }

  suspend fun updateAlerts(
    rpmMax: Int? = null,
    speedMax: Int? = null,
    coolantWarnC: Int? = null,
    voltLow: Double? = null,
    voltHigh: Double? = null,
  ) {
    context.dataStore.edit { prefs ->
      rpmMax?.let { prefs[Keys.RPM_MAX] = it }
      speedMax?.let { prefs[Keys.SPEED_MAX] = it }
      coolantWarnC?.let { prefs[Keys.COOLANT_WARN] = it }
      voltLow?.let { prefs[Keys.VOLT_LOW] = it }
      voltHigh?.let { prefs[Keys.VOLT_HIGH] = it }
    }
  }

  suspend fun updateAppearance(
    themeMode: ThemeModePref? = null,
    accentScheme: AccentSchemePref? = null,
    fontFamily: FontFamilyPref? = null,
    fontWeight: FontWeightPref? = null,
    fontSize: FontSizePref? = null,
  ) {
    context.dataStore.edit { prefs ->
      themeMode?.let { prefs[Keys.THEME_MODE] = it.name }
      accentScheme?.let { prefs[Keys.ACCENT_SCHEME] = it.name }
      fontFamily?.let { prefs[Keys.FONT_FAMILY] = it.name }
      fontWeight?.let { prefs[Keys.FONT_WEIGHT] = it.name }
      fontSize?.let { prefs[Keys.FONT_SIZE] = it.name }
    }
  }
}
