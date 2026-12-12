package id.periyadi.pydroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import id.periyadi.pydroid.data.LiveMetrics
import id.periyadi.pydroid.data.Sampler
import id.periyadi.pydroid.tools.AppManagerScreen
import id.periyadi.pydroid.tools.CleanerScreen
import id.periyadi.pydroid.tools.PingScreen
import id.periyadi.pydroid.tools.SpeedTestScreen
import id.periyadi.pydroid.ui.screens.DashboardScreen
import id.periyadi.pydroid.ui.screens.InfoScreen
import id.periyadi.pydroid.ui.screens.NetworkScreen
import id.periyadi.pydroid.ui.screens.ToolsScreen
import id.periyadi.pydroid.ui.theme.PYTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    DASH("Dasbor", Icons.Rounded.Speed),
    NET("Jaringan", Icons.Rounded.NetworkCheck),
    TOOLS("Tools", Icons.Rounded.Build),
    INFO("Info", Icons.Rounded.PhoneAndroid),
}

enum class Tool(val title: String) {
    CLEANER("Pembersih & Analisis File"),
    APPS("Manajer Aplikasi"),
    SPEED("Speed Test"),
    PING("Ping & DNS"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val sampler = Sampler(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    LiveMetrics.tick(sampler)
                    delay(1000)
                }
            }
        }
        setContent { PYTheme { AppRoot() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.DASH) }
    var tool by rememberSaveable { mutableStateOf<Tool?>(null) }
    BackHandler(enabled = tool != null) { tool = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tool?.title ?: "PY-Droid", fontWeight = FontWeight.Bold)
                        if (tool == null) {
                            Text(
                                "Monitor & tools perangkat",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (tool != null) {
                        IconButton(onClick = { tool = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (tool == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (val current = tool) {
                Tool.CLEANER -> CleanerScreen()
                Tool.APPS -> AppManagerScreen()
                Tool.SPEED -> SpeedTestScreen()
                Tool.PING -> PingScreen()
                null -> when (tab) {
                    Tab.DASH -> DashboardScreen()
                    Tab.NET -> NetworkScreen()
                    Tab.TOOLS -> ToolsScreen(onOpen = { tool = it })
                    Tab.INFO -> InfoScreen()
                }
            }
        }
    }
}
