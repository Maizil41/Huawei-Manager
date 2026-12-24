package com.mutiarawrt.huaweimanager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mutiarawrt.huaweimanager.data.ModemDashboard
import com.mutiarawrt.huaweimanager.data.SmsMessage
import com.mutiarawrt.huaweimanager.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HuaweiManagerTheme {
                HuaweiManagerApp()
            }
        }
    }
}

private enum class NavTab(val label: String, val icon: ImageVector) {
    Dashboard("Sinyal", Icons.Default.NetworkCheck),
    Sms("SMS", Icons.Default.Sms),
    Device("Perangkat", Icons.Default.Router),
    Settings("Setelan", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HuaweiManagerApp(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    var currentTab by remember { mutableStateOf(NavTab.Dashboard) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearMessage()
        }
    }

    LaunchedEffect(currentTab) {
        if (currentTab == NavTab.Sms) vm.loadSms()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (state.isConnected) AccentEmerald else AccentRose)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Huawei Manager", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                text = state.config.host,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (currentTab == NavTab.Sms) vm.loadSms() else vm.refreshDashboard()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = AccentCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark) {
                NavTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AccentCyan,
                            selectedTextColor = AccentCyan,
                            indicatorColor = SurfaceElevated,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .padding(padding)
        ) {
            when (currentTab) {
                NavTab.Dashboard -> DashboardScreen(state, onRetry = { vm.refreshDashboard() })
                NavTab.Sms -> SmsScreen(
                    messages = state.smsList,
                    totalCount = state.smsCount,
                    isLoading = state.isSmsLoading,
                    onMarkRead = { vm.markSmsRead(it) },
                    onDelete = { vm.deleteSms(it) }
                )
                NavTab.Device -> DeviceScreen(state.dashboard)
                NavTab.Settings -> SettingsScreen(state) { newCfg -> vm.updateConfig(newCfg) }
            }
        }
    }
}

@Composable
private fun DashboardScreen(state: UiState, onRetry: () -> Unit) {
    val dash = state.dashboard
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.error != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = AccentRose.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gagal terhubung", fontWeight = FontWeight.Bold, color = AccentRose, fontSize = 13.sp)
                        Text(state.error, color = TextSecondary, fontSize = 12.sp)
                    }
                    TextButton(onClick = onRetry) {
                        Text("Coba lagi", color = AccentRose)
                    }
                }
            }
        }

        val net = dash?.network
        val modeLabel = when (net?.netMode) {
            "7" -> "4G LTE"
            "2" -> "3G WCDMA"
            "0" -> "2G GSM"
            else -> "—"
        }

        // Hero Operator Card
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = net?.operator ?: "Menunggu modem...",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "PLMN: ${net?.plmn ?: "—"}  •  SIM: ${net?.status ?: "—"}",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                    Surface(
                        color = AccentCyan.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = modeLabel,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BadgeChip("Band", net?.band ?: "—")
                    BadgeChip("BW DL/UL", "${net?.bwDl ?: "—"}/${net?.bwUl ?: "—"} MHz")
                    BadgeChip("Signal", "${net?.signal ?: "—"}/5")
                }
            }
        }

        // Traffic Speed Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SpeedCard(
                title = "Download",
                value = dash?.traffic?.rx ?: "0.00 b/s",
                icon = Icons.Default.ArrowDownward,
                tint = AccentEmerald,
                modifier = Modifier.weight(1f)
            )
            SpeedCard(
                title = "Upload",
                value = dash?.traffic?.tx ?: "0.00 b/s",
                icon = Icons.Default.ArrowUpward,
                tint = AccentCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Signal Metrics Grid
        Text("Metrik Sinyal", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextSecondary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("RSRP", net?.rsrp ?: "—", signalColor(net?.rsrp, -85, -100), Modifier.weight(1f))
            MetricTile("RSRQ", net?.rsrq ?: "—", signalColor(net?.rsrq, -10, -15), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("SINR", net?.sinr ?: "—", sinrColor(net?.sinr), Modifier.weight(1f))
            MetricTile("RSSI", net?.rssi ?: "—", signalColor(net?.rssi, -65, -80), Modifier.weight(1f))
        }

        // Cell ID & Radio Details
        Text("Informasi Cell & Frekuensi", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextSecondary)
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Cell ID (Dec / Hex)", "${net?.cellIdDec ?: "—"} / ${net?.cellIdHex ?: "—"}")
                InfoRow("eNB / RNC", net?.enbRnc?.toString() ?: "—")
                InfoRow("Cell Index (CI)", net?.cellIndex?.toString() ?: "—")
                InfoRow("PCI", net?.pci ?: "—")
                InfoRow("LAC (Dec / Hex)", "${net?.lacDec ?: "—"} / ${net?.lacHex ?: "—"}")
                InfoRow("EARFCN (DL / UL)", "${net?.earfcnDl ?: "—"} / ${net?.earfcnUl ?: "—"}")
                InfoRow("Freq (DL / UL)", "${net?.freqDl ?: "—"} / ${net?.freqUl ?: "—"}")
                if (net?.rscp != null || net?.ecio != null) {
                    InfoRow("RSCP / ECIO", "${net.rscp ?: "—"} / ${net.ecio ?: "—"}")
                }
            }
        }

        // Data Usage Card
        val conn = dash?.connection
        Text("Pemakaian Data & Uptime", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextSecondary)
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRow("Sesi DL / UL", "${conn?.crx ?: "—"} / ${conn?.ctx ?: "—"}")
                InfoRow("Total DL / UL", "${conn?.trx ?: "—"} / ${conn?.ttx ?: "—"}")
                InfoRow("Durasi Sesi", conn?.cconn ?: "00:00:00")
                InfoRow("Total Durasi", conn?.tconn ?: "00:00:00")
            }
        }

        Text(
            text = "Powered by Mutiara-Wrt",
            fontSize = 11.sp,
            color = TextSecondary.copy(alpha = 0.6f),
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun SmsScreen(
    messages: List<SmsMessage>,
    totalCount: Int,
    isLoading: Boolean,
    onMarkRead: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = "Kotak Masuk ($totalCount)",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = TextPrimary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentCyan)
            }
            messages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Tidak ada SMS", color = TextSecondary)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(messages, key = { it.index }) { sms ->
                    val isUnread = sms.smstat == 0
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUnread) SurfaceElevated else SurfaceDark
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (isUnread) onMarkRead(sms.index) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isUnread) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(AccentCyan)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(sms.phone.ifEmpty { "Unknown" }, fontWeight = FontWeight.Bold, color = TextPrimary)
                                }
                                IconButton(
                                    onClick = { onDelete(sms.index) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = AccentRose, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(sms.content, color = TextPrimary.copy(alpha = 0.9f), fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(sms.date, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceScreen(dash: ModemDashboard?) {
    val ctx = LocalContext.current
    val dev = dash?.device
    val rows = listOf(
        "Model" to dev?.model,
        "WAN IP" to dev?.wanIp,
        "IMEI" to dev?.imei,
        "Serial Number" to dev?.serial,
        "IMSI" to dev?.imsi,
        "ICCID" to dev?.iccid,
        "MSISDN" to dev?.msisdn,
        "Hardware" to dev?.hardware,
        "Software" to dev?.software,
        "WebUI" to dev?.webui,
        "MAC 1" to dev?.mac1,
        "MAC 2" to dev?.mac2,
        "Product Family" to dev?.productFamily,
        "Classify" to dev?.classify,
        "Work Mode" to dev?.workmode
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                "Informasi Perangkat",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = TextPrimary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            Text(
                "Ketuk baris untuk menyalin nilai",
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        items(rows) { (label, value) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !value.isNullOrEmpty()) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(label, value))
                        Toast.makeText(ctx, "$label disalin", Toast.LENGTH_SHORT).show()
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(label, color = TextSecondary, fontSize = 13.sp)
                    Text(
                        value ?: "—",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    state: UiState,
    onSave: (com.mutiarawrt.huaweimanager.data.ModemConfig) -> Unit
) {
    var host by remember(state.config.host) { mutableStateOf(state.config.host) }
    var user by remember(state.config.user) { mutableStateOf(state.config.user) }
    var pass by remember(state.config.pass) { mutableStateOf(state.config.pass) }
    var autoRefresh by remember(state.config.autoRefresh) { mutableStateOf(state.config.autoRefresh) }
    var interval by remember(state.config.refreshIntervalSec) { mutableStateOf(state.config.refreshIntervalSec.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Konfigurasi Modem", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)

        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("IP / Host Modem") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text("Username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = interval,
            onValueChange = { interval = it.filter { ch -> ch.isDigit() } },
            label = { Text("Interval Refresh (detik)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto-refresh sinyal", color = TextPrimary)
            Switch(checked = autoRefresh, onCheckedChange = { autoRefresh = it })
        }

        Button(
            onClick = {
                onSave(
                    state.config.copy(
                        host = host.ifBlank { "192.168.8.1" },
                        user = user.ifBlank { "admin" },
                        pass = pass,
                        autoRefresh = autoRefresh,
                        refreshIntervalSec = interval.toIntOrNull()?.coerceIn(2, 30) ?: 3
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
        ) {
            Text("Simpan & Hubungkan", fontWeight = FontWeight.Bold, color = Color(0xFF02101A))
        }
    }
}

@Composable
private fun BadgeChip(label: String, value: String) {
    Column {
        Text(label, fontSize = 10.sp, color = TextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

@Composable
private fun SpeedCard(title: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, fontSize = 11.sp, color = TextSecondary)
                Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, fontSize = 11.sp, color = TextSecondary)
            Spacer(Modifier.height(4.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        Text(value, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
    }
}

private fun parseDb(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val match = Regex("-?\\d+").find(raw) ?: return null
    return match.value.toIntOrNull()
}

private fun signalColor(raw: String?, good: Int, mid: Int): Color {
    val v = parseDb(raw) ?: return TextPrimary
    return when {
        v >= good -> AccentEmerald
        v >= mid -> AccentAmber
        else -> AccentRose
    }
}

private fun sinrColor(raw: String?): Color {
    val v = parseDb(raw) ?: return TextPrimary
    return when {
        v >= 13 -> AccentEmerald
        v >= 0 -> AccentAmber
        else -> AccentRose
    }
}
