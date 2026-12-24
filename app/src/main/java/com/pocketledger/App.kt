package com.pocketledger

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PocketLedgerApp(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    LedgerTheme {
        val ctx = LocalContext.current
        state.message?.let { notice ->
            val res = notice.result
            val text = if (res == null) stringResource(notice.label) else {
                stringResource(notice.label, res.inserted, res.skipped, res.paired) +
                    if (res.errors > 0) stringResource(R.string.import_errors, res.errors) else ""
            }
            LaunchedEffect(text) {
                Toast.makeText(ctx, text, Toast.LENGTH_LONG).show()
                vm.clearMessage()
            }
        }
        val pages = rememberSaveableStateHolder()
        val safeEdges = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        Surface(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).windowInsetsPadding(safeEdges)) {
            when (val route = state.route) {
                is Route.Add -> {
                    BackHandler { vm.closeAdd() }
                    AddScreen(state, vm, route.editId)
                }
                Route.Main -> {
                    BackHandler(enabled = state.tab != Tab.HOME) { vm.selectTab(Tab.HOME) }
                    Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                        Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                            if (state.loaded) pages.SaveableStateProvider(state.tab.name) {
                                when (state.tab) {
                                    Tab.HOME -> HomeScreen(state, vm)
                                    Tab.STATS -> StatsScreen(state, vm)
                                    Tab.BUDGET -> Column {
                                        LedgerBar(stringResource(R.string.budget))
                                        BudgetScreen(state, vm)
                                    }
                                    Tab.SETTINGS -> Column {
                                        LedgerBar(stringResource(R.string.settings))
                                        SettingsScreen(state, vm)
                                    }
                                }
                            }
                        }
                        BottomTabs(state.tab, vm)
                    }
                }
            }
        }
    }
}

@Composable
fun LedgerBar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
            .heightIn(min = 56.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(54.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
        BasicText(
            title, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 20.sp),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
        )
        actions()
    }
}

private data class TabItem(val tab: Tab, val label: Int, val icon: ImageVector)
private val tabs = listOf(
    TabItem(Tab.HOME, R.string.records, Icons.AutoMirrored.Rounded.ReceiptLong),
    TabItem(Tab.STATS, R.string.analysis, Icons.Rounded.PieChart),
    TabItem(Tab.BUDGET, R.string.budget, Icons.Rounded.Calculate),
    TabItem(Tab.SETTINGS, R.string.settings, Icons.Rounded.Settings),
)

@Composable
private fun BottomTabs(selected: Tab, vm: MainViewModel) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { item ->
            if (item.tab == Tab.BUDGET) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { vm.openAdd() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add, stringResource(R.string.add_transaction),
                        Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(10.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            val active = selected == item.tab
            val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).fillMaxHeight().selectable(active, role = Role.Tab) { vm.selectTab(item.tab) }
                    .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, null, Modifier.size(25.dp), tint = tint)
                Text(stringResource(item.label), color = tint, style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
