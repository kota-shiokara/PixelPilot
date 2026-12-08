package jp.ikanoshiokara.pixelpilot.domain.input

import jp.ikanoshiokara.pixelpilot.model.input.InputEvent
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** ASCII 全文字(0x00〜0x7F)の変換表を、US / JIS それぞれ明示した期待値と突き合わせる(docs/design/v2.0-standard.md 11.)。 */
class KeyboardLayoutTest {
    private val us = KeyboardLayout.of(KeyboardLayoutType.US)
    private val jis = KeyboardLayout.of(KeyboardLayoutType.JIS)

    /** 英字・数字・空白・改行・タブ。US / JIS で共通。 */
    private val common: Map<Char, KeyStroke> = buildMap {
        ('a'..'z').forEachIndexed { i, c ->
            put(c, KeyStroke.plain(0x04 + i))
            put(c.uppercaseChar(), KeyStroke.shifted(0x04 + i))
        }
        "1234567890".forEachIndexed { i, c -> put(c, KeyStroke.plain(0x1E + i)) }
        put(' ', KeyStroke.plain(0x2C))
        put('\n', KeyStroke.plain(0x28))
        put('\t', KeyStroke.plain(0x2B))
    }

    private val usExpected: Map<Char, KeyStroke> = common + mapOf(
        '!' to KeyStroke.shifted(0x1E),
        '@' to KeyStroke.shifted(0x1F),
        '#' to KeyStroke.shifted(0x20),
        '$' to KeyStroke.shifted(0x21),
        '%' to KeyStroke.shifted(0x22),
        '^' to KeyStroke.shifted(0x23),
        '&' to KeyStroke.shifted(0x24),
        '*' to KeyStroke.shifted(0x25),
        '(' to KeyStroke.shifted(0x26),
        ')' to KeyStroke.shifted(0x27),
        '-' to KeyStroke.plain(0x2D),
        '_' to KeyStroke.shifted(0x2D),
        '=' to KeyStroke.plain(0x2E),
        '+' to KeyStroke.shifted(0x2E),
        '[' to KeyStroke.plain(0x2F),
        '{' to KeyStroke.shifted(0x2F),
        ']' to KeyStroke.plain(0x30),
        '}' to KeyStroke.shifted(0x30),
        '\\' to KeyStroke.plain(0x31),
        '|' to KeyStroke.shifted(0x31),
        ';' to KeyStroke.plain(0x33),
        ':' to KeyStroke.shifted(0x33),
        '\'' to KeyStroke.plain(0x34),
        '"' to KeyStroke.shifted(0x34),
        '`' to KeyStroke.plain(0x35),
        '~' to KeyStroke.shifted(0x35),
        ',' to KeyStroke.plain(0x36),
        '<' to KeyStroke.shifted(0x36),
        '.' to KeyStroke.plain(0x37),
        '>' to KeyStroke.shifted(0x37),
        '/' to KeyStroke.plain(0x38),
        '?' to KeyStroke.shifted(0x38),
    )

    private val jisExpected: Map<Char, KeyStroke> = common + mapOf(
        '!' to KeyStroke.shifted(0x1E),
        '"' to KeyStroke.shifted(0x1F),
        '#' to KeyStroke.shifted(0x20),
        '$' to KeyStroke.shifted(0x21),
        '%' to KeyStroke.shifted(0x22),
        '&' to KeyStroke.shifted(0x23),
        '\'' to KeyStroke.shifted(0x24),
        '(' to KeyStroke.shifted(0x25),
        ')' to KeyStroke.shifted(0x26),
        '-' to KeyStroke.plain(0x2D),
        '=' to KeyStroke.shifted(0x2D),
        '^' to KeyStroke.plain(0x2E),
        '~' to KeyStroke.shifted(0x2E),
        '|' to KeyStroke.shifted(0x89), // ¥ キー(International3)
        '@' to KeyStroke.plain(0x2F),
        '`' to KeyStroke.shifted(0x2F),
        '[' to KeyStroke.plain(0x30),
        '{' to KeyStroke.shifted(0x30),
        ';' to KeyStroke.plain(0x33),
        '+' to KeyStroke.shifted(0x33),
        ':' to KeyStroke.plain(0x34),
        '*' to KeyStroke.shifted(0x34),
        ']' to KeyStroke.plain(0x32),
        '}' to KeyStroke.shifted(0x32),
        ',' to KeyStroke.plain(0x36),
        '<' to KeyStroke.shifted(0x36),
        '.' to KeyStroke.plain(0x37),
        '>' to KeyStroke.shifted(0x37),
        '/' to KeyStroke.plain(0x38),
        '?' to KeyStroke.shifted(0x38),
        '\\' to KeyStroke.plain(0x87), // ろ キー(International1)
        '_' to KeyStroke.shifted(0x87),
    )

    private val printable = (0x20..0x7E).map { it.toChar() }

    @Test
    fun expectedTablesCoverAllPrintableAscii() {
        // 期待値の表そのものに漏れが無いことを確かめる。印字可能 95 文字 + 改行・タブ。
        assertEquals(printable.toSet() + setOf('\n', '\t'), usExpected.keys)
        assertEquals(printable.toSet() + setOf('\n', '\t'), jisExpected.keys)
    }

    @Test
    fun usConvertsAllAscii() = assertTable(us, usExpected)

    @Test
    fun jisConvertsAllAscii() = assertTable(jis, jisExpected)

    private fun assertTable(layout: KeyboardLayout, expected: Map<Char, KeyStroke>) {
        (0x00..0x7F).map { it.toChar() }.forEach { c ->
            assertEquals(expected[c], layout.strokeOf(c), "${layout.type} 0x${c.code.toString(16)} '$c'")
        }
    }

    @Test
    fun nonAsciiIsNotTypable() {
        listOf('¥', 'あ', 'é', '\r', '\u007F').forEach { c ->
            assertNull(us.strokeOf(c), "US '$c'")
            assertNull(jis.strokeOf(c), "JIS '$c'")
        }
    }

    @Test
    fun ofReturnsLayoutOfType() {
        assertEquals(KeyboardLayoutType.US, us.type)
        assertEquals(KeyboardLayoutType.JIS, jis.type)
    }

    @Test
    fun imeKeysOfJis() {
        assertEquals(listOf(0x35, 0x8B, 0x8A, 0x88), jis.imeKeys)
        assertEquals(emptyList<Int>(), us.imeKeys)
    }

    @Test
    fun strokeToInputEventsWrapsKeyWithModifiers() {
        assertEquals(
            listOf(
                InputEvent.Key(KeyboardUsage.LEFT_SHIFT, pressed = true),
                InputEvent.Key(KeyboardUsage.DIGIT_2, pressed = true),
                InputEvent.Key(KeyboardUsage.DIGIT_2, pressed = false),
                InputEvent.Key(KeyboardUsage.LEFT_SHIFT, pressed = false),
            ),
            us.strokeOf('@')!!.toInputEvents(),
        )
        assertEquals(
            listOf(
                InputEvent.Key(KeyboardUsage.LEFT_BRACKET, pressed = true),
                InputEvent.Key(KeyboardUsage.LEFT_BRACKET, pressed = false),
            ),
            jis.strokeOf('@')!!.toInputEvents(),
        )
    }

    @Test
    fun keyStrokeRejectsModifierAsUsage() {
        assertFailsWith<IllegalArgumentException> { KeyStroke(KeyboardUsage.LEFT_SHIFT) }
        assertFailsWith<IllegalArgumentException> { KeyStroke(KeyboardUsage.A, setOf(KeyboardUsage.B)) }
    }
}
