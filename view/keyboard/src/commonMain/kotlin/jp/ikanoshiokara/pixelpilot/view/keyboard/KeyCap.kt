package jp.ikanoshiokara.pixelpilot.view.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.ikanoshiokara.pixelpilot.view.common.PixelPilotColors

/** キーの見た目の強調。 */
internal enum class KeyTone {
    /** 文字キー。 */
    NORMAL,

    /** 特殊キー・切り替えのキー(地の色を変える)。 */
    FUNCTION,

    /** オン(次のキーまで)。アクセントの枠と文字。 */
    LATCHED,

    /** オン(固定)。アクセントの地。 */
    LOCKED,
}

/**
 * 1 つのキーの見た目。ジェスチャーは [HoldKey]・[TapKey] が [modifier] で付ける。
 *
 * @param label 刻印。
 * @param subLabel 刻印の左上に小さく出す文字(Shift ありで入力される文字など)。
 * @param description 読み上げの文言。刻印が記号だけのキーで指定する。
 * @param state 読み上げの状態(修飾キーのオン / オフなど)。
 * @param led LED の表示(Caps Lock)。null は LED の無いキー。
 * @param pressed 指が触れている。押した見た目にする。
 */
@Composable
internal fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    description: String? = null,
    state: String? = null,
    tone: KeyTone = KeyTone.NORMAL,
    led: Boolean? = null,
    pressed: Boolean = false,
    fontSize: TextUnit = 16.sp,
) {
    val shape = RoundedCornerShape(8.dp)
    val background = when {
        pressed -> PixelPilotColors.Outline
        tone == KeyTone.LOCKED -> PixelPilotColors.Accent
        tone == KeyTone.NORMAL -> PixelPilotColors.SurfaceRaised
        else -> PixelPilotColors.Surface
    }
    val textColor = when (tone) {
        KeyTone.LOCKED -> if (pressed) PixelPilotColors.OnSurface else PixelPilotColors.OnAccent
        KeyTone.LATCHED -> PixelPilotColors.Accent
        else -> PixelPilotColors.OnSurface
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(2.dp)
            .background(background, shape)
            .then(if (tone == KeyTone.LATCHED) Modifier.border(1.5.dp, PixelPilotColors.Accent, shape) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description ?: label
                role = Role.Button
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        if (subLabel != null) {
            Text(
                text = subLabel,
                fontSize = 9.sp,
                color = PixelPilotColors.OnSurfaceMuted,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp),
            )
        }
        Text(text = label, fontSize = fontSize, color = textColor, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        if (led != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(6.dp)
                    .background(if (led) PixelPilotColors.StatusConnected else Color.Transparent, CircleShape)
                    .border(1.dp, if (led) PixelPilotColors.StatusConnected else PixelPilotColors.Outline, CircleShape),
            )
        }
    }
}

/**
 * 押したままにするキー。指が触れたら [usage] を押し、離れたら離す。
 * 押下と解放を分けて送るので、押しっぱなしでホストのキーリピートが効く。
 */
@Composable
internal fun HoldKey(
    usage: Int,
    label: String,
    controller: KeyboardController,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    description: String? = null,
    state: String? = null,
    tone: KeyTone = KeyTone.NORMAL,
    led: Boolean? = null,
    fontSize: TextUnit = 16.sp,
) {
    var pressed by remember { mutableStateOf(false) }
    KeyCap(
        label = label,
        subLabel = subLabel,
        description = description,
        state = state,
        tone = tone,
        led = led,
        pressed = pressed,
        fontSize = fontSize,
        modifier = modifier.pointerInput(usage, controller) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    controller.press(usage)
                    try {
                        tryAwaitRelease()
                    } finally {
                        // 指がキーの外へずれて取り消されたときや、画面から外れたときも離す(押されたままにならないように)
                        controller.release(usage)
                        pressed = false
                    }
                },
            )
        },
    )
}

/** タップで [onTap]、長押しで [onLongPress] を呼ぶキー(記号、修飾キー、配列の切り替えなど)。 */
@Composable
internal fun TapKey(
    label: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    description: String? = null,
    state: String? = null,
    tone: KeyTone = KeyTone.NORMAL,
    fontSize: TextUnit = 16.sp,
) {
    var pressed by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    KeyCap(
        label = label,
        description = description,
        state = state,
        tone = tone,
        pressed = pressed,
        fontSize = fontSize,
        modifier = modifier.pointerInput(onLongPress != null) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                },
                onTap = { tap() },
                onLongPress = if (onLongPress != null) ({ longPress?.invoke() }) else null,
            )
        },
    )
}
