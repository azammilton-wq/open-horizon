package dev.horizon.mobile.ui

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
            ShareBar(enabled = info != null && !sharing, busy = sharing) {
                val current = info ?: return@ShareBar
                sharing = true
                scope.launch {
                    try {
                        val zip = withContext(Dispatchers.IO) { Report.write(context, current) }
                        context.startActivity(Report.shareIntent(context, zip))
                    } catch (e: Exception) {
                        snackbar.showSnackbar(failed.format(e.message ?: e.javaClass.simpleName))
                    } finally {
                        sharing = false
                    }
                }
            }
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
private fun AppSection() {
    val signing = if (BuildConfig.VERSION_NAME.endsWith("-devsigned")) R.string.signing_dev else R.string.signing_release
    Section(R.string.section_app) {
        Row(stringResource(R.string.label_version), BuildConfig.VERSION_NAME)
        Divider()
        Row(stringResource(R.string.label_signing), stringResource(signing))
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
            Row(stringResource(fact.label), fact.value)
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
private fun Row(label: String, value: String) {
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
private fun ShareBar(enabled: Boolean, busy: Boolean, onShare: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 3.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Button(onClick = onShare, enabled = enabled, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.share_report_busy))
                } else {
                    Text(stringResource(R.string.share_report))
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
