package jp.ikanoshiokara.pixelpilot.view.keyboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierKey
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierState
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.Res
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_caps_lock_off
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_caps_lock_on
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_down_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_left_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_right_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.key_up_description
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.modifier_latched
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.modifier_locked
import jp.ikanoshiokara.pixelpilot.view.keyboard.resources.modifier_off
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/** 特殊キー・修飾キーの 1 段の高さ。 */
private val ROW_HEIGHT = 40.dp

/** ファンクションキー(F1〜F12)。 */
private val FUNCTION_KEYS: List<Pair<Int, String>> = (0 until 12).map { KeyboardUsage.F1 + it to "F${it + 1}" }

/** 編集・移動のキー(Esc の段)。Caps Lock は LED を出すため別に置く。 */
private val EDIT_KEYS_BEFORE_CAPS: List<Pair<Int, String>> = listOf(
    KeyboardUsage.ESCAPE to "Esc",
    KeyboardUsage.TAB to "Tab",
)
private val EDIT_KEYS_AFTER_CAPS: List<Pair<Int, String>> = listOf(
    KeyboardUsage.HOME to "Home",
    KeyboardUsage.END to "End",
    KeyboardUsage.PAGE_UP to "PgUp",
    KeyboardUsage.PAGE_DOWN to "PgDn",
    KeyboardUsage.DELETE to "Del",
)

/**
 * 特殊キー・修飾キーの列(docs/design/v2.0-standard.md 5.2)。上から次の 3 段。
 *
 * 1. F1〜F12
 * 2. Esc・Tab・Caps Lock(ホストの LED を表示)・Home・End・PageUp・PageDown・Delete
 * 3. 修飾キー(Ctrl / Shift / Alt / Win。macOS では ⌃ ⇧ ⌥ ⌘)と矢印キー
 *
 * 文字キーと分けた部品にしてあり、v2.x の IME 入力(#53)で IME の上にも出せる。
 * 文字キーと同じ [controller] を渡すと、ここでオンにした修飾キーが文字キーにも効く。
 *
 * @param hostOs 修飾キーのラベルを決める。
 */
@Composable
fun SpecialKeyRows(controller: KeyboardController, hostOs: HostOs, modifier: Modifier = Modifier) {
    val leds by controller.keyboardLeds.collectAsState()
    Column(modifier = modifier) {
        KeyRow {
            FUNCTION_KEYS.forEach { (usage, label) ->
                HoldKey(usage, label, controller, Modifier.weight(1f), tone = KeyTone.FUNCTION, fontSize = 11.sp)
            }
        }
        KeyRow {
            EDIT_KEYS_BEFORE_CAPS.forEach { (usage, label) ->
                HoldKey(usage, label, controller, Modifier.weight(1f), tone = KeyTone.FUNCTION, fontSize = 12.sp)
            }
            HoldKey(
                usage = KeyboardUsage.CAPS_LOCK,
                label = "Caps",
                controller = controller,
                modifier = Modifier.weight(1f),
                state = stringResource(if (leds.capsLock) Res.string.key_caps_lock_on else Res.string.key_caps_lock_off),
                tone = KeyTone.FUNCTION,
                led = leds.capsLock,
                fontSize = 12.sp,
            )
            EDIT_KEYS_AFTER_CAPS.forEach { (usage, label) ->
                HoldKey(usage, label, controller, Modifier.weight(1f), tone = KeyTone.FUNCTION, fontSize = 12.sp)
            }
        }
        KeyRow {
            ModifierKey.entries.forEach { key ->
                ModifierToggleKey(key, hostOs, controller, Modifier.weight(1f))
            }
            listOf(
                Triple(KeyboardUsage.LEFT_ARROW, "←", Res.string.key_left_description),
                Triple(KeyboardUsage.UP_ARROW, "↑", Res.string.key_up_description),
                Triple(KeyboardUsage.DOWN_ARROW, "↓", Res.string.key_down_description),
                Triple(KeyboardUsage.RIGHT_ARROW, "→", Res.string.key_right_description),
            ).forEach { (usage, label, description) ->
                HoldKey(
                    usage = usage,
                    label = label,
                    controller = controller,
                    modifier = Modifier.weight(1f),
                    description = stringResource(description),
                    tone = KeyTone.FUNCTION,
                )
            }
        }
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT), content = content)
}

/**
 * トグル式の修飾キー。タップで次のキーまでオン、長押しで固定。
 *
 * @param label 刻印。null ならホストの OS に合わせる([modifierLabel])。
 * @param lockOnDoubleTap 続けて 2 回タップしても固定する(Gboard の Shift と同じ操作。文字の面の ⇧ で使う)。
 */
@Composable
internal fun ModifierToggleKey(
    key: ModifierKey,
    hostOs: HostOs,
    controller: KeyboardController,
    modifier: Modifier,
    label: String? = null,
    lockOnDoubleTap: Boolean = false,
    fontSize: TextUnit = if (hostOs == HostOs.MACOS) 16.sp else 12.sp,
) {
    val haptic = LocalHapticFeedback.current
    val state = controller.modifiers[key] ?: ModifierState.OFF
    val (osLabel, description) = modifierLabel(key, hostOs)
    val doubleTap = remember { DoubleTapDetector() }
    val clock = remember { TimeSource.Monotonic.markNow() }
    val lock = {
        // 固定・固定の解除は見落としやすいので、振動で知らせる
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        controller.longPressModifier(key)
    }
    TapKey(
        label = label ?: osLabel,
        description = description,
        state = stringResource(
            when (state) {
                ModifierState.OFF -> Res.string.modifier_off
                ModifierState.LATCHED -> Res.string.modifier_latched
                ModifierState.LOCKED -> Res.string.modifier_locked
            },
        ),
        tone = when (state) {
            ModifierState.OFF -> KeyTone.FUNCTION
            ModifierState.LATCHED -> KeyTone.LATCHED
            ModifierState.LOCKED -> KeyTone.LOCKED
        },
        fontSize = fontSize,
        onTap = {
            // 1 回目のタップで「次のキーまで」になっているので、2 回目のタップで固定にする
            val isDoubleTap = lockOnDoubleTap && doubleTap.onTap(clock.elapsedNow().inWholeMilliseconds)
            if (isDoubleTap && controller.modifiers[key] == ModifierState.LATCHED) lock() else controller.tapModifier(key)
        },
        onLongPress = lock,
        modifier = modifier,
    )
}

/**
 * 修飾キーの刻印と読み上げの文言。ホストの OS に合わせる。
 * macOS は Mac のキーボードと同じ記号(⌃ ⇧ ⌥ ⌘)にする。その他(Linux など)の GUI キーは Super と呼ぶ。
 */
internal fun modifierLabel(key: ModifierKey, hostOs: HostOs): Pair<String, String> = when (hostOs) {
    HostOs.MACOS -> when (key) {
        ModifierKey.CONTROL -> "⌃" to "control"
        ModifierKey.SHIFT -> "⇧" to "shift"
        ModifierKey.ALT -> "⌥" to "option"
        ModifierKey.GUI -> "⌘" to "command"
    }
    HostOs.WINDOWS, HostOs.OTHER -> when (key) {
        ModifierKey.CONTROL -> "Ctrl" to "Ctrl"
        ModifierKey.SHIFT -> "Shift" to "Shift"
        ModifierKey.ALT -> "Alt" to "Alt"
        ModifierKey.GUI -> (if (hostOs == HostOs.WINDOWS) "Win" else "Super").let { it to it }
    }
}
