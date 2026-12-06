package jp.ikanoshiokara.pixelpilot.domain.input

import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType

/**
 * ホストのキーボード配列(docs/design/v2.0-standard.md 5.1)。文字とキー(Usage と修飾キー)を対応づける。
 *
 * HID は物理的なキーの位置を送るため、ホストの配列に合わせて文字をキーに変換する。
 * 例: `@` は US 配列では Shift + `2`(0x1F)、JIS 配列では `@` キー(0x2F)。
 *
 * - アプリ内のキー配列: キーは文字を表し、押したときに [strokeOf] でホスト配列のキー操作に変換する。
 *   キーの並びはホスト配列によらず共通(docs/design/v2.0-standard.md 5.2)。
 * - IME 入力・テキスト送信(v2.x): 同じく [strokeOf] で文字をキー操作に変換する。
 *
 * 実装は [of] で取得する。
 */
interface KeyboardLayout {
    /** 配列の種類。 */
    val type: KeyboardLayoutType

    /**
     * 配列に固有の、入力切り替えのキーの Usage。左から右の順。
     * JIS: 半角/全角(0x35)・無変換(International5, 0x8B)・変換(International4, 0x8A)・かな(International2, 0x88)。US: なし。
     *
     * macOS の英数 / かな(LANG2 0x91 / LANG1 0x90)は配列ではなくホストの OS で決まるため、ここには含めない。
     */
    val imeKeys: List<Int>

    /** 文字を (Usage, 修飾キー) に変換する。配列で入力できない文字は null。改行(`\n`)は Enter、タブ(`\t`)は Tab。 */
    fun strokeOf(c: Char): KeyStroke?

    companion object {
        /** [type] の配列を返す。 */
        fun of(type: KeyboardLayoutType): KeyboardLayout = when (type) {
            KeyboardLayoutType.US -> UsKeyboardLayout
            KeyboardLayoutType.JIS -> JisKeyboardLayout
        }
    }
}

/**
 * 1 つのキーの定義。
 *
 * @property normal Shift なしで入力される文字。[strokeOf] の対象にしない場合は null。
 * @property shifted Shift ありで入力される文字。無い場合は null。
 */
private class KeyDef(
    val usage: Int,
    val normal: Char?,
    val shifted: Char?,
)

/** [KeyDef] の表(物理キーの並び。上の段から、各段を左から右へ)から [KeyboardLayout] を作る。 */
private abstract class TableKeyboardLayout(
    override val type: KeyboardLayoutType,
    rows: List<List<KeyDef>>,
    override val imeKeys: List<Int>,
) : KeyboardLayout {
    private val strokes: Map<Char, KeyStroke> = buildMap {
        rows.flatten().forEach { key ->
            key.normal?.let { putUnique(it, KeyStroke.plain(key.usage)) }
            key.shifted?.let { putUnique(it, KeyStroke.shifted(key.usage)) }
        }
        putUnique(' ', KeyStroke.plain(KeyboardUsage.SPACE))
        putUnique('\n', KeyStroke.plain(KeyboardUsage.ENTER))
        putUnique('\t', KeyStroke.plain(KeyboardUsage.TAB))
    }

    override fun strokeOf(c: Char): KeyStroke? = strokes[c]

    private fun MutableMap<Char, KeyStroke>.putUnique(c: Char, stroke: KeyStroke) {
        check(put(c, stroke) == null) { "$type 配列で '$c' が複数のキーに割り当てられている" }
    }
}

/** 英字キー(Shift なしで小文字、Shift ありで大文字)。 */
private fun letters(chars: String): List<KeyDef> = chars.map { c ->
    KeyDef(KeyboardUsage.A + (c - 'a'), c, c.uppercaseChar())
}

/** 数字の段の `1`〜`0`。[shifted] は `1`〜`0` の各キーの Shift ありの文字(無い場合は空白)。 */
private fun digits(shifted: String): List<KeyDef> {
    require(shifted.length == 10)
    return "1234567890".mapIndexed { i, c ->
        KeyDef(KeyboardUsage.DIGIT_1 + i, c, shifted[i].takeIf { it != ' ' })
    }
}

/** US 配列(ANSI)。 */
private object UsKeyboardLayout : TableKeyboardLayout(
    type = KeyboardLayoutType.US,
    rows = listOf(
        listOf(KeyDef(KeyboardUsage.GRAVE, '`', '~')) +
            digits("!@#$%^&*()") +
            listOf(
                KeyDef(KeyboardUsage.MINUS, '-', '_'),
                KeyDef(KeyboardUsage.EQUAL, '=', '+'),
            ),
        letters("qwertyuiop") + listOf(
            KeyDef(KeyboardUsage.LEFT_BRACKET, '[', '{'),
            KeyDef(KeyboardUsage.RIGHT_BRACKET, ']', '}'),
            KeyDef(KeyboardUsage.BACKSLASH, '\\', '|'),
        ),
        letters("asdfghjkl") + listOf(
            KeyDef(KeyboardUsage.SEMICOLON, ';', ':'),
            KeyDef(KeyboardUsage.APOSTROPHE, '\'', '"'),
        ),
        letters("zxcvbnm") + listOf(
            KeyDef(KeyboardUsage.COMMA, ',', '<'),
            KeyDef(KeyboardUsage.PERIOD, '.', '>'),
            KeyDef(KeyboardUsage.SLASH, '/', '?'),
        ),
    ),
    imeKeys = emptyList(),
)

/**
 * JIS 配列(日本語 106 / 109 キー)。対応は Windows・Linux(jp106)の日本語キーボード設定に合わせる。
 *
 * - `\` は `ろ` キー(International1)で入力する。`¥` キー(International3)は Windows では `\` になるが、
 *   macOS では `¥` になるため、`\` の入力には使わない。`¥` キーは `|`(Shift あり)の入力にだけ使う。
 * - Shift + `0` は何も入力されない。
 */
private object JisKeyboardLayout : TableKeyboardLayout(
    type = KeyboardLayoutType.JIS,
    rows = listOf(
        digits("!\"#$%&'() ") + listOf(
            KeyDef(KeyboardUsage.MINUS, '-', '='),
            KeyDef(KeyboardUsage.EQUAL, '^', '~'),
            KeyDef(KeyboardUsage.INTERNATIONAL_3, null, '|'), // ¥ キー
        ),
        letters("qwertyuiop") + listOf(
            KeyDef(KeyboardUsage.LEFT_BRACKET, '@', '`'),
            KeyDef(KeyboardUsage.RIGHT_BRACKET, '[', '{'),
        ),
        letters("asdfghjkl") + listOf(
            KeyDef(KeyboardUsage.SEMICOLON, ';', '+'),
            KeyDef(KeyboardUsage.APOSTROPHE, ':', '*'),
            KeyDef(KeyboardUsage.NON_US_HASH, ']', '}'),
        ),
        letters("zxcvbnm") + listOf(
            KeyDef(KeyboardUsage.COMMA, ',', '<'),
            KeyDef(KeyboardUsage.PERIOD, '.', '>'),
            KeyDef(KeyboardUsage.SLASH, '/', '?'),
            KeyDef(KeyboardUsage.INTERNATIONAL_1, '\\', '_'),
        ),
    ),
    imeKeys = listOf(
        KeyboardUsage.GRAVE, // 半角/全角
        KeyboardUsage.INTERNATIONAL_5, // 無変換
        KeyboardUsage.INTERNATIONAL_4, // 変換
        KeyboardUsage.INTERNATIONAL_2, // カタカナ/ひらがな
    ),
)
