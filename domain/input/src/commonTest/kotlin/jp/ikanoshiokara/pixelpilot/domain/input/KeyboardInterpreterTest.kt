package jp.ikanoshiokara.pixelpilot.domain.input

import jp.ikanoshiokara.pixelpilot.model.input.InputEvent
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 修飾キーのトグルと、押下・解放の順序(docs/design/v2.0-standard.md 5.2)。 */
class KeyboardInterpreterTest {
    private val interpreter = KeyboardInterpreter()

    private val ctrl = KeyboardUsage.LEFT_CONTROL
    private val shift = KeyboardUsage.LEFT_SHIFT
    private val alt = KeyboardUsage.LEFT_ALT
    private val gui = KeyboardUsage.LEFT_GUI
    private val a = KeyboardUsage.A
    private val b = KeyboardUsage.B
    private val c = KeyboardUsage.C

    private fun down(usage: Int) = InputEvent.Key(usage, pressed = true)
    private fun up(usage: Int) = InputEvent.Key(usage, pressed = false)

    /** 修飾キーなしでは押下と解放をそのまま送る。 */
    @Test
    fun keyWithoutModifiersSendsPressAndRelease() {
        assertEquals(listOf(down(a)), interpreter.press(a))
        assertEquals(listOf(up(a)), interpreter.release(a))
    }

    /** 修飾キーは press では受け付けない(トグルで扱う)。 */
    @Test
    fun pressRejectsModifierUsage() {
        assertFailsWith<IllegalArgumentException> { interpreter.press(shift) }
    }

    /** タップした修飾キーは次のキーの前に押し後に離す。 */
    @Test
    fun latchedModifierWrapsNextKeyOnly() {
        assertEquals(emptyList(), interpreter.tapModifier(ModifierKey.CONTROL))
        assertEquals(ModifierState.LATCHED, interpreter.stateOf(ModifierKey.CONTROL))

        assertEquals(listOf(down(ctrl), down(c)), interpreter.press(c))
        // 次のキーを押した時点で OFF に戻る(表示を戻すため)
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.CONTROL))
        assertEquals(listOf(up(c), up(ctrl)), interpreter.release(c))

        // その次のキーには効かない
        assertEquals(listOf(down(c)), interpreter.press(c))
        assertEquals(listOf(up(c)), interpreter.release(c))
    }

    /** 複数の修飾キーは押した順に押し逆順に離す。 */
    @Test
    fun multipleLatchedModifiersReleaseInReverseOrder() {
        interpreter.tapModifier(ModifierKey.CONTROL)
        interpreter.tapModifier(ModifierKey.SHIFT)

        assertEquals(listOf(down(ctrl), down(shift), down(a)), interpreter.press(a))
        assertEquals(listOf(up(a), up(shift), up(ctrl)), interpreter.release(a))
    }

    /** もう一度タップすると何も送らずにオフに戻る。 */
    @Test
    fun tappingLatchedModifierAgainTurnsItOff() {
        interpreter.tapModifier(ModifierKey.ALT)
        assertEquals(emptyList(), interpreter.tapModifier(ModifierKey.ALT))
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.ALT))
        assertEquals(listOf(down(a)), interpreter.press(a))
    }

    /** 長押しで固定すると解くまでホストに押したままにする。 */
    @Test
    fun lockedModifierStaysHeldUntilUnlocked() {
        assertEquals(listOf(down(alt)), interpreter.longPressModifier(ModifierKey.ALT))
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.ALT))

        // Alt を押したまま Tab を繰り返す
        repeat(2) {
            assertEquals(listOf(down(KeyboardUsage.TAB)), interpreter.press(KeyboardUsage.TAB))
            assertEquals(listOf(up(KeyboardUsage.TAB)), interpreter.release(KeyboardUsage.TAB))
        }
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.ALT))

        assertEquals(listOf(up(alt)), interpreter.tapModifier(ModifierKey.ALT))
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.ALT))
    }

    /** 固定中に長押しすると固定を解く。 */
    @Test
    fun longPressOnLockedModifierUnlocksIt() {
        interpreter.longPressModifier(ModifierKey.GUI)
        assertEquals(listOf(up(gui)), interpreter.longPressModifier(ModifierKey.GUI))
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.GUI))
    }

    /** 固定してほかのキーを押さずに解くと修飾キーだけを押して離す。 */
    @Test
    fun lockAndUnlockWithoutKeySendsModifierAlone() {
        val events = interpreter.longPressModifier(ModifierKey.GUI) + interpreter.tapModifier(ModifierKey.GUI)
        assertEquals(listOf(down(gui), up(gui)), events)
    }

    /** タップ中の修飾キーを長押しすると固定になる。 */
    @Test
    fun longPressOnLatchedModifierLocksIt() {
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(listOf(down(shift)), interpreter.longPressModifier(ModifierKey.SHIFT))
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.SHIFT))
        assertEquals(listOf(down(a)), interpreter.press(a))
        assertEquals(listOf(up(a)), interpreter.release(a))
    }

    /** 固定とタップを組み合わせるとタップした修飾キーだけを次のキーの前後で押し離す。 */
    @Test
    fun latchedModifierWithLockedModifierWrapsOnlyLatched() {
        interpreter.longPressModifier(ModifierKey.CONTROL)
        interpreter.tapModifier(ModifierKey.SHIFT)

        assertEquals(listOf(down(shift), down(a)), interpreter.press(a))
        assertEquals(listOf(up(a), up(shift)), interpreter.release(a))
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.CONTROL))
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.SHIFT))
    }

    /** 押下中に修飾キーをタップしても押下中のキーには効かない。 */
    @Test
    fun latchingWhileKeyHeldDoesNotAffectHeldKey() {
        interpreter.press(a)
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(listOf(up(a)), interpreter.release(a))
        assertEquals(ModifierState.LATCHED, interpreter.stateOf(ModifierKey.SHIFT))
    }

    /** 複数の指で押したときは修飾キーが要らなくなってから離す。 */
    @Test
    fun sharedModifierIsReleasedAfterLastKey() {
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(listOf(down(shift), down(a)), interpreter.press(a))
        // もう一度タップして、2 本目の指のキーにも Shift を効かせる(既に押しているので押し直さない)
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(listOf(down(b)), interpreter.press(b))

        assertEquals(listOf(up(a)), interpreter.release(a))
        assertEquals(listOf(up(b), up(shift)), interpreter.release(b))
    }

    /** タップした修飾キーは同時に押した次のキーだけに効く。 */
    @Test
    fun latchedModifierAppliesOnlyToFirstOfSimultaneousKeys() {
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(listOf(down(shift), down(a)), interpreter.press(a))
        assertEquals(listOf(down(b)), interpreter.press(b))
        assertEquals(listOf(up(a), up(shift)), interpreter.release(a))
        assertEquals(listOf(up(b)), interpreter.release(b))
    }

    /** 押下中のキーをもう一度押しても何も送らない。 */
    @Test
    fun duplicatePressAndReleaseAreIgnored() {
        interpreter.press(a)
        assertEquals(emptyList(), interpreter.press(a))
        assertEquals(listOf(up(a)), interpreter.release(a))
        assertEquals(emptyList(), interpreter.release(a))
    }

    /** 記号は配列の修飾キーとタップした修飾キーを付けて1回で打つ。 */
    @Test
    fun typeAddsStrokeAndLatchedModifiers() {
        // US 配列の @ は Shift + 2
        val at = KeyboardLayout.of(KeyboardLayoutType.US).strokeOf('@')!!
        assertEquals(
            listOf(down(shift), down(KeyboardUsage.DIGIT_2), up(KeyboardUsage.DIGIT_2), up(shift)),
            interpreter.type(at),
        )

        interpreter.tapModifier(ModifierKey.CONTROL)
        assertEquals(
            listOf(down(shift), down(ctrl), down(KeyboardUsage.DIGIT_2), up(KeyboardUsage.DIGIT_2), up(ctrl), up(shift)),
            interpreter.type(at),
        )
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.CONTROL))
    }

    /** 記号を打つときホストに押したままの修飾キーは押し直さず離さない。 */
    @Test
    fun typeDoesNotTouchHeldModifiers() {
        interpreter.longPressModifier(ModifierKey.SHIFT)
        assertEquals(
            listOf(down(KeyboardUsage.DIGIT_2), up(KeyboardUsage.DIGIT_2)),
            interpreter.type(KeyStroke.shifted(KeyboardUsage.DIGIT_2)),
        )
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.SHIFT))
    }

    /** 文字は Shift の状態によらず、その文字のとおりに打つ。次のキーまでの Shift は使わずにオフに戻す。 */
    @Test
    fun typeIgnoresLatchedShift() {
        val one = KeyStroke.plain(KeyboardUsage.DIGIT_1)
        interpreter.tapModifier(ModifierKey.SHIFT)
        interpreter.tapModifier(ModifierKey.CONTROL)
        assertEquals(
            listOf(down(ctrl), down(KeyboardUsage.DIGIT_1), up(KeyboardUsage.DIGIT_1), up(ctrl)),
            interpreter.type(one),
        )
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.SHIFT))
        assertEquals(ModifierState.OFF, interpreter.stateOf(ModifierKey.CONTROL))

        // Shift を使う文字は、次のキーまでの Shift があってもなくても Shift を 1 回だけ押す
        interpreter.tapModifier(ModifierKey.SHIFT)
        assertEquals(
            listOf(down(shift), down(KeyboardUsage.DIGIT_2), up(KeyboardUsage.DIGIT_2), up(shift)),
            interpreter.type(KeyStroke.shifted(KeyboardUsage.DIGIT_2)),
        )
    }

    /** Shift を固定していても、Shift を使わない文字は打つ間だけ Shift を離して押し直す。 */
    @Test
    fun typeReleasesLockedShiftForUnshiftedCharacter() {
        interpreter.longPressModifier(ModifierKey.SHIFT)
        assertEquals(
            listOf(up(shift), down(KeyboardUsage.DIGIT_1), up(KeyboardUsage.DIGIT_1), down(shift)),
            interpreter.type(KeyStroke.plain(KeyboardUsage.DIGIT_1)),
        )
        assertEquals(ModifierState.LOCKED, interpreter.stateOf(ModifierKey.SHIFT))
        // 固定を解くと Shift を離す(押し直した Shift が残らない)
        assertEquals(listOf(up(shift)), interpreter.tapModifier(ModifierKey.SHIFT))
    }

    /** 取り消すと押しているキーと修飾キーをすべて離してオフに戻す。 */
    @Test
    fun cancelReleasesEverythingAndResets() {
        interpreter.longPressModifier(ModifierKey.CONTROL)
        interpreter.tapModifier(ModifierKey.SHIFT)
        interpreter.press(a)
        interpreter.tapModifier(ModifierKey.ALT)

        assertEquals(listOf(up(a), up(shift), up(ctrl)), interpreter.cancel())
        assertTrue(interpreter.modifiers.values.all { it == ModifierState.OFF })
        assertEquals(emptyList(), interpreter.release(a))
        assertEquals(emptyList(), interpreter.cancel())
    }
}
