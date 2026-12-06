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
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierKey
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
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_muhenkan
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_page_letters_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_page_more_symbols_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_page_symbols_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_space
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** 最下段より上の 1 段の高さの上限。縦に長い画面でキーが間延びしないようにする。 */
private val CHARACTER_ROW_MAX_HEIGHT = 56.dp

/** 最下段の高さ。 */
private val BOTTOM_ROW_HEIGHT = 52.dp

/**
 * キーボード画面(画面デザインの仮案「メイン: キーボード」、docs/design/v2.0-standard.md 5.2)。
 * アプリ内に描いた、Gboard に近いキーボード。キーを押すと [InputTransport] でホストに送る。
 *
 * - 上から、接続状態、特殊キー・修飾キーの列([SpecialKeyRows])、文字の 3 段、最下段
 * - 文字の面(英字の QWERTY)と、数字・記号の面(「?123」「=\<」の 2 ページ)を切り替える([keyboardRows])。
 *   キーは文字を表し、送るときにホストの配列([layoutType])の (Usage, 修飾キー) に変換する。並びは配列によらず共通
 * - 文字の面の ⇧ は特殊キーの列の Shift と同じもの。タップで次のキーまで、ダブルタップか長押しで固定
 * - 英字の刻印は、Shift とホストの Caps Lock の LED に合わせて大文字・小文字を切り替える
 * - 文字の面の最下段のスペースの左右には、macOS なら英数 / かな、それ以外なら配列の入力切り替えのキー
 *   (JIS: 半角/全角・無変換・変換・かな)を置く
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
    var page by remember { mutableStateOf(KeyboardPage.LETTERS) }
    val rows = remember(page, hostOs, layout) { keyboardRows(page, hostOs, layout) }
    val leds by controller.keyboardLeds.collectAsState()

    val keyContent: @Composable (KeyCell, Modifier) -> Unit = { cell, keyModifier ->
        KeyboardKey(
            key = cell.key,
            controller = controller,
            hostOs = hostOs,
            layout = layout,
            capsLock = leds.capsLock,
            onSwitchPage = { page = it },
            modifier = keyModifier,
        )
    }

    Column(modifier = modifier.fillMaxSize().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
        ConnectionStatusBadge(connection, modifier = Modifier.padding(start = 8.dp, end = 8.dp))
        // キーは画面の下に寄せる(親指で届くように)
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            SpecialKeyRows(controller, hostOs, Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = CHARACTER_ROW_MAX_HEIGHT * CHARACTER_ROW_COUNT)
                    .fillMaxWidth(),
            ) {
                rows.take(CHARACTER_ROW_COUNT).forEach { row ->
                    KeyRow(row, Modifier.weight(1f), keyContent)
                }
            }
            KeyRow(rows.last(), Modifier.fillMaxWidth().height(BOTTOM_ROW_HEIGHT), keyContent)
        }
    }
}

/** 1 段のキー。幅は [KeyCell.width] の比で分け、[ROW_UNITS] に満たない段は中央に寄せる。 */
@Composable
private fun KeyRow(
    row: List<KeyCell>,
    modifier: Modifier = Modifier,
    content: @Composable (KeyCell, Modifier) -> Unit,
) {
    Row(modifier = modifier.fillMaxWidth()) {
        val margin = (ROW_UNITS - row.sumOf { it.width.toDouble() }.toFloat()) / 2f
        if (margin > 0.01f) Spacer(modifier = Modifier.weight(margin))
        row.forEach { cell -> content(cell, Modifier.weight(cell.width)) }
        if (margin > 0.01f) Spacer(modifier = Modifier.weight(margin))
    }
}

/** 1 つのキー。[KeySpec] の種類ごとに送り方を決める。 */
@Composable
private fun KeyboardKey(
    key: KeySpec,
    controller: KeyboardController,
    hostOs: HostOs,
    layout: KeyboardLayout,
    capsLock: Boolean,
    onSwitchPage: (KeyboardPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (key) {
        is KeySpec.Character -> CharacterKey(key.char, controller, layout, capsLock, modifier)
        KeySpec.Shift -> ModifierToggleKey(
            key = ModifierKey.SHIFT,
            hostOs = hostOs,
            controller = controller,
            modifier = modifier,
            label = "⇧",
            lockOnDoubleTap = true,
            fontSize = 18.sp,
        )
        KeySpec.Backspace -> HoldKey(
            usage = KeyboardUsage.BACKSPACE,
            label = "⌫",
            controller = controller,
            modifier = modifier,
            description = stringResource(Res.string.key_backspace_description),
            tone = KeyTone.FUNCTION,
            fontSize = 18.sp,
        )
        is KeySpec.PageSwitch -> TapKey(
            label = pageSwitchLabel(key.target),
            description = stringResource(
                when (key.target) {
                    KeyboardPage.LETTERS -> Res.string.key_page_letters_description
                    KeyboardPage.SYMBOLS -> Res.string.key_page_symbols_description
                    KeyboardPage.MORE_SYMBOLS -> Res.string.key_page_more_symbols_description
                },
            ),
            tone = KeyTone.FUNCTION,
            fontSize = 13.sp,
            onTap = { onSwitchPage(key.target) },
            modifier = modifier,
        )
        is KeySpec.Ime -> ImeKey(key.usage, controller, modifier)
        KeySpec.Space -> HoldKey(
            usage = KeyboardUsage.SPACE,
            label = stringResource(Res.string.key_space),
            controller = controller,
            modifier = modifier,
            fontSize = 13.sp,
        )
        KeySpec.Enter -> HoldKey(
            usage = KeyboardUsage.ENTER,
            label = "↵",
            controller = controller,
            modifier = modifier,
            description = stringResource(Res.string.key_enter_description),
            tone = KeyTone.FUNCTION,
            fontSize = 18.sp,
        )
    }
}

/**
 * 文字のキー。ホストの配列([layout])で (Usage, 修飾キー) に変換して送る。
 *
 * - 英字: 押下・解放を分けて送る(押しっぱなしでキーリピートが効く)。Shift・Caps Lock で大文字になり、刻印もそれに合わせる
 * - それ以外(数字・記号): Shift の状態によらず、その文字を 1 回で打つ
 */
@Composable
private fun CharacterKey(
    c: Char,
    controller: KeyboardController,
    layout: KeyboardLayout,
    capsLock: Boolean,
    modifier: Modifier = Modifier,
) {
    val stroke = layout.strokeOf(c) ?: return
    if (isLetterKey(c)) {
        HoldKey(
            usage = stroke.usage,
            label = letterLabel(c, controller.isShiftActive, capsLock),
            controller = controller,
            modifier = modifier,
            fontSize = 18.sp,
        )
    } else {
        TapKey(label = c.toString(), onTap = { controller.type(stroke) }, modifier = modifier, fontSize = 18.sp)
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
