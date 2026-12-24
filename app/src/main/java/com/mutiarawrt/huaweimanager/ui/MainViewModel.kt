package com.mutiarawrt.huaweimanager.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mutiarawrt.huaweimanager.data.HilinkClient
import com.mutiarawrt.huaweimanager.data.ModemConfig
import com.mutiarawrt.huaweimanager.data.ModemDashboard
import com.mutiarawrt.huaweimanager.data.SmsMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val config: ModemConfig = ModemConfig(),
    val dashboard: ModemDashboard? = null,
    val smsList: List<SmsMessage> = emptyList(),
    val smsCount: Int = 0,
    val isLoading: Boolean = false,
    val isSmsLoading: Boolean = false,
    val isConnected: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("huawei_manager_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        UiState(
            config = ModemConfig(
                host = prefs.getString("host", "192.168.8.1") ?: "192.168.8.1",
                user = prefs.getString("user", "admin") ?: "admin",
                pass = prefs.getString("pass", "admin") ?: "admin",
                autoRefresh = prefs.getBoolean("autoRefresh", true),
                refreshIntervalSec = prefs.getInt("refreshIntervalSec", 3)
            )
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var client = HilinkClient(_state.value.config.host)
    private var refreshJob: Job? = null

    init {
        refreshDashboard()
        startAutoRefresh()
    }

    fun updateConfig(newConfig: ModemConfig) {
        prefs.edit()
            .putString("host", newConfig.host.trim())
            .putString("user", newConfig.user.trim())
            .putString("pass", newConfig.pass)
            .putBoolean("autoRefresh", newConfig.autoRefresh)
            .putInt("refreshIntervalSec", newConfig.refreshIntervalSec.coerceIn(2, 30))
            .apply()

        client = HilinkClient(newConfig.host.trim())
        _state.update { it.copy(config = newConfig, error = null, statusMessage = "Pengaturan disimpan") }
        refreshDashboard()
        startAutoRefresh()
    }

    private fun startAutoRefresh() {
        refreshJob?.cancel()
        if (!_state.value.config.autoRefresh) return
        refreshJob = viewModelScope.launch {
            while (true) {
                delay(_state.value.config.refreshIntervalSec * 1000L)
                fetchDashboardSilent()
            }
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            fetchDashboardSilent()
            _state.update { it.copy(isLoading = false) }
        }
    }

    private suspend fun fetchDashboardSilent() {
        val cfg = _state.value.config
        client.fetchDashboard(cfg.user, cfg.pass)
            .onSuccess { dash ->
                _state.update {
                    it.copy(dashboard = dash, isConnected = true, error = null)
                }
            }
            .onFailure { err ->
                _state.update {
                    it.copy(isConnected = false, error = err.message ?: "Koneksi gagal")
                }
            }
    }

    fun loadSms() {
        viewModelScope.launch {
            _state.update { it.copy(isSmsLoading = true, error = null) }
            val cfg = _state.value.config
            client.listSms(cfg.user, cfg.pass)
                .onSuccess { res ->
                    _state.update {
                        it.copy(smsList = res.messages, smsCount = res.count, isSmsLoading = false, isConnected = true)
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(isSmsLoading = false, error = err.message ?: "Gagal memuat SMS")
                    }
                }
        }
    }

    fun markSmsRead(index: Long) {
        viewModelScope.launch {
            val cfg = _state.value.config
            client.smsAction(cfg.user, cfg.pass, "read", index)
                .onSuccess { loadSms() }
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
        }
    }

    fun deleteSms(index: Long) {
        viewModelScope.launch {
            val cfg = _state.value.config
            client.smsAction(cfg.user, cfg.pass, "delete", index)
                .onSuccess {
                    _state.update { it.copy(statusMessage = "SMS dihapus") }
                    loadSms()
                }
                .onFailure { err -> _state.update { it.copy(error = err.message) } }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null) }
    }
}
