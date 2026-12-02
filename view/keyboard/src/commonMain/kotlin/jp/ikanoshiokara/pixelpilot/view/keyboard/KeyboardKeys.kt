package jp.ikanoshiokara.pixelpilot.view.keyboard

import jp.ikanoshiokara.pixelpilot.domain.input.KeyLabel
import jp.ikanoshiokara.pixelpilot.domain.input.KeyboardLayout
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs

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

/** 記号の配列の段数。文字キーと同じ 4 段にする。 */
internal const val SYMBOL_ROW_COUNT = 4

/** 記号の配列。[KeyboardLayout.symbols] をホスト配列の並びのまま [SYMBOL_ROW_COUNT] 段に分ける。 */
internal fun symbolRows(layout: KeyboardLayout): List<List<Char>> {
    val perRow = (layout.symbols.size + SYMBOL_ROW_COUNT - 1) / SYMBOL_ROW_COUNT
    return layout.symbols.chunked(perRow)
}

/**
 * 文字キーの刻印。
 *
 * - 英字: Shift と Caps Lock のどちらか一方がオンなら大文字(ホストの入力と同じ)
 * - それ以外: Shift がオンなら Shift ありの文字。Shift ありで何も入力されないキー(JIS の `0`)は Shift なしの文字
 *
 * @return 大きく出す刻印と、左上に小さく出す刻印(Shift ありの文字。Shift オンのときや英字では null)。
 */
internal fun characterKeyLabel(label: KeyLabel, shift: Boolean, capsLock: Boolean): Pair<String, String?> {
    val isLetter = label.normal.length == 1 && label.normal[0] in 'a'..'z'
    return when {
        isLetter -> (if (shift != capsLock) label.shifted ?: label.normal else label.normal) to null
        shift -> (label.shifted ?: label.normal) to null
        else -> label.normal to label.shifted
    }
}
