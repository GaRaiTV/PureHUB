package local.purehub.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

enum class Mark(val svg: String) {
    Book("M12 6 Q7 3 2 5 V20 Q7 18 12 21 Q17 18 22 20 V5 Q17 3 12 6 V21"),
    Dumbbell("M2 10 V14 M5 6 H8 V18 H5 Z M16 6 H19 V18 H16 Z M8 12 H16 M22 10 V14"),
    Leaf("M4 20 L15 9 M6 18 C-2 5 14 6 21 3 C21 18 15 22 6 18 Z"),
    Music("M9 17 V6 L20 3 V14 M9 17 A3.5 3 0 1 1 2 17 A3.5 3 0 1 1 9 17 M20 14 A3.5 3 0 1 1 13 14 A3.5 3 0 1 1 20 14"),
    Walk("M16 4 A2 2 0 1 1 12 4 A2 2 0 1 1 16 4 M5 13 L7 9 L12 8 L16 12 L20 12 M12 8 L10 14 L15 17 L17 22 M10 14 L8 19 L4 21"),
    Mountain("M2 20 L10 4 L18 20 Z M13 10 L16 7 L22 20 H18 M7 10 L10 12 L13 10"),
    Apple("M12 8 C1 1 1 19 8 21 Q12 19 16 21 C23 19 23 1 12 8 M12 8 Q11 2 7 3 M13 5 Q14 2 18 2 Q17 5 13 5"),
    Bed("M2 5 V20 M22 20 V11 Q22 8 19 8 H11 V15 M2 15 H22 M9 10 A2.5 2.5 0 1 1 4 10 A2.5 2.5 0 1 1 9 10"),
    Game("M7 6 H17 Q21 6 22 17 Q22 21 18 18 L15 15 H9 L6 18 Q2 21 2 17 Q3 6 7 6 Z M6 11 H10 M8 9 V13 M15 12 H15.2 M17 10 H17.2"),
    Smile("M22 12 A10 10 0 1 1 2 12 A10 10 0 1 1 22 12 M8 10 V9 M16 10 V9 M8 15 Q12 19 16 15"),
    Lotus("M12 20 Q4 12 12 3 Q20 12 12 20 M12 20 Q2 20 2 9 Q6 10 8 12 M12 20 Q22 20 22 9 Q18 10 16 12"),
    Chart("M3 3 V21 H21 M8 16 V11 M13 16 V5 M18 16 V8"),
    Share("M9 12 A3 3 0 1 0 3 12 A3 3 0 1 0 9 12 M21 5 A3 3 0 1 0 15 5 A3 3 0 1 0 21 5 M21 19 A3 3 0 1 0 15 19 A3 3 0 1 0 21 19 M9 11 L15 6 M9 13 L15 18"),
    Lock("M6 10 H18 Q20 10 20 12 V19 Q20 21 18 21 H6 Q4 21 4 19 V12 Q4 10 6 10 M7 10 V7 A5 5 0 0 1 17 7 V10 M12 14 V17"),
    Globe("M22 12 A10 10 0 1 1 2 12 A10 10 0 1 1 22 12 M2 12 H22 M12 2 Q3 12 12 22 Q21 12 12 2"),
    Tea("M3 6 H17 V13 Q17 18 12 18 H8 Q3 18 3 13 Z M17 7 H19 A3 3 0 0 1 19 13 H17 M3 21 H18 M8 2 V3 M12 2 V3"),
    Target("M22 12 A10 10 0 1 1 12 2 A10 10 0 0 1 22 12 M17 12 A5 5 0 1 1 12 7 A5 5 0 0 1 17 12 M12 11.6 V12.4"),
    Wallet("M4 6 H19 Q22 6 22 9 V18 Q22 21 19 21 H5 Q2 21 2 18 V6 Q2 4 5 4 L17 2 V6 M22 11 H17 A2.5 2.5 0 0 0 17 16 H22"),
    Note("M12 3 H5 Q3 3 3 5 V19 Q3 21 5 21 H19 Q21 21 21 19 V12 M9 15 L10 11 L19 2 L22 5 L13 14 Z"),
    Palette("M12 2A10 10 0 1 0 12 22 Q16 22 14 18 Q13 15 16 15 H18 Q23 15 22 10 Q20 2 12 2 Z M6 12 H6.4 M8 7 H8.4 M13 6 H13.4 M17 9 H17.4"),
    Grip("M4 7H20 M4 12H20 M4 17H20"),
    Heart("M12 21 L3.5 12 A5.6 5.6 0 1 1 12 5 A5.6 5.6 0 1 1 20.5 12 Z"),
    Bolt("M14 2 L4 14 H11 L10 22 L20 10 H13 Z"),
    Drop("M12 2 Q19 10 19 15 A7 7 0 0 1 5 15 Q5 10 12 2 Z"),
    Plus("M4 12H20 M12 4V20"),
    Refresh("M20 10A8 8 0 1 0 19 16 M20 4V10H14"),
    Timer("M12 6A8 8 0 1 0 12 22A8 8 0 0 0 12 6 M9 2H15 M12 2V6 M18 8L20 6 M12 14L15 10"),
    Info("M12 2 A10 10 0 1 1 12 22 A10 10 0 1 1 12 2 M12 11 V17 M12 7 V7.3"),
    Code("M7 7L2 12L7 17 M17 7L22 12L17 17 M14 4L10 20"),
    Mail("M2 5H22V19H2Z M2 6L12 13L22 6"),
    Widget("M3 3H10V10H3Z M14 3H21V10H14Z M3 14H10V21H3Z M14 14H21V21H14Z"),
    Export("M12 16 V3 M7 8 L12 3 L17 8 M4 14 V21 H20 V14"),
    Import("M12 3 V16 M7 11 L12 16 L17 11 M4 14 V21 H20 V14"),
    Home("M3 10 L12 2 L21 10 V21 H15 V14 H9 V21 H3 Z"),
    Cup("M6 3 H18 Q18 15 12 15 Q6 15 6 3 Z M6 5 H2 Q2 12 8 12 M18 5 H22 Q22 12 16 12 M12 15 V19 M7 22 Q7 19 12 19 Q17 19 17 22 Z"),
    Gear("M10 2 H14 L15 5 L17 6 L20 5 L22 9 L20 11 V13 L22 15 L20 19 L17 18 L15 19 L14 22 H10 L9 19 L7 18 L4 19 L2 15 L4 13 V11 L2 9 L4 5 L7 6 L9 5 Z M15.5 12 A3.5 3.5 0 1 0 8.5 12 A3.5 3.5 0 1 0 15.5 12"),
    Bell("M9 18 H4 Q2 18 4 15 Q6 13 6 9 Q6 3 12 3 Q18 3 18 9 Q18 13 20 15 Q22 18 20 18 Z M9.5 18 Q10 24 14 21 L14.5 18 M12 1 V3"),
    Calendar("M5 4 H19 Q22 4 22 7 V18 Q22 21 19 21 H5 Q2 21 2 18 V7 Q2 4 5 4 Z M2 9 H22 M7 2 V6 M17 2 V6 M7 13 H7.4 M12 13 H12.4 M17 13 H17.4 M7 17 H7.4 M12 17 H12.4"),
    Right("M9 5 L16 12 L9 19"),
    Check("M4 12 L10 18 L20 6"),
    Down("M5 9 L12 16 L19 9"),
    Sun("M1 20 H23 M5 20 A7 7 0 0 1 19 20 M12 4 V8 M2 11 L4 13 M20 13 L22 11 M6 6 L8 9 M16 9 L18 6"),
    Sprout("M5 22 Q12 16 19 22 M12 19 V13 Q12 4 22 3 Q22 12 12 12 Q2 12 2 5 Q12 5 12 13"),
    Star("M12 2 L15.1 8.5 L22.5 9.5 L17 14.5 L18.4 22 L12 18.3 L5.6 22 L7 14.5 L1.5 9.5 L8.9 8.5 Z"),
    Medal("M9 11 L4 2 H20 L15 11 M9 2 L13 10 M15 2 L12 7 M18 16 A6 6 0 1 1 6 16 A6 6 0 1 1 18 16 M12 13.5 L12.8 15.3 L14.6 15.5 L13.2 16.8 L13.5 18.5 L12 17.6 L10.5 18.5 L10.8 16.8 L9.4 15.5 L11.2 15.3 Z"),
    Gem("M1 9 L6 3 H18 L23 9 L12 22 Z M1 9 H23 M6 3 L9 9 L12 3 L15 9 L18 3 M9 9 L12 22 L15 9"),
    Laurels("M8 6 H16 Q16 15 12 15 Q8 15 8 6 Z M8 8 H6 Q6 12 9 12 M16 8 H18 Q18 12 15 12 M12 15 V18 M9 18 H15 M8 21 Q0 17 3 6 M16 21 Q24 17 21 6 M3 9 L5 5 M21 9 L19 5 M3 15 L1 12 M21 15 L23 12 M5 18 L1 17 M19 18 L23 17"),
    Crown("M2 6 L7 11 L12 3 L17 11 L22 6 L19 18 H5 Z M5 21 H19"),
    Glass("M4 3 H20 V7 A8 8 0 1 1 4 7 Z M12 15 V22 M8 22 H16"),
    Smoke("M2 16 H22 V21 H2 Z M18 16 V21 M18 13 C21 9 11 8 16 3 M22 13 Q23 10 21 8 Q18 6 20 4"),
    Cake("M4 13 C0 12 1 6 6 6 C7 0 17 0 18 6 C23 6 24 12 20 13 Z M4 13 L6 22 H18 L20 13 M9 15 L10 20 M15 15 L14 20"),
    Moon("M10 2 A10 10 0 1 0 22 14 A10 10 0 0 1 10 2 Z"),
    Watch("M22 12 A10 10 0 1 1 2 12 A10 10 0 1 1 22 12 M12 6 V12 L16 15"),
    Phone("M8 2 H16 Q18 2 18 4 V20 Q18 22 16 22 H8 Q6 22 6 20 V4 Q6 2 8 2 Z M2 7 L3 10 L1 14 L3 17 M22 7 L21 10 L23 14 L21 17"),
    Back("M11 5 L4 12 L11 19 M4 12 H21")
}

val Kind.mark get() = when (this) {
    Kind.Alcohol -> Mark.Glass
    Kind.Smoke -> Mark.Smoke
    Kind.Sugar -> Mark.Cake
}
val Habit.mark get() = if (style.symbol==Symbol.Default) kind?.mark ?: Mark.Star else Mark.valueOf(style.symbol.name)
val LocalAppearance = staticCompositionLocalOf { Appearance() }
val LocalAmoled = staticCompositionLocalOf { false }
val RingTone.tint @Composable get() = Color(if (ink.luminance()>.5f) dark else light)
val Habit.tint @Composable get() = style.tone.tint
val badges = listOf(Mark.Sprout, Mark.Sun, Mark.Star, Mark.Medal, Mark.Gem, Mark.Laurels, Mark.Crown)

@Composable
fun Glyph(mark: Mark, size: Dp = 24.dp, tint: Color = LocalContentColor.current, filled: Boolean = false, modifier: Modifier = Modifier) {
    val path = remember(mark) { PathParser().parsePathString(mark.svg).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (filled) drawPath(path, tint)
            drawPath(path, tint, style = Stroke(if (size > 30.dp) 1.25f else 1.65f,
                cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// The title already names the counter for TalkBack. Keep the icon decorative.
@Composable
fun HabitSymbol(h: Habit, size: Dp = 21.dp, gap: Dp = 8.dp) {
    Glyph(h.mark, size, h.tint, modifier=Modifier.testTag("habit-icon-${h.id}-${h.mark.name}"))
    Spacer(Modifier.width(gap))
}

@Composable
fun HabitTitle(h: Habit, text: String = h.label, color: Color = ink,
               size: TextUnit = 17.sp, weight: FontWeight = FontWeight.Medium) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        HabitSymbol(h)
        Text(text, color=color, fontSize=size, fontWeight=weight, lineHeight=size*1.23f)
    }
}

private val LocalTap = staticCompositionLocalOf<() -> Unit> { {} }
@Composable fun pulse(): () -> Unit = LocalTap.current
val ink @Composable get() = MaterialTheme.colorScheme.onSurface
val secondary @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val accent @Composable get() = MaterialTheme.colorScheme.primary
val lime @Composable get() = MaterialTheme.colorScheme.tertiary
val plate @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val track @Composable get() = MaterialTheme.colorScheme.outlineVariant

@Composable
fun PureHUBTheme(dark: Boolean, haptic: Boolean, amoled: Boolean = false, appearance: Appearance = Appearance(), regularFeedback: Boolean = false, content: @Composable () -> Unit) {
    val palette=remember(dark,amoled,appearance.neutral,appearance.tint) {
        glassColors(appearance,dark,amoled)
    }
    val scheme = if (appearance.darkScene(dark)) darkColorScheme(
        primary = if(appearance.glass) Color(0xFF72B4FF) else Color(0xFF368DFF), onPrimary = Color.Black, background = Color.Black,
        onBackground = Color.White, surface = Color.Black, onSurface = Color.White,
        surfaceVariant = if (amoled) Color.Black else Color(0xFF141416), onSurfaceVariant = Color(0xFFCECED4),
        outlineVariant = Color(0xFF303034), tertiary = Color(0xFF77FA00)
    ) else lightColorScheme(
        primary = if(appearance.glass) Color(0xFF0056CA) else Color(0xFF0468F6), onPrimary = Color.White, background = Color.White,
        onBackground = Color(0xFF09090B), surface = Color.White, onSurface = Color(0xFF08080A),
        surfaceVariant = Color(0xFFF6F6F9), onSurfaceVariant = if(appearance.glass) Color(0xFF383B44) else Color(0xFF53535B),
        outlineVariant = Color(0xFFEBEBEF), tertiary = Color(0xFF44C900)
    )
    val tap = rememberSoftTap(haptic, regularFeedback)
    val glass = animatedPalette(palette,appearance,appearance.darkScene(dark))
    CompositionLocalProvider(LocalGlass provides glass, LocalTap provides tap, LocalAppearance provides appearance, LocalAmoled provides amoled) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    val tap = pulse()
    Column(modifier.fillMaxWidth().panelMaterial()
        .then(if (onClick != null) Modifier.clickable(role = Role.Button) { tap(); onClick() } else Modifier),
        content = body)
}

@Composable
fun TopBar(onBell: (() -> Unit)? = null, back: (() -> Unit)? = null, unread: Boolean = false, add: (() -> Unit)? = null) {
    val tap = pulse()
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = loc("Назад","Back","Geri") }) {
            Glyph(Mark.Back)
        }
        Text(stringResource(R.string.app_name), fontSize = 28.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp, modifier = Modifier.weight(1f).padding(start = 4.dp))
        if (add!=null) {
            IconButton(onClick={ tap(); add() },modifier=Modifier.semantics { contentDescription=loc("Новый счётчик","New counter","Yeni sayaç") }) {
                Glyph(Mark.Plus,25.dp)
            }
            Spacer(Modifier.width(6.dp))
        }
        if (onBell != null) {
            Box(Modifier.size(48.dp).then(if (LocalAppearance.current.glass) Modifier.lens(CircleShape) else Modifier.shadow(4.dp, CircleShape).background(plate))
                .clickable(role = Role.Button) { tap(); onBell() }
                .semantics { contentDescription = loc("История уведомлений","Notification history","Bildirim geçmişi") }, contentAlignment = Alignment.Center) {
                Glyph(Mark.Bell, 25.dp)
                if (unread) Box(Modifier.offset(9.dp,(-9).dp).size(10.dp).background(accent,CircleShape)
                    .border(1.dp,plate,CircleShape))
            }
        }
    }
}

@Composable
fun Heading(title: String) = Text(title, fontWeight = FontWeight.Bold, fontSize = 31.sp,
    lineHeight = 37.sp, letterSpacing = (-0.6).sp,
    modifier = Modifier.padding(start = 5.dp, top = 6.dp, bottom = 12.dp).semantics { heading() })

@Composable
fun Section(title: String, habit: Habit? = null) {
    Row(Modifier.padding(start=7.dp,top=15.dp,bottom=8.dp).semantics { heading() },
        verticalAlignment=Alignment.CenterVertically) {
        if(habit!=null) HabitSymbol(habit)
        Text(title, color=secondary, fontSize=17.sp, fontWeight=FontWeight.SemiBold)
    }
}

enum class Tab(private val labelText: Words, val icon: Mark) {
    Home(Words("Главная","Home","Ana sayfa"), Mark.Home),
    Calendar(Words("Календарь","Calendar","Takvim"), Mark.Calendar),
    Awards(Words("Награды","Awards","Ödüller"), Mark.Cup),
    Timer(Words("Таймер","Timer","Zamanlayıcı"), Mark.Timer), Settings(Words("Настройки","Settings","Ayarlar"), Mark.Gear);

    val label get()=labelText.value
}
