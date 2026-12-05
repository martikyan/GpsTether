package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.TetherConfig
import com.example.model.TetherMode
import com.example.model.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.tetherDataStore: DataStore<Preferences> by preferencesDataStore(name = "gps_tether_config")

class TetherPreferencesRepository(private val context: Context) {

    private object Keys {
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_TRANSPORT = stringPreferencesKey("last_transport")
        val WIFI_SHARING_ENABLED = booleanPreferencesKey("wifi_sharing_enabled")
        val TCP_PORT = intPreferencesKey("tcp_port")
        val INTERVAL_SECONDS = intPreferencesKey("interval_seconds")
        val INTERVAL_MILLIS = longPreferencesKey("interval_millis")
        val SMART_INTERVAL_ENABLED = booleanPreferencesKey("smart_interval_enabled")
        val SMART_SKIP_COUNT = intPreferencesKey("smart_skip_count")
        val TARGET_HOST_IP = stringPreferencesKey("target_host_ip")
        val TARGET_BT_ADDRESS = stringPreferencesKey("target_bt_address")
        val TARGET_BT_NAME = stringPreferencesKey("target_bt_name")
        val SHOW_NMEA_MONITOR = booleanPreferencesKey("show_nmea_monitor")
    }

    val configFlow: Flow<TetherConfig> = context.tetherDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            TetherConfig(
                lastMode = runCatching {
                    TetherMode.valueOf(prefs[Keys.LAST_MODE] ?: TetherMode.NONE.name)
                }.getOrDefault(TetherMode.NONE),
                lastTransport = runCatching {
                    TransportType.valueOf(prefs[Keys.LAST_TRANSPORT] ?: TransportType.WIFI.name)
                }.getOrDefault(TransportType.WIFI),
                wifiSharingEnabled = prefs[Keys.WIFI_SHARING_ENABLED] ?: true,
                tcpPort = (prefs[Keys.TCP_PORT] ?: TetherConfig.DEFAULT_TCP_PORT).coerceIn(1024, 65535),
                intervalMillis = (
                    prefs[Keys.INTERVAL_MILLIS]
                        ?: prefs[Keys.INTERVAL_SECONDS]?.let { it * 1000L }
                        ?: TetherConfig.DEFAULT_INTERVAL_MILLIS
                    ).coerceIn(TetherConfig.MIN_INTERVAL_MILLIS, TetherConfig.MAX_INTERVAL_MILLIS),
                smartIntervalEnabled = prefs[Keys.SMART_INTERVAL_ENABLED] ?: TetherConfig.DEFAULT_SMART_INTERVAL_ENABLED,
                smartSkipCount = (prefs[Keys.SMART_SKIP_COUNT] ?: TetherConfig.DEFAULT_SMART_SKIP_COUNT)
                    .coerceIn(TetherConfig.MIN_SMART_SKIP_COUNT, TetherConfig.MAX_SMART_SKIP_COUNT),
                targetHostIp = prefs[Keys.TARGET_HOST_IP] ?: TetherConfig.DEFAULT_HOST_IP,
                targetBtAddress = prefs[Keys.TARGET_BT_ADDRESS] ?: "",
                targetBtName = prefs[Keys.TARGET_BT_NAME] ?: "",
                showNmeaMonitor = prefs[Keys.SHOW_NMEA_MONITOR] ?: false,
            )
        }

    suspend fun getCurrentConfig(): TetherConfig = configFlow.first()

    suspend fun saveLastSession(mode: TetherMode, transport: TransportType) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.LAST_MODE] = mode.name
            prefs[Keys.LAST_TRANSPORT] = transport.name
        }
    }

    suspend fun clearLastMode() {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.LAST_MODE] = TetherMode.NONE.name
        }
    }

    suspend fun setWifiSharingEnabled(enabled: Boolean) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.WIFI_SHARING_ENABLED] = enabled
        }
    }

    suspend fun setTcpPort(port: Int) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.TCP_PORT] = port.coerceIn(1024, 65535)
        }
    }

    suspend fun setIntervalMillis(millis: Long) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.INTERVAL_MILLIS] = millis.coerceIn(
                TetherConfig.MIN_INTERVAL_MILLIS,
                TetherConfig.MAX_INTERVAL_MILLIS,
            )
        }
    }

    suspend fun setSmartIntervalEnabled(enabled: Boolean) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.SMART_INTERVAL_ENABLED] = enabled
        }
    }

    suspend fun setSmartSkipCount(count: Int) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.SMART_SKIP_COUNT] = count.coerceIn(
                TetherConfig.MIN_SMART_SKIP_COUNT,
                TetherConfig.MAX_SMART_SKIP_COUNT,
            )
        }
    }

    suspend fun setTargetHostIp(ip: String) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.TARGET_HOST_IP] = ip.trim()
        }
    }

    suspend fun setTargetBluetoothDevice(address: String, name: String) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.TARGET_BT_ADDRESS] = address
            prefs[Keys.TARGET_BT_NAME] = name
        }
    }

    suspend fun setShowNmeaMonitor(show: Boolean) {
        context.tetherDataStore.edit { prefs ->
            prefs[Keys.SHOW_NMEA_MONITOR] = show
        }
    }
}
