package jp.ikanoshiokara.pixelpilot.android.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import jp.ikanoshiokara.pixelpilot.android.BuildConfig
import jp.ikanoshiokara.pixelpilot.android.R
import jp.ikanoshiokara.pixelpilot.model.connection.HostDevice
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import jp.ikanoshiokara.pixelpilot.model.settings.MouseSettings
import jp.ikanoshiokara.pixelpilot.model.settings.ScrollDirection
import jp.ikanoshiokara.pixelpilot.view.common.PixelPilotColors
import kotlin.math.roundToInt

/** 移動感度のつまみの刻み(0.1 ずつ)。 */
private const val SENSITIVITY_STEP = 0.1f

/**
 * 設定画面(docs/design/v2.0-standard.md 9.)。メイン画面の「設定」タブに出す。
 *
 * 上から順に、接続中のホストの設定(OS・キーボード配列)と切断・選び直し、共通の設定(マウス・画面)、バージョンを置く。
 *
 * @param onDisconnect 切断した後に呼ぶ(ホスト選択画面へ戻す)。切断そのものは [SettingsViewModel.disconnect] で行う
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onDisconnect: () -> Unit) {
    val mouse by viewModel.mouseSettings.collectAsState()
    val app by viewModel.appSettings.collectAsState()
    val host by viewModel.host.collectAsState()
    val hostSettings by viewModel.hostSettings.collectAsState()
    var confirmingDisconnect by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = PixelPilotColors.OnSurface,
            modifier = Modifier.semantics { heading() },
        )

        // ホストごとの設定は接続しているホストのもの。メイン画面はつながってから開くため、通常は null にならない
        SectionHeader(stringResource(R.string.settings_section_connection))
        host?.let { current ->
            Text(
                text = stringResource(R.string.settings_host_connected, current.displayName()),
                style = MaterialTheme.typography.bodyLarge,
                color = PixelPilotColors.OnSurface,
            )
            Text(
                text = stringResource(R.string.settings_host_note),
                style = MaterialTheme.typography.bodySmall,
                color = PixelPilotColors.OnSurfaceMuted,
            )
            ChoiceSetting(
                title = stringResource(R.string.settings_host_os),
                options = HostOs.entries,
                selected = hostSettings.os,
                label = { stringResource(it.label) },
                note = { it.note?.let { note -> stringResource(note) } },
                onChange = viewModel::setHostOs,
            )
            ChoiceSetting(
                title = stringResource(R.string.settings_keyboard_layout),
                options = KeyboardLayoutType.entries,
                selected = hostSettings.keyboardLayout,
                label = { stringResource(it.label) },
                note = { stringResource(it.note) },
                onChange = viewModel::setKeyboardLayout,
            )
        }
        OutlinedButton(
            onClick = { confirmingDisconnect = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(text = stringResource(R.string.disconnect), color = PixelPilotColors.OnSurface)
        }

        SectionHeader(stringResource(R.string.settings_section_mouse))
        SensitivitySetting(mouse.sensitivity, onChange = viewModel::setSensitivity)
        ChoiceSetting(
            title = stringResource(R.string.settings_scroll_direction),
            options = ScrollDirection.entries,
            selected = mouse.scrollDirection,
            label = { stringResource(it.label) },
            note = { stringResource(it.note) },
            onChange = viewModel::setScrollDirection,
        )
        SwitchSetting(
            title = stringResource(R.string.settings_show_buttons),
            description = stringResource(R.string.settings_show_buttons_note),
            checked = mouse.showButtons,
            onChange = viewModel::setShowButtons,
        )

        SectionHeader(stringResource(R.string.settings_section_screen))
        SwitchSetting(
            title = stringResource(R.string.settings_keep_screen_on),
            description = stringResource(R.string.settings_keep_screen_on_note),
            checked = app.keepScreenOn,
            onChange = viewModel::setKeepScreenOn,
        )

        HorizontalDivider(color = PixelPilotColors.Outline, modifier = Modifier.padding(top = 8.dp))
        // デバッグ版は「2.0.0-debug+<コミット>」になり、どのコードのビルドか分かる(#99)
        Text(
            text = stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = PixelPilotColors.OnSurfaceMuted,
        )
    }

    if (confirmingDisconnect) {
        DisconnectDialog(
            host = host,
            onConfirm = {
                confirmingDisconnect = false
                viewModel.disconnect()
                onDisconnect()
            },
            onDismiss = { confirmingDisconnect = false },
        )
    }
}

/**
 * 切断の確認。メイン画面は誤操作で接続が切れないようにしている(13. 決定事項 8)ため、設定からの切断も確認してから行う。
 */
@Composable
private fun DisconnectDialog(host: HostDevice?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = host?.let { stringResource(R.string.disconnect_confirm_title, it.displayName()) }
                    ?: stringResource(R.string.disconnect_confirm_title_unknown),
            )
        },
        text = { Text(text = stringResource(R.string.disconnect_confirm_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(text = stringResource(R.string.disconnect_confirm_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.pairing_cancel)) }
        },
    )
}

/** ホストの表示名。名前が取れない機器はアドレスで示す(機器名はハードコードしない)。 */
@Composable
private fun HostDevice.displayName(): String = name ?: stringResource(R.string.unnamed_host, address)

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = PixelPilotColors.Accent,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
    )
}

/**
 * 移動感度。つまみを動かしている間は画面の中だけで値を変え、離したときに保存する(動かすたびに書き込まないため)。
 */
@Composable
private fun SensitivitySetting(sensitivity: Float, onChange: (Float) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: sensitivity
    val range = MouseSettings.SENSITIVITY_RANGE
    val label = stringResource(R.string.settings_sensitivity_value, shown)

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.settings_sensitivity),
                style = MaterialTheme.typography.bodyLarge,
                color = PixelPilotColors.OnSurface,
                modifier = Modifier.weight(1f),
            )
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = PixelPilotColors.OnSurfaceMuted)
        }
        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let(onChange)
                dragging = null
            },
            valueRange = range,
            // 刻みの数(両端を除く)。0.5〜2.0 を 0.1 ずつなら 14
            steps = ((range.endInclusive - range.start) / SENSITIVITY_STEP).roundToInt() - 1,
            modifier = Modifier.semantics { stateDescription = label },
        )
    }
}

/**
 * 選択肢から 1 つを選ぶ項目(ラジオボタン)。行全体を押して選べるようにし、補足があれば選択肢の下に添える。
 */
@Composable
private fun <T> ChoiceSetting(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    note: @Composable (T) -> String?,
    onChange: (T) -> Unit,
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = PixelPilotColors.OnSurface,
        )
        Column(modifier = Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onChange(option) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 行全体で選ぶため、ボタン自体のクリックは受けない
                    RadioButton(selected = option == selected, onClick = null)
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            text = label(option),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PixelPilotColors.OnSurface,
                        )
                        note(option)?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = PixelPilotColors.OnSurfaceMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ScrollDirection.label: Int
    get() = when (this) {
        ScrollDirection.NATURAL -> R.string.settings_scroll_natural
        ScrollDirection.TRADITIONAL -> R.string.settings_scroll_traditional
    }

private val ScrollDirection.note: Int
    get() = when (this) {
        ScrollDirection.NATURAL -> R.string.settings_scroll_natural_note
        ScrollDirection.TRADITIONAL -> R.string.settings_scroll_traditional_note
    }

private val HostOs.label: Int
    get() = when (this) {
        HostOs.WINDOWS -> R.string.settings_host_os_windows
        HostOs.MACOS -> R.string.settings_host_os_macos
        HostOs.OTHER -> R.string.settings_host_os_other
    }

private val HostOs.note: Int?
    get() = when (this) {
        HostOs.WINDOWS, HostOs.MACOS -> null
        HostOs.OTHER -> R.string.settings_host_os_other_note
    }

private val KeyboardLayoutType.label: Int
    get() = when (this) {
        KeyboardLayoutType.US -> R.string.settings_keyboard_layout_us
        KeyboardLayoutType.JIS -> R.string.settings_keyboard_layout_jis
    }

private val KeyboardLayoutType.note: Int
    get() = when (this) {
        KeyboardLayoutType.US -> R.string.settings_keyboard_layout_us_note
        KeyboardLayoutType.JIS -> R.string.settings_keyboard_layout_jis_note
    }

/** オン・オフの項目。行全体を押して切り替えられるようにし、補足の文言を下に添える。 */
@Composable
private fun SwitchSetting(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = PixelPilotColors.OnSurface)
            Text(text = description, style = MaterialTheme.typography.bodySmall, color = PixelPilotColors.OnSurfaceMuted)
        }
        // 行全体で切り替えるため、スイッチ自体の操作は受けない
        Switch(checked = checked, onCheckedChange = null)
    }
}

