package com.pocketledger

import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel) {
    val activity = LocalActivity.current!!
    val prefs = remember(activity) { Prefs(activity) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFromUri(uri)
    }
    val languages = mapOf("zh-CN" to R.string.chinese, "en" to R.string.english)
    val themes = mapOf(
        Configuration.UI_MODE_NIGHT_UNDEFINED to R.string.system_theme,
        Configuration.UI_MODE_NIGHT_NO to R.string.light_theme,
        Configuration.UI_MODE_NIGHT_YES to R.string.dark_theme,
    )
    var dialog by remember { mutableIntStateOf(0) }
    val expenses = state.txs.filter { it.kind == TxKind.EXPENSE }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        SectionTitle(stringResource(R.string.appearance))
        SettingRow(Icons.Rounded.Palette, R.string.theme, themes.getValue(prefs.theme)) { dialog = R.string.theme }
        SettingRow(Icons.Rounded.Translate, R.string.language, languages.getValue(prefs.language)) { dialog = R.string.language }
        SectionTitle(stringResource(R.string.import_title))
        SettingRow(Icons.Rounded.FileOpen, R.string.pick_csv, R.string.pick_csv_detail) {
            picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        }
        SettingRow(Icons.Rounded.FolderOpen, R.string.latest_csv, R.string.latest_csv_detail) { vm.importFromExternalDir() }
        Caption(stringResource(R.string.import_help), Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        SectionTitle(stringResource(R.string.data_overview)) { Caption(stringResource(R.string.record_count, state.txs.size)) }
        InfoRow(R.string.expense, expenses)
        InfoRow(R.string.income, state.txs.filter { it.kind == TxKind.INCOME })
        InfoRow(R.string.from_savings, expenses.filter { it.fromSavings })
        Caption(stringResource(R.string.local_only), Modifier.padding(16.dp))
    }
    if (dialog != 0) {
        val language = dialog == R.string.language
        val options = if (language) languages.values else themes.values
        val current = if (language) languages[prefs.language] else themes[prefs.theme]
        AlertDialog(
            onDismissRequest = { dialog = 0 }, title = { Text(stringResource(dialog)) },
            text = {
                Column {
                    options.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().selectable(option == current, role = Role.RadioButton) {
                                dialog = 0
                                if (current != option) {
                                    if (language) prefs.language = languages.entries.single { it.value == option }.key
                                    else prefs.theme = themes.entries.single { it.value == option }.key
                                    activity.recreate()
                                }
                            }.heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = option == current, onClick = null)
                            Text(stringResource(option), Modifier.padding(start = 14.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ dialog = 0 }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: Int, subtitle: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Caption(stringResource(subtitle), Modifier.padding(top = 3.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(label: Int, txs: List<Tx>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(stringResource(label), Modifier.weight(1f), fontSize = 14.sp)
        Text(stringResource(R.string.record_total, txs.size, Money.yuan(txs.sumOf { it.amountCents })), fontSize = 14.sp)
    }
}
