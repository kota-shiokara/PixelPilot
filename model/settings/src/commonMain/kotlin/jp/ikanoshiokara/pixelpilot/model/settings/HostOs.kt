package jp.ikanoshiokara.pixelpilot.model.settings

/**
 * ホストの OS。修飾キーのラベルや、macOS の英数 / かなキーを出すかを決める(docs/design/v2.0-standard.md 4.2、5.2)。
 */
enum class HostOs {
    /** Windows。 */
    WINDOWS,

    /** macOS。 */
    MACOS,

    /** その他(Linux・ChromeOS など)。ベストエフォートで対応する。 */
    OTHER,
}
