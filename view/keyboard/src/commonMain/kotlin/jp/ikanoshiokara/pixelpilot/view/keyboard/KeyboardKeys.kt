package jp.ikanoshiokara.pixelpilot.view.keyboard

import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardLayout
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs

/**
 * キーボードの面(docs/design/v2.0-standard.md 5.2)。Gboard と同じく、文字の面と数字・記号の面(2 ページ)を切り替える。
 * キーの並びはホスト配列(US / JIS)によらず共通。
 */
internal enum class KeyboardPage {
    /** 英字(QWERTY 3 段)。 */
    LETTERS,

    /** 数字と、よく使う記号(「?123」で出す)。 */
    SYMBOLS,

    /** 残りの記号(「=\<」で出す)。 */
    MORE_SYMBOLS,
}

/** 面に置くキーの種類。 */
internal sealed interface KeySpec {
    /**
     * 文字。押したときに [KeyboardLayout.strokeOf] でホスト配列の (Usage, 修飾キー) に変換して送る。
     * 英字(a〜z、小文字で持つ)は押下・解放を分けて送り(キーリピートが効く、Shift・Caps Lock で大文字になる)、
     * それ以外は Shift の状態によらず、その文字を 1 回で打つ。
     */
    data class Character(val char: Char) : KeySpec

    /** Shift(文字の面の 3 段目の左端)。特殊キーの列の Shift と状態を共有する。 */
    data object Shift : KeySpec

    /** バックスペース(3 段目の右端。Enter の真上)。 */
    data object Backspace : KeySpec

    /** 面の切り替え(「?123」「=\<」「ABC」)。 */
    data class PageSwitch(val target: KeyboardPage) : KeySpec

    /** 入力切り替えのキー(英数・かな・半角/全角など)の Usage。 */
    data class Ime(val usage: Int) : KeySpec

    data object Space : KeySpec

    data object Enter : KeySpec
}

/**
 * 段の中の 1 つのキー。
 *
 * @property width 幅。文字キー 1 つぶんを 1 とする。1 段は [ROW_UNITS] ぶん。
 */
internal data class KeyCell(val key: KeySpec, val width: Float = 1f)

/** 1 段の幅(文字キー 10 個ぶん)。これより短い段は中央に寄せる。 */
internal const val ROW_UNITS = 10f

/** 最下段より上の段の数。 */
internal const val CHARACTER_ROW_COUNT = 3

/** Shift・バックスペース・面の切り替え・Enter の幅。 */
private const val WIDE_KEY = 1.5f

/** 最下段で、スペースの左右に入力切り替えのキーと「,」「.」を両方置ける、入力切り替えのキーの数の上限。 */
private const val MAX_IME_KEYS_WITH_PUNCTUATION = 2

/** 「=\<」の面の 3 段目の記号(Gboard と同じく、面の切り替えとバックスペースの間に置く)。 */
private const val MORE_SYMBOLS_THIRD_ROW = "%<>"

/**
 * [page] のキーの並び。上の段から順に [CHARACTER_ROW_COUNT] 段 + 最下段。
 *
 * - 文字: `qwertyuiop` / `asdfghjkl` / ⇧ `zxcvbnm` ⌫ / ?123 (入力切り替え) , スペース . (入力切り替え) ↵
 * - 数字・記号: `1234567890` / `@#$_&-+()/` / =\< `*"':;!?` ⌫ / ABC , スペース . ↵
 * - 記号の 2 ページ目: `1234567890` / `` ~`|\^={}[] `` / ?123 `%<>` ⌫ / ABC , スペース . ↵
 *
 * 入力切り替えのキーは文字の面にだけ置く([imeKeysAroundSpace])。3 つ以上ある場合(JIS 配列の Windows など)は、
 * 幅に収めるため文字の面の「,」「.」を省く(数字・記号の面の最下段にある)。
 * 印字可能な ASCII はすべて、どれかの面から入力できる(英字の大文字は Shift で入力する)。
 */
internal fun keyboardRows(page: KeyboardPage, hostOs: HostOs, layout: KeyboardLayout): List<List<KeyCell>> =
    when (page) {
        KeyboardPage.LETTERS -> listOf(
            characters("qwertyuiop"),
            characters("asdfghjkl"),
            listOf(KeyCell(KeySpec.Shift, WIDE_KEY)) + characters("zxcvbnm") + KeyCell(KeySpec.Backspace, WIDE_KEY),
            lettersBottomRow(hostOs, layout),
        )
        KeyboardPage.SYMBOLS -> listOf(
            characters("1234567890"),
            characters("@#\$_&-+()/"),
            listOf(KeyCell(KeySpec.PageSwitch(KeyboardPage.MORE_SYMBOLS), WIDE_KEY)) +
                characters("*\"':;!?") +
                KeyCell(KeySpec.Backspace, WIDE_KEY),
            symbolsBottomRow(),
        )
        KeyboardPage.MORE_SYMBOLS -> listOf(
            characters("1234567890"),
            characters("~`|\\^={}[]"),
            // 記号が少ないので幅を広げ、バックスペースを右端(Enter の真上)にそろえる
            listOf(KeyCell(KeySpec.PageSwitch(KeyboardPage.SYMBOLS), WIDE_KEY)) +
                characters(MORE_SYMBOLS_THIRD_ROW, width = (ROW_UNITS - WIDE_KEY * 2) / MORE_SYMBOLS_THIRD_ROW.length) +
                KeyCell(KeySpec.Backspace, WIDE_KEY),
            symbolsBottomRow(),
        )
    }

/** 文字の面の最下段: ?123 / (入力切り替え) / , / スペース / . / (入力切り替え) / Enter。スペースが残りの幅を取る。 */
private fun lettersBottomRow(hostOs: HostOs, layout: KeyboardLayout): List<KeyCell> {
    val (left, right) = imeKeysAroundSpace(hostOs, layout)
    val withPunctuation = left.size + right.size <= MAX_IME_KEYS_WITH_PUNCTUATION
    val leftCells = left.map { KeyCell(KeySpec.Ime(it)) } + if (withPunctuation) characters(",") else emptyList()
    val rightCells = (if (withPunctuation) characters(".") else emptyList()) + right.map { KeyCell(KeySpec.Ime(it)) }
    return bottomRow(KeyboardPage.SYMBOLS, leftCells, rightCells)
}

/** 数字・記号の面の最下段: ABC / , / スペース / . / Enter。 */
private fun symbolsBottomRow(): List<KeyCell> = bottomRow(KeyboardPage.LETTERS, characters(","), characters("."))

private fun bottomRow(switchTo: KeyboardPage, leftOfSpace: List<KeyCell>, rightOfSpace: List<KeyCell>): List<KeyCell> {
    val switch = KeyCell(KeySpec.PageSwitch(switchTo), WIDE_KEY)
    val enter = KeyCell(KeySpec.Enter, WIDE_KEY)
    val used = (listOf(switch, enter) + leftOfSpace + rightOfSpace).sumOf { it.width.toDouble() }.toFloat()
    return listOf(switch) + leftOfSpace + KeyCell(KeySpec.Space, ROW_UNITS - used) + rightOfSpace + enter
}

private fun characters(chars: String, width: Float = 1f): List<KeyCell> =
    chars.map { KeyCell(KeySpec.Character(it), width) }

/**
 * 最下段のスペースの左右に置く、入力切り替えのキー(docs/design/v2.0-standard.md 5.1、5.2)。
 *
 * - macOS: 左に英数(LANG2)、右にかな(LANG1)。配列(US / JIS)によらない
 * - それ以外: 配列の [KeyboardLayout.imeKeys] を左右に半分ずつ(JIS: 半角/全角・無変換 | 変換・かな、US: なし)
 *
 * @return スペースの左に置くキーと、右に置くキーの Usage(それぞれ左から右の順)。
 */
internal fun imeKeysAroundSpace(hostOs: HostOs, layout: KeyboardLayout): Pair<List<Int>, List<Int>> =
    if (hostOs == HostOs.MACOS) {
        listOf(KeyboardUsage.LANG_2) to listOf(KeyboardUsage.LANG_1)
    } else {
        val half = layout.imeKeys.size / 2
        layout.imeKeys.take(half) to layout.imeKeys.drop(half)
    }

/** [KeyboardPage] を切り替えるキーの刻印。 */
internal fun pageSwitchLabel(target: KeyboardPage): String = when (target) {
    KeyboardPage.LETTERS -> "ABC"
    KeyboardPage.SYMBOLS -> "?123"
    KeyboardPage.MORE_SYMBOLS -> "=\\<"
}

/**
 * 英字キーの刻印。Shift と Caps Lock のどちらか一方がオンなら大文字(ホストに入力される文字と同じ)。
 *
 * @param c 小文字の英字。
 */
internal fun letterLabel(c: Char, shift: Boolean, capsLock: Boolean): String =
    (if (shift != capsLock) c.uppercaseChar() else c).toString()

/** 英字(押下・解放を分けて送るキー)か。 */
internal fun isLetterKey(c: Char): Boolean = c in 'a'..'z'

/** Shift のダブルタップ(Gboard と同じく、続けて 2 回タップで固定)とみなす、タップの間隔の上限。 */
internal const val DOUBLE_TAP_TIMEOUT_MILLIS = 300L

/**
 * ダブルタップの判定。前のタップから [timeoutMillis] 以内のタップをダブルタップとする。
 * ダブルタップと判定したタップは、次のダブルタップの 1 回目にしない(3 回続けてタップしても 2 回目だけがダブルタップ)。
 */
internal class DoubleTapDetector(private val timeoutMillis: Long = DOUBLE_TAP_TIMEOUT_MILLIS) {
    private var lastTapAt: Long? = null

    /** タップした。[nowMillis] は単調増加する時刻。ダブルタップなら true。 */
    fun onTap(nowMillis: Long): Boolean {
        val last = lastTapAt
        val isDoubleTap = last != null && nowMillis - last <= timeoutMillis
        lastTapAt = if (isDoubleTap) null else nowMillis
        return isDoubleTap
    }
}
