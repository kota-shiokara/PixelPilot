package jp.ikanoshiokara.pixelpilot.android.settings

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import jp.ikanoshiokara.pixelpilot.model.settings.AppSettings
import jp.ikanoshiokara.pixelpilot.model.settings.HostOs
import jp.ikanoshiokara.pixelpilot.model.settings.HostSettings
import jp.ikanoshiokara.pixelpilot.model.settings.KeyboardLayoutType
import jp.ikanoshiokara.pixelpilot.model.settings.MouseSettings
import jp.ikanoshiokara.pixelpilot.model.settings.ScrollDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPreferencesTest {
    @Test
    fun defaultsWhenNothingIsSaved() {
        val mouse = emptyPreferences().toMouseSettings()
        assertEquals(MouseSettings(), mouse)
        // v2.1 からクリックボタンは既定で非表示(決定事項 18)、画面は既定で点けたまま(7.3)
        assertFalse(mouse.showButtons)
        assertTrue(emptyPreferences().toAppSettings().keepScreenOn)
    }

    @Test
    fun mouseSettingsRoundTrip() {
        val settings = MouseSettings(sensitivity = 1.5f, scrollDirection = ScrollDirection.TRADITIONAL, showButtons = true)
        val prefs = mutablePreferencesOf().apply { putMouseSettings(settings) }
        assertEquals(settings, prefs.toMouseSettings())
    }

    @Test
    fun appSettingsRoundTrip() {
        val settings = AppSettings(keepScreenOn = false)
        val prefs = mutablePreferencesOf().apply { putAppSettings(settings) }
        assertEquals(settings, prefs.toAppSettings())
    }

    @Test
    fun unreadableValuesFallBackToDefaults() {
        val prefs = mutablePreferencesOf(
            SettingsKeys.MOUSE_SCROLL_DIRECTION to "UNKNOWN",
            SettingsKeys.MOUSE_SENSITIVITY to 10f,
        )
        val mouse = prefs.toMouseSettings()
        assertEquals(ScrollDirection.NATURAL, mouse.scrollDirection)
        assertEquals(MouseSettings.SENSITIVITY_RANGE.endInclusive, mouse.sensitivity)
    }

    @Test
    fun hostSettingsDefaultToWindowsAndUs() {
        // 一度も設定していないホストは Windows・US 配列(docs/design/v2.0-standard.md 9.)
        val host = emptyPreferences().toHostSettings(HOST_A)
        assertEquals(HostSettings(os = HostOs.WINDOWS, keyboardLayout = KeyboardLayoutType.US), host)
    }

    @Test
    fun hostSettingsRoundTrip() {
        val settings = HostSettings(os = HostOs.MACOS, keyboardLayout = KeyboardLayoutType.JIS)
        val prefs = mutablePreferencesOf().apply { putHostSettings(HOST_A, settings) }
        assertEquals(settings, prefs.toHostSettings(HOST_A))
    }

    @Test
    fun hostSettingsAreKeptPerHost() {
        val prefs = mutablePreferencesOf().apply {
            putHostSettings(HOST_A, HostSettings(os = HostOs.MACOS, keyboardLayout = KeyboardLayoutType.JIS))
            putHostSettings(HOST_B, HostSettings(os = HostOs.OTHER, keyboardLayout = KeyboardLayoutType.US))
        }
        assertEquals(HostSettings(HostOs.MACOS, KeyboardLayoutType.JIS), prefs.toHostSettings(HOST_A))
        assertEquals(HostSettings(HostOs.OTHER, KeyboardLayoutType.US), prefs.toHostSettings(HOST_B))
        // ホストの設定は共通の設定とキーが重ならない
        assertEquals(MouseSettings(), prefs.toMouseSettings())
    }

    @Test
    fun hostSettingsKeysIncludeAddress() {
        assertEquals("host.$HOST_A.os", SettingsKeys.hostOs(HOST_A).name)
        assertEquals("host.$HOST_A.keyboard_layout", SettingsKeys.hostKeyboardLayout(HOST_A).name)
    }

    @Test
    fun unreadableHostValuesFallBackToDefaults() {
        val prefs = mutablePreferencesOf(
            SettingsKeys.hostOs(HOST_A) to "LINUX",
            SettingsKeys.hostKeyboardLayout(HOST_A) to "DVORAK",
        )
        assertEquals(HostSettings(), prefs.toHostSettings(HOST_A))
    }

    private companion object {
        const val HOST_A = "AA:BB:CC:DD:EE:FF"
        const val HOST_B = "11:22:33:44:55:66"
    }
}
