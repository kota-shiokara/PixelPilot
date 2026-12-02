package jp.ikanoshiokara.pixelpilot.android.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import jp.ikanoshiokara.pixelpilot.domain.settings.HostRepository
import jp.ikanoshiokara.pixelpilot.domain.settings.SettingsRepository
import jp.ikanoshiokara.pixelpilot.model.connection.ConnectionState
import jp.ikanoshiokara.pixelpilot.model.connection.HostDevice
import jp.ikanoshiokara.pixelpilot.model.settings.AppSettings
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.HostSettings
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import jp.ikanoshiokara.pixelpilot.model.settings.MouseSettings
import jp.ikanoshiokara.pixelpilot.model.settings.ScrollDirection
import jp.ikanoshiokara.pixelpilot.transport.bluetooth.hid.BluetoothHidController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 設定を画面に渡し、設定画面での変更を保存する。
 *
 * - 共通の設定(マウス・アプリ): メイン画面(マウスの画面への反映、画面を点けたままにするか)と設定画面の両方で使う
 * - ホストごとの設定(OS・キーボード配列): 接続中のホスト([host])のものを出す
 *
 * 読み込みが終わるまでは各型の既定値を出す。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val hostRepository: HostRepository,
    private val controller: BluetoothHidController,
) : ViewModel() {
    val mouseSettings: StateFlow<MouseSettings> =
        repository.mouseSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MouseSettings())

    val appSettings: StateFlow<AppSettings> =
        repository.appSettings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppSettings())

    /**
     * 設定の対象のホスト(最後に接続できたホスト)。まだどのホストともつながっていなければ null。
     *
     * メイン画面では、接続が切れて再接続している間もメインのまま(4.3)なので、
     * その間も同じホストの設定を出せるよう、切れても null に戻さない。
     */
    val host: StateFlow<HostDevice?> =
        controller.state
            .filterIsInstance<ConnectionState.Connected>()
            .map { it.host }
            .stateIn(viewModelScope, SharingStarted.Eagerly, (controller.state.value as? ConnectionState.Connected)?.host)

    /** [host] の設定。ホストが無ければ既定値。 */
    val hostSettings: StateFlow<HostSettings> =
        host
            .flatMapLatest { host -> host?.let { repository.hostSettings(it.address) } ?: flowOf(HostSettings()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), HostSettings())

    fun setSensitivity(sensitivity: Float) = updateMouse {
        it.copy(sensitivity = sensitivity.coerceIn(MouseSettings.SENSITIVITY_RANGE))
    }

    fun setScrollDirection(direction: ScrollDirection) = updateMouse { it.copy(scrollDirection = direction) }

    fun setShowButtons(show: Boolean) = updateMouse { it.copy(showButtons = show) }

    fun setKeepScreenOn(keepScreenOn: Boolean) {
        viewModelScope.launch { repository.updateAppSettings { it.copy(keepScreenOn = keepScreenOn) } }
    }

    fun setHostOs(os: HostOs) = updateHost { it.copy(os = os) }

    fun setKeyboardLayout(layout: KeyboardLayoutType) = updateHost { it.copy(keyboardLayout = layout) }

    /**
     * 接続を切って、接続先を選び直す(9. 画面構成)。
     *
     * 前回のホストも消す。消さないと、ホスト選択画面にいる間にアプリがバックグラウンドに回って戻ったとき
     * (PC 側でペアリングの操作をする間など)、再登録のついでに前回のホストへ自動で接続し、メインへ戻ってしまうため。
     * ホストごとの設定は消さない(同じホストにつなぎ直したときに使う)。
     */
    fun disconnect() {
        controller.disconnect()
        viewModelScope.launch { hostRepository.clearLastHost() }
    }

    private fun updateMouse(transform: (MouseSettings) -> MouseSettings) {
        viewModelScope.launch { repository.updateMouseSettings(transform) }
    }

    private fun updateHost(transform: (HostSettings) -> HostSettings) {
        val address = host.value?.address ?: return
        viewModelScope.launch { repository.updateHostSettings(address, transform) }
    }

    private companion object {
        /** 画面の回転などで購読が一瞬切れても、読み込み直さないための猶予。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
