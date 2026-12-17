package dev.horizon.mobile.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.horizon.mobile.game.GameActivity
import dev.horizon.mobile.BuildConfig
import dev.horizon.mobile.R
import dev.horizon.mobile.core.NativeCore
import dev.horizon.mobile.report.DeviceInfo
import dev.horizon.mobile.report.Fact
import dev.horizon.mobile.report.Report
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PHASE = "1"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val info by produceState<DeviceInfo?>(null) {
        value = withContext(Dispatchers.Default) { DeviceInfo.read(context) }
    }
    var sharing by remember { mutableStateOf(false) }
    val failed = stringResource(R.string.share_report_failed)
    val saved = stringResource(R.string.report_saved)
    // Builds the zip off the main thread, then hands it to `deliver`; failures show in the snackbar.
    val withReport: (suspend (java.io.File) -> Unit) -> Unit = { deliver ->
        info?.let { current ->
            sharing = true
            scope.launch {
                try {
                    deliver(withContext(Dispatchers.IO) { Report.write(context, current) })
                } catch (e: Exception) {
                    snackbar.showSnackbar(failed.format(e.message ?: e.javaClass.simpleName))
                } finally {
                    sharing = false
                }
            }
        }
    }
    // For phones with no app that takes a zip: save it where the person picks, such as Downloads.
    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            withReport { zip ->
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out -> zip.inputStream().use { it.copyTo(out) } }
                }
                snackbar.showSnackbar(saved)
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                scrollBehavior = scroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            ShareBar(
                enabled = info != null && !sharing,
                busy = sharing,
                onShare = { withReport { zip -> context.startActivity(Report.shareIntent(context, zip)) } },
                onSave = { saveTo.launch(Report.fileName()) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PhaseCard() }
            item { StartGame() }
            item { AppSection() }
            item { CoreSection() }
            val current = info
            if (current == null) {
                item { Loading() }
            } else {
                item { FactSection(R.string.section_device, current.device) }
                item { FactSection(R.string.section_graphics, current.graphics) }
            }
        }
    }
}

@Composable
private fun PhaseCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.phase_title, PHASE), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.phase_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun StartGame() {
    val context = LocalContext.current
    val missing = NativeCore.loadError != null
    Column(Modifier.fillMaxWidth()) {
        Button(
            onClick = { context.startActivity(Intent(context, GameActivity::class.java)) },
            enabled = !missing,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.start_game), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(if (missing) R.string.start_game_missing else R.string.start_game_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AppSection() {
    val signing = if (BuildConfig.VERSION_NAME.endsWith("-devsigned")) R.string.signing_dev else R.string.signing_release
    Section(R.string.section_app) {
        FactRow(stringResource(R.string.label_version), BuildConfig.VERSION_NAME)
        Divider()
        FactRow(stringResource(R.string.label_signing), stringResource(signing))
    }
}

@Composable
private fun CoreSection() {
    val core = NativeCore.info()
    Section(R.string.section_core) {
        if (core != null) {
            Text(
                stringResource(R.string.core_loaded),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(4.dp))
            Text(core, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
        } else {
            Text(
                stringResource(R.string.core_missing, NativeCore.loadError.orEmpty()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun FactSection(title: Int, facts: List<Fact>) {
    Section(title) {
        facts.forEachIndexed { i, fact ->
            if (i > 0) Divider()
            FactRow(stringResource(fact.label), fact.value)
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Text(
            label,
            modifier = Modifier.width(120.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun ShareBar(enabled: Boolean, busy: Boolean, onShare: () -> Unit, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onShare, enabled = enabled, modifier = Modifier.weight(1f).height(52.dp)) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.share_report_busy))
                    } else {
                        Text(stringResource(R.string.share_report))
                    }
                }
                OutlinedButton(onClick = onSave, enabled = enabled, modifier = Modifier.height(52.dp)) {
                    Text(stringResource(R.string.save_report))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.share_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
