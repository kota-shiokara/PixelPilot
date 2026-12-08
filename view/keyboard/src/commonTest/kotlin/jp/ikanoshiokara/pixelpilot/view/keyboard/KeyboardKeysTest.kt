package jp.ikanoshiokara.pixelpilot.view.keyboard

import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardLayout
import jp.ikanoshiokara.pixelpilot.domain.input.ModifierKey
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** キーボード画面の面の構成とキーの刻印(docs/design/v2.0-standard.md 5.2)。 */
class KeyboardKeysTest {
    private val us = KeyboardLayout.of(KeyboardLayoutType.US)
    private val jis = KeyboardLayout.of(KeyboardLayoutType.JIS)

    /** すべてのホストの OS と配列の組み合わせ。 */
    private val combinations = HostOs.entries.flatMap { os -> listOf(us, jis).map { os to it } }

    private fun rows(page: KeyboardPage, hostOs: HostOs = HostOs.WINDOWS, layout: KeyboardLayout = us) =
        keyboardRows(page, hostOs, layout)

    private fun List<KeyCell>.keys(): List<KeySpec> = map { it.key }

    private fun chars(s: String): List<KeySpec> = s.map { KeySpec.Character(it) }

    /** 文字の面は英字だけの QWERTY 3 段。Shift は 3 段目の左端、バックスペースは 3 段目の右端。 */
    @Test
    fun lettersPageIsQwertyWithShiftAndBackspaceOnThirdRow() {
        val rows = rows(KeyboardPage.LETTERS)
        assertEquals(CHARACTER_ROW_COUNT + 1, rows.size)
        assertEquals(chars("qwertyuiop"), rows[0].keys())
        assertEquals(chars("asdfghjkl"), rows[1].keys())
        assertEquals(listOf(KeySpec.Shift) + chars("zxcvbnm") + KeySpec.Backspace, rows[2].keys())
    }

    /** キーの並びはホストの配列によらず共通(最下段の入力切り替えのキーを除く)。 */
    @Test
    fun rowsDoNotDependOnLayoutExceptImeKeys() {
        KeyboardPage.entries.forEach { page ->
            HostOs.entries.forEach { os ->
                val usRows = rows(page, os, us)
                val jisRows = rows(page, os, jis)
                assertEquals(usRows.dropLast(1), jisRows.dropLast(1), "$page $os")
            }
        }
        // macOS は配列によらず英数 / かなを置くので、最下段も同じ
        assertEquals(rows(KeyboardPage.LETTERS, HostOs.MACOS, us), rows(KeyboardPage.LETTERS, HostOs.MACOS, jis))
    }

    /** バックスペースは 3 段目の右端(Enter の真上)、Enter は最下段の右端。どの面・どの組み合わせでも同じ。 */
    @Test
    fun backspaceIsAboveEnterOnEveryPage() {
        combinations.forEach { (os, layout) ->
            KeyboardPage.entries.forEach { page ->
                val rows = rows(page, os, layout)
                assertEquals(KeySpec.Backspace, rows[2].last().key, "$page $os ${layout.type}")
                assertEquals(KeySpec.Enter, rows.last().last().key, "$page $os ${layout.type}")
                // 3 段目は端から端まで埋まっていて、右端がそろう
                assertEquals(ROW_UNITS, rows[2].sumOf { it.width.toDouble() }.toFloat(), 0.001f)
                assertEquals(rows[2].last().width, rows.last().last().width)
            }
        }
    }

    /** どの段も 1 段の幅に収まり、最下段はちょうど 1 段の幅になる。 */
    @Test
    fun rowsFitInRowWidth() {
        combinations.forEach { (os, layout) ->
            KeyboardPage.entries.forEach { page ->
                val rows = rows(page, os, layout)
                rows.forEach { row ->
                    assertTrue(row.all { it.width > 0f }, "$page $os ${layout.type}")
                    assertTrue(row.sumOf { it.width.toDouble() } <= ROW_UNITS + 0.001, "$page $os ${layout.type}")
                }
                assertEquals(ROW_UNITS, rows.last().sumOf { it.width.toDouble() }.toFloat(), 0.001f)
                // スペースは文字キー 3 つぶん以上
                val space = rows.last().single { it.key == KeySpec.Space }
                assertTrue(space.width >= 3f, "$page $os ${layout.type}")
            }
        }
    }

    /** 面の切り替え: 文字 →(?123)→ 数字・記号 →(=\<)→ 記号の 2 ページ目 →(?123)→ 数字・記号 →(ABC)→ 文字。 */
    @Test
    fun pageSwitchKeys() {
        fun switches(page: KeyboardPage) = rows(page).flatten().map { it.key }.filterIsInstance<KeySpec.PageSwitch>()
        assertEquals(listOf(KeySpec.PageSwitch(KeyboardPage.SYMBOLS)), switches(KeyboardPage.LETTERS))
        assertEquals(
            listOf(KeySpec.PageSwitch(KeyboardPage.MORE_SYMBOLS), KeySpec.PageSwitch(KeyboardPage.LETTERS)),
            switches(KeyboardPage.SYMBOLS),
        )
        assertEquals(
            listOf(KeySpec.PageSwitch(KeyboardPage.SYMBOLS), KeySpec.PageSwitch(KeyboardPage.LETTERS)),
            switches(KeyboardPage.MORE_SYMBOLS),
        )
        assertEquals("?123", pageSwitchLabel(KeyboardPage.SYMBOLS))
        assertEquals("=\\<", pageSwitchLabel(KeyboardPage.MORE_SYMBOLS))
        assertEquals("ABC", pageSwitchLabel(KeyboardPage.LETTERS))
        // 面の切り替えは左端に置く
        assertEquals(KeySpec.PageSwitch(KeyboardPage.SYMBOLS), rows(KeyboardPage.LETTERS).last().first().key)
        assertEquals(KeySpec.PageSwitch(KeyboardPage.MORE_SYMBOLS), rows(KeyboardPage.SYMBOLS)[2].first().key)
    }

    /** 印字可能な ASCII(空白と英大文字を除く)は、どの組み合わせでもどれかの面から入力でき、ホストの配列で打てる。 */
    @Test
    fun everyPrintableAsciiIsReachable() {
        val expected = (0x21..0x7E).map { it.toChar() }.filter { !it.isUpperCase() }.toSet()
        combinations.forEach { (os, layout) ->
            val typed = KeyboardPage.entries
                .flatMap { rows(it, os, layout).flatten() }
                .mapNotNull { (it.key as? KeySpec.Character)?.char }
            assertEquals(expected, typed.toSet(), "$os ${layout.type}")
            typed.forEach { c -> assertNotNull(layout.strokeOf(c), "${layout.type} '$c'") }
        }
    }

    /** 記号の面では同じ文字を 2 回置かない(数字の段を除く)。 */
    @Test
    fun symbolsAreNotDuplicatedAcrossSymbolPages() {
        val symbols = listOf(KeyboardPage.SYMBOLS, KeyboardPage.MORE_SYMBOLS)
            .flatMap { page -> rows(page).drop(1).dropLast(1).flatten() }
            .mapNotNull { (it.key as? KeySpec.Character)?.char }
        assertEquals(symbols.distinct(), symbols)
    }

    /** 英字の面の最下段: macOS は英数 / かなと「,」「.」。 */
    @Test
    fun macOsLettersBottomRow() {
        assertEquals(
            listOf(
                KeySpec.PageSwitch(KeyboardPage.SYMBOLS),
                KeySpec.Ime(KeyboardUsage.LANG_2),
                KeySpec.Character(','),
                KeySpec.Space,
                KeySpec.Character('.'),
                KeySpec.Ime(KeyboardUsage.LANG_1),
                KeySpec.Enter,
            ),
            rows(KeyboardPage.LETTERS, HostOs.MACOS, jis).last().keys(),
        )
    }

    /** 英字の面の最下段: US 配列の Windows は入力切り替えのキーが無く、「,」「.」とスペースを広く取る。 */
    @Test
    fun usWindowsLettersBottomRow() {
        val row = rows(KeyboardPage.LETTERS, HostOs.WINDOWS, us).last()
        assertEquals(
            listOf(
                KeySpec.PageSwitch(KeyboardPage.SYMBOLS),
                KeySpec.Character(','),
                KeySpec.Space,
                KeySpec.Character('.'),
                KeySpec.Enter,
            ),
            row.keys(),
        )
        assertEquals(5f, row.single { it.key == KeySpec.Space }.width, 0.001f)
    }

    /** 英字の面の最下段: JIS 配列の Windows は半角/全角とかなを置き、「,」「.」も残す(無変換・変換は置かない)。 */
    @Test
    fun jisWindowsLettersBottomRow() {
        HostOs.entries.filter { it != HostOs.MACOS }.forEach { os ->
            assertEquals(
                listOf(
                    KeySpec.PageSwitch(KeyboardPage.SYMBOLS),
                    KeySpec.Ime(KeyboardUsage.GRAVE),
                    KeySpec.Character(','),
                    KeySpec.Space,
                    KeySpec.Character('.'),
                    KeySpec.Ime(KeyboardUsage.INTERNATIONAL_2),
                    KeySpec.Enter,
                ),
                rows(KeyboardPage.LETTERS, os, jis).last().keys(),
                "$os",
            )
        }
    }

    /** 英字の面の最下段には、どの組み合わせでも「,」「.」を置く。 */
    @Test
    fun lettersBottomRowAlwaysHasCommaAndPeriod() {
        combinations.forEach { (os, layout) ->
            val keys = rows(KeyboardPage.LETTERS, os, layout).last().keys()
            assertTrue(KeySpec.Character(',') in keys, "$os ${layout.type}")
            assertTrue(KeySpec.Character('.') in keys, "$os ${layout.type}")
        }
    }

    /** 数字・記号の面の最下段は入力切り替えのキーを置かず、どの組み合わせでも ABC / , / スペース / . / Enter。 */
    @Test
    fun symbolsBottomRowIsCommon() {
        val expected = listOf(
            KeySpec.PageSwitch(KeyboardPage.LETTERS),
            KeySpec.Character(','),
            KeySpec.Space,
            KeySpec.Character('.'),
            KeySpec.Enter,
        )
        combinations.forEach { (os, layout) ->
            assertEquals(expected, rows(KeyboardPage.SYMBOLS, os, layout).last().keys(), "$os ${layout.type}")
            assertEquals(expected, rows(KeyboardPage.MORE_SYMBOLS, os, layout).last().keys(), "$os ${layout.type}")
        }
    }

    /** macOS では配列によらず、スペースの左に英数(LANG2)、右にかな(LANG1)を置く。 */
    @Test
    fun macOsPutsEisuAndKanaAroundSpace() {
        val expected = listOf(KeyboardUsage.LANG_2) to listOf(KeyboardUsage.LANG_1)
        assertEquals(expected, imeKeysAroundSpace(HostOs.MACOS, us))
        assertEquals(expected, imeKeysAroundSpace(HostOs.MACOS, jis))
    }

    /** macOS 以外では配列の入力切り替えのキーのうち、半角/全角を左、かなを右に置く。US 配列には無い。 */
    @Test
    fun otherOsPutsLayoutImeKeysAroundSpace() {
        assertEquals(
            listOf(KeyboardUsage.GRAVE) to listOf(KeyboardUsage.INTERNATIONAL_2),
            imeKeysAroundSpace(HostOs.WINDOWS, jis),
        )
        assertEquals(
            listOf(KeyboardUsage.GRAVE) to listOf(KeyboardUsage.INTERNATIONAL_2),
            imeKeysAroundSpace(HostOs.OTHER, jis),
        )
        assertEquals(emptyList<Int>() to emptyList(), imeKeysAroundSpace(HostOs.WINDOWS, us))
        assertEquals(emptyList<Int>() to emptyList(), imeKeysAroundSpace(HostOs.OTHER, us))
    }

    /** 英字は Shift と Caps Lock のどちらか一方がオンなら大文字。 */
    @Test
    fun letterLabelFollowsShiftAndCapsLock() {
        assertEquals("a", letterLabel('a', shift = false, capsLock = false))
        assertEquals("A", letterLabel('a', shift = true, capsLock = false))
        assertEquals("A", letterLabel('a', shift = false, capsLock = true))
        assertEquals("a", letterLabel('a', shift = true, capsLock = true))
    }

    /** 英字だけを押下・解放を分けて送るキーにする。英字はどの配列でも修飾キーなしの 1 キー。 */
    @Test
    fun onlyLettersAreHoldKeys() {
        assertTrue(isLetterKey('a'))
        assertTrue(isLetterKey('z'))
        assertFalse(isLetterKey('1'))
        assertFalse(isLetterKey('@'))
        assertFalse(isLetterKey('A'))
        ('a'..'z').forEach { c ->
            assertEquals(emptySet(), us.strokeOf(c)!!.modifiers)
            assertEquals(us.strokeOf(c), jis.strokeOf(c))
        }
    }

    /** 続けて 2 回タップするとダブルタップ。間が空いたタップや、ダブルタップの直後のタップは 1 回目として扱う。 */
    @Test
    fun doubleTapDetector() {
        val detector = DoubleTapDetector(timeoutMillis = 300)
        assertFalse(detector.onTap(1_000))
        assertTrue(detector.onTap(1_200))
        // ダブルタップの直後のタップは 1 回目
        assertFalse(detector.onTap(1_300))
        // 間が空くと 1 回目からやり直し
        assertFalse(detector.onTap(1_700))
        assertTrue(detector.onTap(2_000))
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
