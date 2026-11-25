package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.localizedString

/**
 * The "next fortune will be available in" panel: the heading and the time left, with the settings
 * button hung from its bottom edge.
 *
 * Content only — the look is [NightPanel], [NextFortuneLayout] and [PanelOrnamentButton], in
 * `PanelStyle.kt`. Every word on it is in the app's language, and changes the moment the language
 * does.
 *
 * @param secondsLeft read inside the panel, so the countdown ticking recomposes this panel alone and
 *   never the volume around it.
 * @param onOpenSettings the settings button.
 */
@Composable
fun NextFortunePanel(secondsLeft: () -> Int, onOpenSettings: () -> Unit) {
    NightPanel(
        height = NEXT_FORTUNE_PANEL_HEIGHT,
        ornament = {
            PanelOrnamentButton(
                icon = PanelIcon.Settings,
                label = localizedString(R.string.settings_title),
                onClick = onOpenSettings,
            )
        },
    ) {
        NextFortuneLayout(
            heading = localizedString(R.string.next_fortune_title),
            readyText = localizedString(R.string.countdown_ready),
            secondsLeft = secondsLeft,
        )
    }
}
