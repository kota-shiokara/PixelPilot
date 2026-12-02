package jp.ikanoshiokara.pixelpilot.view.keyboard

import jp.ikanoshiokara.pixelpilot.domain.input.KeyLabel
import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardLayout
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierKey
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import kotlin.test.Test
import kotlin.test.assertEquals

/** キーボード画面のキーの並びと刻印(docs/design/v2.0-standard.md 5.2)。 */
class KeyboardKeysTest {
    private val us = KeyboardLayout.of(KeyboardLayoutType.US)
    private val jis = KeyboardLayout.of(KeyboardLayoutType.JIS)

    /** macOS では配列によらず、スペースの左に英数(LANG2)、右にかな(LANG1)を置く。 */
    @Test
    fun macOsPutsEisuAndKanaAroundSpace() {
        val expected = listOf(KeyboardUsage.LANG_2) to listOf(KeyboardUsage.LANG_1)
        assertEquals(expected, imeKeysAroundSpace(HostOs.MACOS, us))
        assertEquals(expected, imeKeysAroundSpace(HostOs.MACOS, jis))
    }

    /** macOS 以外では配列の入力切り替えのキーを左右に半分ずつ置く。US 配列には無い。 */
    @Test
    fun otherOsPutsLayoutImeKeysAroundSpace() {
        assertEquals(
            listOf(KeyboardUsage.GRAVE, KeyboardUsage.INTERNATIONAL_5) to
                listOf(KeyboardUsage.INTERNATIONAL_4, KeyboardUsage.INTERNATIONAL_2),
            imeKeysAroundSpace(HostOs.WINDOWS, jis),
        )
        assertEquals(emptyList<Int>() to emptyList(), imeKeysAroundSpace(HostOs.WINDOWS, us))
        assertEquals(emptyList<Int>() to emptyList(), imeKeysAroundSpace(HostOs.OTHER, us))
    }

    /** 記号は配列の並びのまま 4 段に分ける。 */
    @Test
    fun symbolRowsKeepLayoutOrderInFourRows() {
        listOf(us, jis).forEach { layout ->
            val rows = symbolRows(layout)
            assertEquals(SYMBOL_ROW_COUNT, rows.size)
            assertEquals(layout.symbols, rows.flatten())
        }
    }

    /** 英字は Shift と Caps Lock のどちらか一方がオンなら大文字。 */
    @Test
    fun letterLabelFollowsShiftAndCapsLock() {
        val a = KeyLabel("a", "A")
        assertEquals("a" to null, characterKeyLabel(a, shift = false, capsLock = false))
        assertEquals("A" to null, characterKeyLabel(a, shift = true, capsLock = false))
        assertEquals("A" to null, characterKeyLabel(a, shift = false, capsLock = true))
        assertEquals("a" to null, characterKeyLabel(a, shift = true, capsLock = true))
    }

    /** 英字以外は Caps Lock によらず、Shift がオンなら Shift ありの文字。オフなら Shift ありの文字を小さく添える。 */
    @Test
    fun symbolLabelFollowsShiftOnly() {
        val two = KeyLabel("2", "@")
        assertEquals("2" to "@", characterKeyLabel(two, shift = false, capsLock = true))
        assertEquals("@" to null, characterKeyLabel(two, shift = true, capsLock = false))

        // JIS の 0 は Shift ありで何も入力されない
        val zero = jis.labelOf(KeyboardUsage.DIGIT_0)!!
        assertEquals("0" to null, characterKeyLabel(zero, shift = false, capsLock = false))
        assertEquals("0" to null, characterKeyLabel(zero, shift = true, capsLock = false))
    }

    /** 修飾キーのラベルはホストの OS に合わせる。 */
    @Test
    fun modifierLabelFollowsHostOs() {
        assertEquals(
            listOf("Ctrl", "Shift", "Alt", "Win"),
            ModifierKey.entries.map { modifierLabel(it, HostOs.WINDOWS).first },
        )
        assertEquals(
            listOf("⌃", "⇧", "⌥", "⌘"),
            ModifierKey.entries.map { modifierLabel(it, HostOs.MACOS).first },
        )
        assertEquals("Super", modifierLabel(ModifierKey.GUI, HostOs.OTHER).first)
    }
}
