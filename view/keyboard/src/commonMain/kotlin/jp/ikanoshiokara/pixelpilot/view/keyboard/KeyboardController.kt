package jp.ikanoshiokara.pixelpilot.view.keyboard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import jp.ikanoshiokara.pixelpilot.domain.input.KeyStroke
import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardInterpreter
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierKey
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierState
import jp.ikanoshiokara.pixelpilot.domain.transport.InputTransport
import jp.ikanoshiokara.pixelpilot.model.input.InputEvent
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardLeds
import kotlinx.coroutines.flow.StateFlow
import org.koin.compose.koinInject

/**
 * キーボードの部品(特殊キー・修飾キーの列 [SpecialKeyRows]、文字キー)が共有する、キー操作の窓口。
 *
 * 操作を [KeyboardInterpreter] に渡し、できたキーの押下・解放を [InputTransport] で送る。
 * 修飾キーの状態は Compose の状態として持ち、変わると部品が描き直される。
 * v2.x の IME 入力(#53)でも、IME の上に出す [SpecialKeyRows] と IME の文字入力でこれを共有する想定。
 *
 * [rememberKeyboardController] で作る。
 */
@Stable
class KeyboardController internal constructor(private val transport: InputTransport) {
    private val interpreter = KeyboardInterpreter()

    /** 修飾キーごとの状態。 */
    var modifiers: Map<ModifierKey, ModifierState> by mutableStateOf(interpreter.modifiers)
        private set

    /** ホストから通知されたキーボードの LED(Caps Lock の表示に使う)。 */
    val keyboardLeds: StateFlow<KeyboardLeds> get() = transport.keyboardLeds

    /** Shift がオン(次のキーまで、または固定)か。文字キーの刻印の切り替えに使う。 */
    val isShiftActive: Boolean get() = modifiers[ModifierKey.SHIFT] != ModifierState.OFF

    /** 修飾キーをタップした(次のキーまでオン / オフ)。 */
    fun tapModifier(key: ModifierKey) = dispatch(interpreter.tapModifier(key))

    /** 修飾キーを長押しした(固定 / 固定を解く)。 */
    fun longPressModifier(key: ModifierKey) = dispatch(interpreter.longPressModifier(key))

    /** キーに指が触れた。修飾キー以外の Usage。 */
    fun press(usage: Int) = dispatch(interpreter.press(usage))

    /** キーから指が離れた。 */
    fun release(usage: Int) = dispatch(interpreter.release(usage))

    /** 文字(記号)を 1 回打つ。 */
    fun type(stroke: KeyStroke) = dispatch(interpreter.type(stroke))

    /** 押しているキーと修飾キーをすべて離す。 */
    fun cancel() = dispatch(interpreter.cancel())

    private fun dispatch(events: List<InputEvent>) {
        events.forEach(transport::send)
        modifiers = interpreter.modifiers
    }
}

/**
 * [KeyboardController] を作って覚える。画面から外れるときに、押しているキーと修飾キーをすべて離す
 * (タブの切り替えなどでキーが押されたままにならないように)。
 */
@Composable
fun rememberKeyboardController(transport: InputTransport = koinInject()): KeyboardController {
    val controller = remember(transport) { KeyboardController(transport) }
    DisposableEffect(controller) {
        onDispose { controller.cancel() }
    }
    return controller
}
