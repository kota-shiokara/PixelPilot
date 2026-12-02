package jp.ikanoshiokara.pixelpilot.view.keyboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardLayout
import jp.ikanoshiokara.pixelpilot.domain.transport.InputTransport
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import jp.ikanoshiokara.pixelpilot.view.common.ConnectionStatusBadge
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.Res
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_backspace_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_eisu
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_enter_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_hankaku_zenkaku
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_hankaku_zenkaku_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_henkan
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_kana
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_letters
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_letters_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_muhenkan
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_space
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_symbols
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_symbols_description
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** 文字キー(と記号)の 1 段の高さの上限。縦に長い画面でキーが間延びしないようにする。 */
private val CHARACTER_ROW_MAX_HEIGHT = 56.dp

/** 最下段の高さ。 */
private val BOTTOM_ROW_HEIGHT = 52.dp

/**
 * キーボード画面(画面デザインの仮案「メイン: キーボード」、docs/design/v2.0-standard.md 5.2)。
 * アプリ内に描いたキーボードで、キーごとに Usage を直接 [InputTransport] で送る。
 *
 * - 上から、接続状態、特殊キー・修飾キーの列([SpecialKeyRows])、文字キー、最下段(記号 / 英数 / スペース / かな / バックスペース / Enter)
 * - 文字キーはホストの配列([layoutType])の並びと刻印で描く。「記号」キーで記号の配列に切り替え、もう一度押すと戻る
 * - 英字の刻印は、Shift とホストの Caps Lock の LED に合わせて大文字・小文字を切り替える
 * - 最下段のスペースの左右には、macOS なら英数 / かな、それ以外なら配列の入力切り替えのキー(JIS: 半角/全角・無変換・変換・かな)を置く
 * - 画面から外れる(タブを切り替える)と、押しているキーと修飾キーをすべて離す
 *
 * @param hostOs ホストの OS。修飾キーのラベルと、英数 / かなキーを出すかを決める。
 * @param layoutType ホストのキーボード配列。
 */
@Composable
fun KeyboardScreen(
    hostOs: HostOs,
    layoutType: KeyboardLayoutType,
    modifier: Modifier = Modifier,
    transport: InputTransport = koinInject(),
) {
    val connection by transport.state.collectAsState()
    val controller = rememberKeyboardController(transport)
    val layout = remember(layoutType) { KeyboardLayout.of(layoutType) }
    var symbolMode by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
        ConnectionStatusBadge(connection, modifier = Modifier.padding(start = 8.dp, end = 8.dp))
        // キーは画面の下に寄せる(親指で届くように)
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            SpecialKeyRows(controller, hostOs, Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            CharacterKeys(
                controller = controller,
                layout = layout,
                symbolMode = symbolMode,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = CHARACTER_ROW_MAX_HEIGHT * SYMBOL_ROW_COUNT)
                    .fillMaxWidth(),
            )
            BottomRow(
                controller = controller,
                hostOs = hostOs,
                layout = layout,
                symbolMode = symbolMode,
                onToggleSymbols = { symbolMode = !symbolMode },
                modifier = Modifier.fillMaxWidth().height(BOTTOM_ROW_HEIGHT),
            )
        }
    }
}

/**
 * 文字キー。文字の配列では押下・解放を分けて送り、記号の配列では配列に従って (Usage, 修飾キー) を 1 回で打つ。
 * 段ごとのキーの数が違っても、キーの幅をそろえて段の中央に寄せる。
 */
@Composable
private fun CharacterKeys(
    controller: KeyboardController,
    layout: KeyboardLayout,
    symbolMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val leds by controller.keyboardLeds.collectAsState()
    Column(modifier = modifier) {
        if (symbolMode) {
            val rows = symbolRows(layout)
            val maxKeys = rows.maxOf { it.size }
            rows.forEach { row ->
                CenteredRow(keyCount = row.size, maxKeys = maxKeys, modifier = Modifier.weight(1f)) { keyModifier ->
                    row.forEach { c ->
                        val stroke = layout.strokeOf(c) ?: return@forEach
                        TapKey(label = c.toString(), onTap = { controller.type(stroke) }, modifier = keyModifier)
                    }
                }
            }
        } else {
            val maxKeys = layout.keyRows.maxOf { it.size }
            layout.keyRows.forEach { row ->
                CenteredRow(keyCount = row.size, maxKeys = maxKeys, modifier = Modifier.weight(1f)) { keyModifier ->
                    row.forEach { usage ->
                        val label = layout.labelOf(usage) ?: return@forEach
                        val (text, subLabel) = characterKeyLabel(label, controller.isShiftActive, leds.capsLock)
                        HoldKey(
                            usage = usage,
                            label = text,
                            subLabel = subLabel,
                            controller = controller,
                            modifier = keyModifier,
                            fontSize = 17.sp,
                        )
                    }
                }
            }
        }
    }
}

/**
 * キーの幅を [maxKeys] 個ぶんの等分にそろえ、[keyCount] 個のキーを段の中央に置く。
 * [content] には、各キーに付ける Modifier(幅)を渡す。
 */
@Composable
private fun CenteredRow(
    keyCount: Int,
    maxKeys: Int,
    modifier: Modifier = Modifier,
    content: @Composable (keyModifier: Modifier) -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth()) {
        val margin = (maxKeys - keyCount) / 2f
        if (margin > 0f) Spacer(modifier = Modifier.weight(margin))
        content(Modifier.weight(1f))
        if (margin > 0f) Spacer(modifier = Modifier.weight(margin))
    }
}

/** 最下段: 記号 / (英数などの入力切り替え) / スペース / (かななどの入力切り替え) / バックスペース / Enter。 */
@Composable
private fun BottomRow(
    controller: KeyboardController,
    hostOs: HostOs,
    layout: KeyboardLayout,
    symbolMode: Boolean,
    onToggleSymbols: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (leftImeKeys, rightImeKeys) = imeKeysAroundSpace(hostOs, layout)
    Row(modifier = modifier) {
        TapKey(
            label = stringResource(if (symbolMode) Res.string.key_letters else Res.string.key_symbols),
            description = stringResource(
                if (symbolMode) Res.string.key_letters_description else Res.string.key_symbols_description,
            ),
            tone = KeyTone.FUNCTION,
            fontSize = 13.sp,
            onTap = onToggleSymbols,
            modifier = Modifier.weight(1.3f),
        )
        leftImeKeys.forEach { ImeKey(it, controller, Modifier.weight(1f)) }
        HoldKey(
            usage = KeyboardUsage.SPACE,
            label = stringResource(Res.string.key_space),
            controller = controller,
            modifier = Modifier.weight(if (leftImeKeys.size + rightImeKeys.size > 2) 2.5f else 3.5f),
            fontSize = 13.sp,
        )
        rightImeKeys.forEach { ImeKey(it, controller, Modifier.weight(1f)) }
        HoldKey(
            usage = KeyboardUsage.BACKSPACE,
            label = "⌫",
            controller = controller,
            modifier = Modifier.weight(1.3f),
            description = stringResource(Res.string.key_backspace_description),
            tone = KeyTone.FUNCTION,
        )
        HoldKey(
            usage = KeyboardUsage.ENTER,
            label = "↵",
            controller = controller,
            modifier = Modifier.weight(1.5f),
            description = stringResource(Res.string.key_enter_description),
            tone = KeyTone.FUNCTION,
            fontSize = 18.sp,
        )
    }
}

/** 入力切り替えのキー(英数・かな・半角/全角など)。 */
@Composable
private fun ImeKey(usage: Int, controller: KeyboardController, modifier: Modifier = Modifier) {
    val (label, description) = imeKeyLabel(usage) ?: return
    HoldKey(
        usage = usage,
        label = stringResource(label),
        controller = controller,
        modifier = modifier,
        description = description?.let { stringResource(it) },
        tone = KeyTone.FUNCTION,
        fontSize = 11.sp,
    )
}

/** 入力切り替えのキーの刻印と読み上げの文言(刻印と同じなら null)。知らないキーは null。 */
private fun imeKeyLabel(usage: Int): Pair<StringResource, StringResource?>? = when (usage) {
    KeyboardUsage.LANG_2 -> Res.string.key_eisu to null
    KeyboardUsage.LANG_1 -> Res.string.key_kana to null
    KeyboardUsage.GRAVE -> Res.string.key_hankaku_zenkaku to Res.string.key_hankaku_zenkaku_description
    KeyboardUsage.INTERNATIONAL_5 -> Res.string.key_muhenkan to null
    KeyboardUsage.INTERNATIONAL_4 -> Res.string.key_henkan to null
    KeyboardUsage.INTERNATIONAL_2 -> Res.string.key_kana to null
    else -> null
}
