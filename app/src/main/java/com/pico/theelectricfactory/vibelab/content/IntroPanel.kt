package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.localizedString

/**
 * The first-run introduction: the invitation to break the cookie and discover a fortune.
 *
 * Content only — the look is [NightPanel] and [IntroLayout], in `PanelStyle.kt`. It opens by itself
 * until it is closed once, then only from Settings — see [HomeVolume] and [HintStore.isIntroDone].
 *
 * @param onClose the × and the start button alike: either one closes it for good.
 */
@Composable
internal fun IntroPanel(onClose: () -> Unit) {
    NightPanel(height = null) {
        IntroLayout(
            title = localizedString(R.string.intro_title),
            paragraphs =
                listOf(localizedString(R.string.intro_history), localizedString(R.string.intro_how)),
            startLabel = localizedString(R.string.intro_start),
            closeDescription = localizedString(R.string.hint_close),
            onClose = onClose,
        )
    }
}
