package com.pico.theelectricfactory.vibelab.content

import android.graphics.BlurMaskFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.theelectricfactory.vibelab.settings.AppLanguage
import com.pico.theelectricfactory.vibelab.settings.AppSettings
import com.pico.theelectricfactory.vibelab.theme.bodyFontFamily
import com.pico.theelectricfactory.vibelab.theme.headingFontFamily

/*
 * The single place the panels' look is defined.
 *
 * Every panel is a [NightPanel] — a dark violet card in a purple glow, with corner brackets — drawn
 * here in code, so all its text can follow the app's language. The pieces that go on it are here too:
 * [PanelHeading], [Hourglass], the countdown ([NextFortuneLayout]), ornaments hung on a panel's
 * edge ([PanelOrnamentButton]) and the settings controls ([PanelIconButton], [SettingRow],
 * [LanguageChoice], [PanelSwitch]). The fortune's message is a
 * [FortuneLabel]. Change a value here and every panel follows. Panel files hold content and nothing
 * else.
 *
 * Text names its font family outright (see `VibeLabTheme.kt`): each panel is a composition of its
 * own, and the font has to change with the language whatever reaches it through the theme.
 */

// ---------------------------------------------------------------------------------------------
// Colors — taken from the panel's original design
// ---------------------------------------------------------------------------------------------

/*
 * App-owned colours, taken from the panel's original design — or, for the wells, the ornament and
 * the off switch, a step lighter than the card, so each surface reads by its fill alone, with no
 * outline. The native SpatialUI colour scheme is left as it is.
 */

/** The glow round the card. */
private val PANEL_GLOW = Color(0xFF7B45FF)

/** The card's fill, top to bottom. */
private val PANEL_FILL_TOP = Color(0xFF1D1133)
private val PANEL_FILL_BOTTOM = Color(0xFF110A20)

/** The card's hairline edge, and the edge of anything set into it. */
private val PANEL_EDGE = Color(0xFF4A3577)

/** The corner brackets and the dim stars. */
private val PANEL_ORNAMENT = Color(0xFF6A578F)

/** The hourglass and the settings icons: pale lavender, lit. */
private val PANEL_ICON = Color(0xFFCBB8FF)

/** Headings, and anything switched on. */
private val PANEL_GOLD = Color(0xFFF2CF7A)

/** Ordinary text on a panel. */
private val PANEL_TEXT = Color(0xFFE4DAFF)

/** The box set into the card — the countdown's, the controls'. */
private val PANEL_WELL = Color(0xFF2A1A4F)

/** Text on gold. */
private val PANEL_ON_GOLD = Color(0xFF1A0F2E)

// ---------------------------------------------------------------------------------------------
// The panel
// ---------------------------------------------------------------------------------------------

/** Every panel's width. */
internal val PANEL_WIDTH = 480.dp

/** Room round the card for its glow; the card itself is inset this far on every side. */
private val PANEL_GLOW_MARGIN = 29.dp

private val PANEL_CORNER = 6.dp

/** A control hung on a panel's edge — see [PanelOrnamentButton]. Declared before the heights built on it. */
internal val PANEL_ORNAMENT_HEIGHT = 36.dp

/** How soft the glow is, and how far it spreads past the card's edge. */
private val PANEL_GLOW_BLUR = 14.dp
private val PANEL_GLOW_SPREAD = 3.dp

/** The corner brackets: their length along each edge, their stroke and their inset from the corner. */
private val BRACKET_LENGTH = 12.dp
private val BRACKET_STROKE = 1.5.dp
private val BRACKET_INSET = 6.dp

/**
 * A panel: a dark card in a purple glow, with a bracket in each corner. [content] goes on the card,
 * in a box the card's size — the glow's margin is outside it.
 *
 * A null [height] wraps the content — for text whose length changes with the language.
 *
 * [ornament], when given, is a control hung on the card's bottom edge, centred on it: half on the
 * card, half below — see [PanelOrnamentButton]. It is laid out in the panel's full box, glow margin
 * included, because a child reaching outside its parent's bounds cannot be tapped there.
 */
@Composable
internal fun NightPanel(
    height: Dp?,
    width: Dp = PANEL_WIDTH,
    ornament: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            Modifier.width(width)
                .then(if (height != null) Modifier.height(height) else Modifier.wrapContentHeight())
                .drawBehind {
                val margin = PANEL_GLOW_MARGIN.toPx()
                val card = Size(size.width - 2 * margin, size.height - 2 * margin)
                val corner = PANEL_CORNER.toPx()
                drawGlow(Offset(margin, margin), card, corner)
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(PANEL_FILL_TOP, PANEL_FILL_BOTTOM)),
                    topLeft = Offset(margin, margin),
                    size = card,
                    cornerRadius = CornerRadius(corner),
                )
                drawRoundRect(
                    color = PANEL_EDGE,
                    topLeft = Offset(margin, margin),
                    size = card,
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(1.dp.toPx()),
                )
                drawBrackets(Offset(margin, margin), card)
            }
    ) {
        // A wrapped panel must not ask for the full height: an attachment's height limit is the
        // volume's, so `fillMaxSize` would stretch the card far past its content.
        Box(
            modifier =
                (if (height != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .padding(PANEL_GLOW_MARGIN),
            content = content,
        )
        if (ornament != null) {
            Box(
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        // Centred on the card's bottom edge, which is the glow margin up from the
                        // panel's.
                        .offset(y = -(PANEL_GLOW_MARGIN - PANEL_ORNAMENT_HEIGHT / 2))
            ) {
                ornament()
            }
        }
    }
}

/** The purple glow round the card: the card's shape, a little larger, blurred. */
private fun DrawScope.drawGlow(topLeft: Offset, card: Size, corner: Float) {
    val spread = PANEL_GLOW_SPREAD.toPx()
    val paint =
        android.graphics.Paint().apply {
            isAntiAlias = true
            color = PANEL_GLOW.toArgb()
            maskFilter = BlurMaskFilter(PANEL_GLOW_BLUR.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
    drawIntoCanvas {
        it.nativeCanvas.drawRoundRect(
            topLeft.x - spread,
            topLeft.y - spread,
            topLeft.x + card.width + spread,
            topLeft.y + card.height + spread,
            corner + spread,
            corner + spread,
            paint,
        )
    }
}

/** An L-shaped bracket in each of the card's corners, its arms along the edges. */
private fun DrawScope.drawBrackets(topLeft: Offset, card: Size) {
    val inset = BRACKET_INSET.toPx()
    val arm = BRACKET_LENGTH.toPx()
    val stroke = Stroke(BRACKET_STROKE.toPx(), cap = StrokeCap.Round)
    val left = topLeft.x + inset
    val top = topLeft.y + inset
    val right = topLeft.x + card.width - inset
    val bottom = topLeft.y + card.height - inset
    // Each corner: its point, and which way its two arms run.
    listOf(
            Triple(Offset(left, top), 1f, 1f),
            Triple(Offset(right, top), -1f, 1f),
            Triple(Offset(left, bottom), 1f, -1f),
            Triple(Offset(right, bottom), -1f, -1f),
        )
        .forEach { (corner, dx, dy) ->
            val path =
                Path().apply {
                    moveTo(corner.x + dx * arm, corner.y)
                    lineTo(corner.x, corner.y)
                    lineTo(corner.x, corner.y + dy * arm)
                }
            drawPath(path, PANEL_ORNAMENT, style = stroke)
        }
}

// ---------------------------------------------------------------------------------------------
// What goes on a panel
// ---------------------------------------------------------------------------------------------

/**
 * The headings' type, by language: Cinzel spaced in English, Noto Sans SC spaced wider. The minimum
 * is the smallest that still reads from arm's length in the headset; the spacing is kept modest so
 * the English heading fits the panel above it.
 */
private val HEADING_MAX_SIZE = 16.sp
private val HEADING_MIN_SIZE = 12.sp
private val HEADING_LETTER_SPACING_ENGLISH = 0.1.em
private val HEADING_LETTER_SPACING_CHINESE = 0.2.em

/**
 * A panel's heading: gold capitals, on one line. As large as [HEADING_MAX_SIZE] and shrunk as far as
 * [HEADING_MIN_SIZE] to fit the width it is given, so a longer translation never wraps or clips.
 */
@Composable
internal fun PanelHeading(
    text: String,
    modifier: Modifier = Modifier,
    maxSize: TextUnit = HEADING_MAX_SIZE,
) {
    val language = AppSettings.language
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = PANEL_GOLD,
        fontFamily = headingFontFamily(language),
        fontWeight = FontWeight.Bold,
        letterSpacing =
            if (language == AppLanguage.Chinese) HEADING_LETTER_SPACING_CHINESE
            else HEADING_LETTER_SPACING_ENGLISH,
        textAlign = TextAlign.Center,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = HEADING_MIN_SIZE, maxFontSize = maxSize),
    )
}

/** The hourglass over the countdown, in a soft glow of its own. */
@Composable
internal fun Hourglass(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush =
                Brush.radialGradient(
                    listOf(PANEL_ICON.copy(alpha = 0.45f), Color.Transparent),
                    center = center,
                    radius = h,
                ),
            radius = h,
        )
        val stroke = Stroke(h * 0.09f, cap = StrokeCap.Round)
        val glassLeft = w * 0.22f
        val glassRight = w * 0.78f
        // The two bars.
        drawLine(PANEL_ICON, Offset(0f, 0f), Offset(w, 0f), stroke.width, StrokeCap.Round)
        drawLine(PANEL_ICON, Offset(0f, h), Offset(w, h), stroke.width, StrokeCap.Round)
        // The glass, pinched at the middle.
        val glass =
            Path().apply {
                moveTo(glassLeft, 0f)
                cubicTo(glassLeft, h * 0.3f, w * 0.5f, h * 0.35f, w * 0.5f, h * 0.5f)
                cubicTo(w * 0.5f, h * 0.65f, glassLeft, h * 0.7f, glassLeft, h)
                moveTo(glassRight, 0f)
                cubicTo(glassRight, h * 0.3f, w * 0.5f, h * 0.35f, w * 0.5f, h * 0.5f)
                cubicTo(w * 0.5f, h * 0.65f, glassRight, h * 0.7f, glassRight, h)
            }
        drawPath(glass, PANEL_ICON, style = stroke)
        // The sand run down.
        val sand =
            Path().apply {
                moveTo(w * 0.5f, h * 0.72f)
                lineTo(w * 0.68f, h * 0.95f)
                lineTo(w * 0.32f, h * 0.95f)
                close()
            }
        drawPath(sand, PANEL_ICON)
    }
}

// ---------------------------------------------------------------------------------------------
// The next-fortune panel — the countdown
// ---------------------------------------------------------------------------------------------

/*
 * One centred column on a 4dp grid, top to bottom: the hourglass, the heading, the countdown in its
 * well. The well keeps the same margin from the card on both sides, and the settings ornament hangs
 * from the card's bottom edge below it ([NightPanel]'s `ornament`), so nothing competes with the
 * corner brackets.
 */

private val NEXT_FORTUNE_PADDING_TOP = 24.dp
private val NEXT_FORTUNE_PADDING_SIDE = 28.dp
private val HOURGLASS_WIDTH = 13.dp
private val HOURGLASS_HEIGHT = 20.dp
private val HOURGLASS_TO_HEADING = 12.dp
private val HEADING_HEIGHT = 24.dp
private val HEADING_TO_COUNTDOWN = 12.dp
private val COUNTDOWN_WELL_HEIGHT = 56.dp
private val COUNTDOWN_WELL_SHAPE = RoundedCornerShape(8.dp)

/** Below the well: as much air as above the hourglass, plus the ornament's upper half. */
private val NEXT_FORTUNE_PADDING_BOTTOM = NEXT_FORTUNE_PADDING_TOP + PANEL_ORNAMENT_HEIGHT / 2

/** The next-fortune panel's height: its column, its padding and the glow round the card. */
internal val NEXT_FORTUNE_PANEL_HEIGHT =
    PANEL_GLOW_MARGIN * 2 +
        NEXT_FORTUNE_PADDING_TOP +
        HOURGLASS_HEIGHT +
        HOURGLASS_TO_HEADING +
        HEADING_HEIGHT +
        HEADING_TO_COUNTDOWN +
        COUNTDOWN_WELL_HEIGHT +
        NEXT_FORTUNE_PADDING_BOTTOM

/** The countdown's size: three fifths of the well's height. */
private val COUNTDOWN_TEXT_SIZE = 32.sp

/** How far the countdown floats in front of the panel, toward the user. */
private val COUNTDOWN_Z_OFFSET = 12.dp

/** Pale lavender, from the panel's own glow: lit, but of a piece with the panel. */
private val COUNTDOWN_COLOR = Color(0xFFD9CCFF)

/**
 * The next-fortune panel's column: the hourglass, [heading], and "MM:SS" in its well — or
 * [readyText] once a fortune is waiting. [secondsLeft] is read inside, so only this panel recomposes
 * each second.
 */
@Composable
internal fun NextFortuneLayout(heading: String, readyText: String, secondsLeft: () -> Int) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(
                    start = NEXT_FORTUNE_PADDING_SIDE,
                    end = NEXT_FORTUNE_PADDING_SIDE,
                    top = NEXT_FORTUNE_PADDING_TOP,
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hourglass(Modifier.size(HOURGLASS_WIDTH, HOURGLASS_HEIGHT))
        Box(
            modifier = Modifier.padding(top = HOURGLASS_TO_HEADING).fillMaxWidth().height(HEADING_HEIGHT),
            contentAlignment = Alignment.Center,
        ) {
            PanelHeading(heading)
        }
        CountdownWell(
            readyText,
            secondsLeft,
            Modifier.padding(top = HEADING_TO_COUNTDOWN).fillMaxWidth().height(COUNTDOWN_WELL_HEIGHT),
        )
    }
}

/** The well set into the card, with the countdown centred in it and floating a little in front. */
@Composable
private fun CountdownWell(readyText: String, secondsLeft: () -> Int, modifier: Modifier) {
    val seconds = secondsLeft().coerceAtLeast(0)
    Box(
        modifier =
            modifier
                .clip(COUNTDOWN_WELL_SHAPE)
                .background(PANEL_WELL),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (seconds == 0) readyText else "%02d:%02d".format(seconds / 60, seconds % 60),
            // Real depth: the time floats in front of the well.
            modifier = Modifier.offset(z = COUNTDOWN_Z_OFFSET),
            // Tabular figures: every digit the same width, so the time never shifts as it ticks.
            style = PicoTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            fontFamily = bodyFontFamily(AppSettings.language),
            fontWeight = FontWeight.SemiBold,
            fontSize = COUNTDOWN_TEXT_SIZE,
            lineHeight = COUNTDOWN_TEXT_SIZE,
            letterSpacing = 0.04.em,
            color = COUNTDOWN_COLOR,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// The introduction — the first-run welcome
// ---------------------------------------------------------------------------------------------

private val INTRO_PADDING_TOP = 28.dp
private val INTRO_PADDING_SIDE = 44.dp
private val INTRO_PADDING_BOTTOM = 28.dp
private val INTRO_TITLE_SIZE = 20.sp
private val INTRO_RULE_WIDTH = 36.dp
private val INTRO_TITLE_TO_BODY = 16.dp
private val INTRO_PARAGRAPH_SPACING = 12.dp
private val INTRO_BODY_TO_BUTTON = 22.dp
private val INTRO_BODY_SIZE = 16.sp

/**
 * The introduction's layout: [title] in gold over a short gold rule, the [paragraphs] centred below,
 * then [startLabel] as the one primary button; a close button in the corner, placed as on Settings.
 */
@Composable
internal fun IntroLayout(
    title: String,
    paragraphs: List<String>,
    startLabel: String,
    closeDescription: String,
    onClose: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = INTRO_PADDING_SIDE,
                        end = INTRO_PADDING_SIDE,
                        top = INTRO_PADDING_TOP,
                        bottom = INTRO_PADDING_BOTTOM,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Kept clear of the close button, on both sides so it stays centred.
            PanelHeading(
                title,
                Modifier.fillMaxWidth()
                    .padding(horizontal = SETTINGS_CLOSE_INSET + PANEL_ICON_BUTTON_SIZE - INTRO_PADDING_SIDE + 4.dp),
                maxSize = INTRO_TITLE_SIZE,
            )
            Canvas(Modifier.padding(top = 10.dp).width(INTRO_RULE_WIDTH).height(2.dp)) {
                drawLine(
                    PANEL_GOLD.copy(alpha = 0.7f),
                    Offset(0f, center.y),
                    Offset(size.width, center.y),
                    size.height,
                    StrokeCap.Round,
                )
            }
            Spacer(Modifier.height(INTRO_TITLE_TO_BODY))
            Column(verticalArrangement = Arrangement.spacedBy(INTRO_PARAGRAPH_SPACING)) {
                paragraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        modifier = Modifier.fillMaxWidth(),
                        color = PANEL_TEXT,
                        fontFamily = bodyFontFamily(AppSettings.language),
                        fontSize = INTRO_BODY_SIZE,
                        lineHeight = INTRO_BODY_SIZE * 1.5f,
                        textAlign = TextAlign.Center,
                        // Balanced lines: centred text with a lone last word looks unfinished.
                        style = TextStyle(lineBreak = LineBreak.Heading),
                    )
                }
            }
            Spacer(Modifier.height(INTRO_BODY_TO_BUTTON))
            PanelPrimaryButton(startLabel, onClick = onClose)
        }
        PanelIconButton(
            icon = PanelIcon.Close,
            contentDescription = closeDescription,
            onClick = onClose,
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .offset(x = -SETTINGS_CLOSE_INSET, y = SETTINGS_HEADER_TOP),
        )
    }
}

private val PRIMARY_BUTTON_HEIGHT = 44.dp
private val PRIMARY_BUTTON_PADDING = 28.dp
private val PRIMARY_BUTTON_TEXT_SIZE = 16.sp

/** The one main action on a panel: a gold pill, dark text. Hover, press glow and haptics. */
@Composable
internal fun PanelPrimaryButton(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            Modifier.offset(z = CONTROL_Z_OFFSET)
                .height(PRIMARY_BUTTON_HEIGHT)
                .clip(CircleShape)
                .background(PANEL_GOLD)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(horizontal = PRIMARY_BUTTON_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = PANEL_ON_GOLD,
            fontFamily = bodyFontFamily(AppSettings.language),
            fontWeight = FontWeight.SemiBold,
            fontSize = PRIMARY_BUTTON_TEXT_SIZE,
            lineHeight = PRIMARY_BUTTON_TEXT_SIZE * 1.2f,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Ornaments — a control hung on a panel's edge
// ---------------------------------------------------------------------------------------------

private val ORNAMENT_PADDING_START = 12.dp
private val ORNAMENT_PADDING_END = 16.dp
private val ORNAMENT_ICON_SIZE = 16.dp
private val ORNAMENT_ICON_TO_LABEL = 8.dp
private val ORNAMENT_TEXT_SIZE = 14.sp

/** Opaque and a step lighter than the card, so it reads as hung on the edge, not drawn over it. */
private val ORNAMENT_FILL = Color(0xFF2E1D56)

/**
 * A pill-shaped button carrying [icon] and [label], hung on a panel's edge (see [NightPanel]): a
 * control kept apart from the panel's content, as spatial windows hang theirs. Hover highlight, press
 * glow and haptics, like every control here.
 */
@Composable
internal fun PanelOrnamentButton(icon: PanelIcon, label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier.offset(z = CONTROL_Z_OFFSET)
                .height(PANEL_ORNAMENT_HEIGHT)
                .clip(CircleShape)
                .background(ORNAMENT_FILL)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .padding(start = ORNAMENT_PADDING_START, end = ORNAMENT_PADDING_END),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ORNAMENT_ICON_TO_LABEL),
    ) {
        PanelIconGlyph(icon, ORNAMENT_ICON_SIZE)
        Text(
            text = label,
            color = PANEL_TEXT,
            fontFamily = bodyFontFamily(AppSettings.language),
            fontWeight = FontWeight.Medium,
            fontSize = ORNAMENT_TEXT_SIZE,
            lineHeight = ORNAMENT_TEXT_SIZE * 1.2f,
            letterSpacing = 0.02.em,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// The settings panel
// ---------------------------------------------------------------------------------------------

/** The settings panel's height: room for its heading and three rows. */
/** The settings panel's height: room for its heading and four rows. */
internal val SETTINGS_PANEL_HEIGHT = 338.dp

/** Room between the card's edge and what is on it. */
private val SETTINGS_PADDING = 18.dp

/** The header row — heading and close button — starts this far down the card. */
private val SETTINGS_HEADER_TOP = 10.dp

/**
 * The close button's gap from the card's right edge: past the corner bracket, which reaches
 * [BRACKET_INSET] + [BRACKET_LENGTH] in from the edge, with room to spare.
 */
private val SETTINGS_CLOSE_INSET = BRACKET_INSET + BRACKET_LENGTH + 6.dp

private val SETTING_ROW_HEIGHT = 46.dp
private val SETTING_ROW_SPACING = 6.dp
private val SETTING_ROW_SHAPE = RoundedCornerShape(10.dp)

/** Ordinary text on a panel: a setting's name, a language's. */
private val SETTING_TEXT_SIZE = 17.sp

/** A tappable thing on a panel stands this far in front of it: real depth, as on the cards. */
private val CONTROL_Z_OFFSET = 6.dp

/**
 * The settings panel's layout: [heading] centred at the top with a close button in the corner, then
 * [rows], one under the other.
 */
@Composable
internal fun SettingsLayout(
    heading: String,
    closeDescription: String,
    onClose: () -> Unit,
    rows: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = SETTINGS_HEADER_TOP).height(PANEL_ICON_BUTTON_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            PanelHeading(heading, Modifier.width(PANEL_WIDTH * 0.5f))
        }
        PanelIconButton(
            icon = PanelIcon.Close,
            contentDescription = closeDescription,
            onClick = onClose,
            // Level with the heading, and clear of the corner bracket.
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .offset(x = -SETTINGS_CLOSE_INSET, y = SETTINGS_HEADER_TOP),
        )
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(
                        start = SETTINGS_PADDING,
                        end = SETTINGS_PADDING,
                        top = SETTINGS_HEADER_TOP * 2 + PANEL_ICON_BUTTON_SIZE,
                        bottom = SETTINGS_PADDING,
                    ),
            verticalArrangement = Arrangement.spacedBy(SETTING_ROW_SPACING),
            content = rows,
        )
    }
}

/** One setting: its name on the left, [control] on the right. */
@Composable
internal fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    control: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(SETTING_ROW_HEIGHT).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SettingText(label, PANEL_TEXT)
        Row(verticalAlignment = Alignment.CenterVertically, content = control)
    }
}

/**
 * A setting that is on or off: the whole row is the target — the switch alone would be small to
 * aim at with a ray — and the switch shows the state.
 */
@Composable
internal fun SwitchSettingRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    SettingRow(
        label = label,
        modifier =
            Modifier.offset(z = CONTROL_Z_OFFSET)
                .clip(SETTING_ROW_SHAPE)
                .background(PANEL_WELL)
                .spatialHoverEffect()
                .toggleable(
                    value = checked,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .controllerHapticFeedback(interactionSource = interactionSource),
    ) {
        PanelSwitch(checked)
    }
}

/**
 * A setting that opens something: its name on the left, [action] in gold on the right. The whole row
 * is the target, like a switch row.
 */
@Composable
internal fun ActionSettingRow(label: String, action: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    SettingRow(
        label = label,
        modifier =
            Modifier.offset(z = CONTROL_Z_OFFSET)
                .clip(SETTING_ROW_SHAPE)
                .background(PANEL_WELL)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource),
    ) {
        SettingText(action, PANEL_GOLD)
    }
}

/** The language row: its name, then one choice per language, each in its own script. */
@Composable
internal fun LanguageSettingRow(label: String, choices: @Composable RowScope.() -> Unit) {
    SettingRow(
        label = label,
        modifier =
            Modifier.clip(SETTING_ROW_SHAPE)
                .background(PANEL_WELL),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = choices)
    }
}

private val CHOICE_SHAPE = RoundedCornerShape(8.dp)

/** An unselected language: the edge tone as a fill, so it reads as a button on the row. */
private val CHOICE_FILL = PANEL_EDGE

/**
 * One language to pick: gold when it is the current one. [language] sets its type, so "中文" is
 * always drawn in the Chinese font, whatever the app's language.
 */
@Composable
internal fun LanguageChoice(
    text: String,
    language: AppLanguage,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) PANEL_GOLD else CHOICE_FILL, label = "choice-fill")
    val ink by animateColorAsState(if (selected) PANEL_ON_GOLD else PANEL_TEXT, label = "choice-ink")
    Box(
        modifier =
            Modifier.offset(z = CONTROL_Z_OFFSET)
                .height(34.dp)
                .width(86.dp)
                .clip(CHOICE_SHAPE)
                .background(fill)
                .spatialHoverEffect()
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onSelect,
                )
                .controllerHapticFeedback(interactionSource = interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        SettingText(text, ink, fontLanguage = language, size = 15.sp)
    }
}

@Composable
private fun SettingText(
    text: String,
    color: Color,
    fontLanguage: AppLanguage = AppSettings.language,
    size: TextUnit = SETTING_TEXT_SIZE,
) {
    Text(
        text = text,
        color = color,
        fontFamily = bodyFontFamily(fontLanguage),
        fontWeight = FontWeight.Medium,
        fontSize = size,
        lineHeight = size * 1.2f,
        maxLines = 1,
    )
}

private val SWITCH_WIDTH = 48.dp
private val SWITCH_HEIGHT = 28.dp
private val SWITCH_KNOB = 22.dp

private val SWITCH_TRACK_OFF = Color(0xFF45306E)

/** A switch, drawn: gold with its knob right when on, dim with its knob left when off. Shows only. */
@Composable
private fun PanelSwitch(checked: Boolean) {
    val knobX by
        animateDpAsState(
            if (checked) SWITCH_WIDTH - SWITCH_KNOB - 3.dp else 3.dp,
            label = "switch-knob",
        )
    val track by animateColorAsState(if (checked) PANEL_GOLD else SWITCH_TRACK_OFF, label = "switch-track")
    val knob by animateColorAsState(if (checked) PANEL_ON_GOLD else PANEL_ORNAMENT, label = "switch-knob-color")
    Box(
        modifier =
            Modifier.size(SWITCH_WIDTH, SWITCH_HEIGHT)
                .clip(CircleShape)
                .background(track)
    ) {
        Box(
            modifier =
                Modifier.offset(x = knobX, y = (SWITCH_HEIGHT - SWITCH_KNOB) / 2)
                    .size(SWITCH_KNOB)
                    .clip(CircleShape)
                    .background(knob)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Hints — a short how-to, stood by what it explains
// ---------------------------------------------------------------------------------------------

/** A hint's width; its height follows the text, so a translation that runs longer just wraps. */
internal val HINT_WIDTH = 240.dp

/** Room round the card for its glow — smaller than a panel's: a hint is secondary. */
private val HINT_GLOW_MARGIN = 14.dp
private val HINT_GLOW_BLUR = 8.dp
/** The panels' own corner, so hints and panels read as one family. */
private val HINT_CORNER = PANEL_CORNER

/** How far the gold rule stops short of the card's top and bottom. */
private val HINT_ACCENT_INSET = 10.dp
private val HINT_ACCENT_WIDTH = 3.dp
private val HINT_PADDING_START = 14.dp
private val HINT_PADDING_VERTICAL = 12.dp
private val HINT_PADDING_END = 6.dp
private val HINT_CLOSE_SIZE = 32.dp
private val HINT_TEXT_SIZE = 15.sp

/**
 * A how-to hint: one sentence beside a gold accent rule, and a × to close it — the panels' card,
 * smaller and quieter, with a soft glow and no brackets, so it reads as a note, not a panel.
 */
@Composable
internal fun HintCard(text: String, closeDescription: String, onClose: () -> Unit) {
    val shape = RoundedCornerShape(HINT_CORNER)
    Box(
        modifier =
            Modifier.width(HINT_WIDTH + HINT_GLOW_MARGIN * 2)
                .drawBehind {
                    val margin = HINT_GLOW_MARGIN.toPx()
                    val corner = HINT_CORNER.toPx()
                    val paint =
                        android.graphics.Paint().apply {
                            isAntiAlias = true
                            color = PANEL_GLOW.copy(alpha = 0.55f).toArgb()
                            maskFilter = BlurMaskFilter(HINT_GLOW_BLUR.toPx(), BlurMaskFilter.Blur.NORMAL)
                        }
                    drawIntoCanvas {
                        it.nativeCanvas.drawRoundRect(
                            margin, margin, size.width - margin, size.height - margin, corner, corner, paint,
                        )
                    }
                }
                .padding(HINT_GLOW_MARGIN)
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(PANEL_FILL_TOP, PANEL_FILL_BOTTOM)))
                    .drawBehind {
                        // The gold rule down the left edge, inset from the corners.
                        val inset = HINT_ACCENT_INSET.toPx()
                        drawLine(
                            PANEL_GOLD,
                            Offset(HINT_PADDING_START.toPx() / 2, inset),
                            Offset(HINT_PADDING_START.toPx() / 2, size.height - inset),
                            HINT_ACCENT_WIDTH.toPx(),
                            StrokeCap.Round,
                        )
                    }
                    .padding(
                        start = HINT_PADDING_START + HINT_ACCENT_WIDTH,
                        end = HINT_PADDING_END,
                        top = HINT_PADDING_VERTICAL,
                        bottom = HINT_PADDING_VERTICAL,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
                color = PANEL_TEXT,
                fontFamily = bodyFontFamily(AppSettings.language),
                fontWeight = FontWeight.Medium,
                fontSize = HINT_TEXT_SIZE,
                lineHeight = HINT_TEXT_SIZE * 1.35f,
                // Balanced lines: a two-line hint splits evenly, never leaving one word alone.
                style = TextStyle(lineBreak = LineBreak.Heading),
            )
            PanelIconButton(
                icon = PanelIcon.Close,
                contentDescription = closeDescription,
                onClick = onClose,
                size = HINT_CLOSE_SIZE,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Icon buttons — settings and close
// ---------------------------------------------------------------------------------------------

internal enum class PanelIcon { Settings, Close }

/** Big enough to aim at with a ray; the icon itself is smaller. */
private val PANEL_ICON_BUTTON_SIZE = 40.dp
private val PANEL_ICON_SIZE = 20.dp

/** A round button carrying [icon], with the hover highlight, press glow and haptics. */
@Composable
internal fun PanelIconButton(
    icon: PanelIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = PANEL_ICON_BUTTON_SIZE,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .offset(z = CONTROL_Z_OFFSET)
                .size(size)
                .clip(CircleShape)
                .background(PANEL_ICON.copy(alpha = 0.08f))
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        PanelIconGlyph(icon, size * (PANEL_ICON_SIZE / PANEL_ICON_BUTTON_SIZE))
    }
}

/** [icon], drawn [size] square in the panels' icon colour. */
@Composable
private fun PanelIconGlyph(icon: PanelIcon, size: Dp) {
    // Offscreen, so the gear's hole is cut through the icon alone, not through what is behind it.
    Canvas(Modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        when (icon) {
            PanelIcon.Settings -> drawGear()
            PanelIcon.Close -> drawCross()
        }
    }
}

/** A cog: eight teeth round a ring. */
private fun DrawScope.drawGear() {
    val r = size.minDimension / 2
    val tooth = Size(r * 0.38f, r * 0.42f)
    repeat(8) { i ->
        rotate(i * 45f) {
            drawRoundRect(
                PANEL_ICON,
                topLeft = Offset(center.x - tooth.width / 2, center.y - r),
                size = tooth,
                cornerRadius = CornerRadius(tooth.width * 0.25f),
            )
        }
    }
    drawCircle(PANEL_ICON, radius = r * 0.72f)
    // The hole, cut through to what is behind.
    drawCircle(Color.Black, radius = r * 0.3f, blendMode = BlendMode.Clear)
}

/** An ×. */
private fun DrawScope.drawCross() {
    val inset = size.minDimension * 0.15f
    val stroke = size.minDimension * 0.12f
    drawLine(PANEL_ICON, Offset(inset, inset), Offset(size.width - inset, size.height - inset), stroke, StrokeCap.Round)
    drawLine(PANEL_ICON, Offset(size.width - inset, inset), Offset(inset, size.height - inset), stroke, StrokeCap.Round)
}

// ---------------------------------------------------------------------------------------------
// The fortune's message — ink on paper, not a panel
// ---------------------------------------------------------------------------------------------

/**
 * The size of the message's panel, in meters: a little inside the open paper (~15 × 4.5 cm) so the
 * writing keeps a margin from the edges on every one of the four models.
 */
internal const val FORTUNE_LABEL_WIDTH_METERS = 0.13f
internal const val FORTUNE_LABEL_HEIGHT_METERS = 0.035f

/** Dark brown ink: reads on the cream paper without the harshness of pure black. */
internal val FORTUNE_LABEL_COLOR = Color(0xFF673616)

/** How long the message takes to fade in once the paper is open. */
internal const val FORTUNE_REVEAL_MILLIS = 800

/**
 * The *largest* line height, as a fraction of the panel's height: the size a short message is set
 * at. A longer one is shrunk to fit — see [FORTUNE_LABEL_MIN_SCALE].
 *
 * Larger in Chinese: a character carries far more strokes than a capital letter, and a translated
 * message is a fraction of the English one's length, so it has the room.
 */
private const val FORTUNE_LABEL_LINE_FRACTION = 0.25f
private const val FORTUNE_LABEL_LINE_FRACTION_CHINESE = 0.38f

/** Line height relative to the font size, so the spacing shrinks along with the type. */
private val FORTUNE_LABEL_LINE_HEIGHT = 1.25.em

/**
 * How far a long message may shrink, as a fraction of the largest size. Below this the writing gets
 * hard to read on a 15 cm paper; a message that still does not fit gets clipped and needs shortening.
 */
private const val FORTUNE_LABEL_MIN_SCALE = 0.5f

/**
 * The fortune's message, printed on the paper.
 *
 * No glass, no shadow: it is meant to read as ink on the paper, not as a panel floating over it.
 *
 * The type is sized from the panel it lands in rather than from a fixed sp value. The panel is
 * declared in meters, and how many dp that works out to depends on the display — measuring it here is
 * what keeps the writing the same size *relative to the paper* wherever it runs.
 *
 * `autoSize` then picks the largest size, up to that one, at which the whole message fits inside the
 * panel, so a long fortune shrinks instead of being cut off. It sets the font size itself, which is
 * why the style carries no `fontSize` and the line height is relative ([FORTUNE_LABEL_LINE_HEIGHT]).
 *
 * [alpha] is the reveal: 0 hides the message while the paper is still folded, 1 shows it. [burn] is
 * the message burning away as the fortune is thrown out: 0 untouched, 1 gone — see [burnAway].
 */
@Composable
internal fun FortuneLabel(text: String, alpha: Float, burn: Float = 0f) {
    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize()
                // Offscreen, so [burnAway]'s blend modes act on the writing alone, not on what is
                // behind the panel.
                .graphicsLayer {
                    this.alpha = alpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .burnAway(burn),
        contentAlignment = Alignment.Center,
    ) {
        val language = AppSettings.language
        val lineFraction =
            if (language == AppLanguage.Chinese) FORTUNE_LABEL_LINE_FRACTION_CHINESE
            else FORTUNE_LABEL_LINE_FRACTION
        val maxLineHeight = maxHeight * lineFraction
        val maxFontSize =
            with(LocalDensity.current) { (maxLineHeight / FORTUNE_LABEL_LINE_HEIGHT.value).toSp() }
        Text(
            text = text,
            style = PicoTheme.typography.bodyLarge.copy(lineHeight = FORTUNE_LABEL_LINE_HEIGHT),
            fontFamily = bodyFontFamily(language),
            color = FORTUNE_LABEL_COLOR,
            textAlign = TextAlign.Center,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = maxFontSize * FORTUNE_LABEL_MIN_SCALE,
                    maxFontSize = maxFontSize,
                ),
        )
    }
}

/** The writing just ahead of the burn front, charred before it goes. */
private val FORTUNE_BURN_CHAR_COLOR = Color(0xFF2A1408)

/** The writing right at the burn front, glowing like an ember. */
private val FORTUNE_BURN_EMBER_COLOR = Color(0xFFFF7A1A)

/** How far ahead of the front the writing is charred, as a fraction of the panel's width. */
private const val FORTUNE_BURN_CHAR_FRACTION = 0.12f

/** How far ahead of the front the writing glows, as a fraction of the panel's width. */
private const val FORTUNE_BURN_EMBER_FRACTION = 0.04f

/** How ragged the front is: how far it wanders either way, as a fraction of the panel's width. */
private const val FORTUNE_BURN_RAGGED_FRACTION = 0.05f

/**
 * Burns the content away from left to right as [progress] goes from 0 to 1.
 *
 * The front is a ragged vertical line sweeping across. Behind it the writing is gone; right at it the
 * writing glows ember-orange, and a little further ahead it is charred dark — so it reads as paper
 * catching, not as a wipe. All three are painted onto the writing alone (`SrcAtop`, `Clear`), which
 * is why the layer has to be offscreen. At 0 it draws nothing extra.
 */
private fun Modifier.burnAway(progress: Float): Modifier =
    if (progress <= 0f) this
    else
        drawWithContent {
            drawContent()
            val width = size.width
            val ragged = width * FORTUNE_BURN_RAGGED_FRACTION
            val char = width * FORTUNE_BURN_CHAR_FRACTION
            // From just before the left edge — nothing burnt yet — to past the right one.
            val front = -(char + ragged) + (width + char + 2 * ragged) * progress
            drawPath(burnt(front + char, ragged), FORTUNE_BURN_CHAR_COLOR, blendMode = BlendMode.SrcAtop)
            drawPath(
                burnt(front + width * FORTUNE_BURN_EMBER_FRACTION, ragged),
                FORTUNE_BURN_EMBER_COLOR,
                blendMode = BlendMode.SrcAtop,
            )
            drawPath(burnt(front, ragged), Color.Black, blendMode = BlendMode.Clear)
        }

/**
 * Everything left of a ragged front at [front], in pixels. The edge wanders by up to [ragged] either
 * way, in a fixed pattern of waves, so the char, the glow and the hole all share one shape.
 */
private fun DrawScope.burnt(front: Float, ragged: Float): Path {
    val height = size.height
    val steps = 24
    return Path().apply {
        moveTo(0f, 0f)
        for (i in 0..steps) {
            val y = height * i / steps
            val t = i.toFloat() / steps * 2f * Math.PI.toFloat()
            val wander = 0.6f * kotlin.math.sin(3f * t) + 0.4f * kotlin.math.sin(7f * t + 1.3f)
            lineTo(front + ragged * wander, y)
        }
        lineTo(0f, height)
        close()
    }
}
