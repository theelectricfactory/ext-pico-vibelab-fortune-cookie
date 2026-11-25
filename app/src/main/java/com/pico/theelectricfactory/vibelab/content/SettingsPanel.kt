package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.settings.AppSettings
import com.pico.theelectricfactory.vibelab.settings.localizedString

/**
 * Settings: the interface language, music on or off, sounds on or off. Each change takes effect at
 * once and is kept between sessions (see [AppSettings]).
 *
 * Content only — the look is [NightPanel] and the setting rows, in `PanelStyle.kt`. Opened from the
 * next-fortune panel's settings button; when and where it shows is [HomeVolume]'s.
 *
 * @param onClose the close button.
 * @param onShowIntro the introduction row: Settings closes and the introduction opens again.
 */
@Composable
fun SettingsPanel(onClose: () -> Unit, onShowIntro: () -> Unit) {
    NightPanel(height = SETTINGS_PANEL_HEIGHT) {
        SettingsLayout(
            heading = localizedString(R.string.settings_title),
            closeDescription = localizedString(R.string.settings_close),
            onClose = onClose,
        ) {
            LanguageSettingRow(localizedString(R.string.settings_language)) {
                LanguageChoice(
                    text = localizedString(R.string.language_english),
                    language = AppLanguage.English,
                    selected = AppSettings.language == AppLanguage.English,
                    onSelect = { AppSettings.updateLanguage(AppLanguage.English) },
                )
                LanguageChoice(
                    text = localizedString(R.string.language_chinese),
                    language = AppLanguage.Chinese,
                    selected = AppSettings.language == AppLanguage.Chinese,
                    onSelect = { AppSettings.updateLanguage(AppLanguage.Chinese) },
                )
            }
            SwitchSettingRow(
                label = localizedString(R.string.settings_music),
                checked = AppSettings.musicEnabled,
                onCheckedChange = AppSettings::updateMusic,
            )
            SwitchSettingRow(
                label = localizedString(R.string.settings_sounds),
                checked = AppSettings.soundsEnabled,
                onCheckedChange = AppSettings::updateSounds,
            )
            ActionSettingRow(
                label = localizedString(R.string.settings_intro),
                action = localizedString(R.string.settings_intro_view),
                onClick = onShowIntro,
            )
        }
    }
}
