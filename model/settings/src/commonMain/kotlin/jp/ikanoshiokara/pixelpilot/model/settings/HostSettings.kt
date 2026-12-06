package jp.ikanoshiokara.pixelpilot.model.settings

/**
 * ホスト(接続先の PC)ごとの設定。ホストのアドレスをキーにして保存する(docs/design/v2.0-standard.md 5.1、9.)。
 *
 * 一度も設定していないホストは既定値(Windows・US 配列)で扱う。
 *
 * @property os ホストの OS。修飾キーのラベルや、macOS の英数 / かなキーを出すかを決める。
 * @property keyboardLayout ホストのキーボード配列。文字とキー(HID Usage)の対応を決める。
 */
data class HostSettings(
    val os: HostOs = HostOs.WINDOWS,
    val keyboardLayout: KeyboardLayoutType = KeyboardLayoutType.US,
)
