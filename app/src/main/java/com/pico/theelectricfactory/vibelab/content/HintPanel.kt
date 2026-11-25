package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.settings.localizedString

/**
 * One how-to hint: what to do, and a × to close it.
 *
 * Content only — the look is [HintCard], in `PanelStyle.kt`. When it shows and where is
 * [HomeVolume]'s; see [Hint].
 *
 * @param onClose the ×. Closing a hint counts as done, like taking its action.
 */
@Composable
internal fun HintPanel(hint: Hint, onClose: () -> Unit) {
    HintCard(
        text = localizedString(hint.text),
        closeDescription = localizedString(R.string.hint_close),
        onClose = onClose,
    )
}
