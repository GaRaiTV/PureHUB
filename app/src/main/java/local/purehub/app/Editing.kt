package local.purehub.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

/** Small draft values only. Never put the full journal or widget photos into a Bundle. */
@Composable
inline fun <reified T:Any> draft(initial:T):MutableState<T> {
    val codec = remember { Saver<T,String>(
        save={ Json.encodeToString(it) },restore={ Json.decodeFromString<T>(it) }) }
    return rememberSaveable(stateSaver=codec) { mutableStateOf(initial) }
}

class ExitGuard {
    var dirty=false
    var submit:(()->Unit)?=null
    var pending by mutableStateOf<(() -> Unit)?>(null)
    fun leave(action:()->Unit) {
        if (dirty) pending=action else action()
    }
}

val LocalExit = staticCompositionLocalOf { ExitGuard() }

@Composable
fun DiscardPrompt(stay:()->Unit,discard:()->Unit,save:(()->Unit)?=null) {
    AlertDialog(onDismissRequest=stay,
        title={ Text(loc("Выйти без сохранения?","Discard changes?","Kaydetmeden çıkılsın mı?")) },
        text={ Text(loc("Несохранённые изменения будут потеряны.","Your unsaved changes will be lost.","Kaydedilmemiş değişiklikler kaybolacak.")) },
        confirmButton={ Column(horizontalAlignment=Alignment.End) {
            if(save!=null) TextButton(onClick=save) { Text(loc("Сохранить и выйти","Save and exit","Kaydet ve çık")) }
            TextButton(onClick=discard) { Text(loc("Не сохранять","Discard","Kaydetme")) }
        } },
        dismissButton={ TextButton(onClick=stay) { Text(loc("Продолжить правку","Keep editing","Düzenlemeye dön")) } })
}

@Composable
fun GuardHost(exit:ExitGuard,content:@Composable ()->Unit) {
    CompositionLocalProvider(LocalExit provides exit,content=content)
    exit.pending?.let { action ->
        DiscardPrompt({exit.pending=null},{ exit.pending=null; action() },exit.submit?.let { submit ->
            { exit.pending=null;submit();action() }
        })
    }
}

// A single active form owns both the Android back action and tab switches.
@Composable
fun guardedBack(dirty:Boolean,cancel:()->Unit,tabDirty:Boolean=dirty):()->Unit {
    val exit=LocalExit.current
    DisposableEffect(exit) { onDispose { exit.dirty=false;exit.pending=null } }
    SideEffect { exit.dirty=tabDirty }
    val back:()->Unit={ if(dirty) exit.pending=cancel else cancel() }
    BackHandler(onBack=back)
    return back
}

@Composable
fun dialogDismiss(dirty:Boolean,cancel:()->Unit):()->Unit {
    var ask by remember { mutableStateOf(false) }
    if(ask) DiscardPrompt({ask=false},cancel)
    return { if(dirty) ask=true else cancel() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun unobstructedFocus(space:Dp):BringIntoViewSpec {
    val obstructed=with(LocalDensity.current) { space.toPx() }
    val parent=LocalBringIntoViewSpec.current
    return remember(obstructed,parent) {
        object: BringIntoViewSpec {
            override fun calculateScrollDistance(offset:Float,size:Float,containerSize:Float):Float =
                parent.calculateScrollDistance(offset,size,(containerSize-obstructed).coerceAtLeast(1f))
        }
    }
}

// Keep keyboard and accessibility focus above the dock while allowing the
// background to extend to the window edge. The horizontal pager keeps its own width.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeScroll(scroll:ScrollState,content:@Composable BoxScope.()->Unit) {
    val parent=LocalBringIntoViewSpec.current
    val bottom=DockSpace
    CompositionLocalProvider(LocalBringIntoViewSpec provides unobstructedFocus(bottom)) {
        Box(Modifier.fillMaxSize().verticalScroll(tabScroll(scroll)).padding(top=8.dp,bottom=bottom)) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides parent) { content() }
        }
    }
}

// The editor scrolls under both rows of glass. Measure the actions separately
// so large fonts, wrapped labels and the keyboard cannot hide the final field.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FormViewport(actions: @Composable () -> Unit, body: @Composable (Dp) -> Unit) {
    val dock=LocalDockOverlay.current
    val floats=dock>0.dp
    var height by remember { mutableIntStateOf(0) }
    val actionHeight=with(LocalDensity.current) { height.toDp() }
    val space=if(floats) dock+actionHeight+6.dp else 0.dp
    val focus=unobstructedFocus(space)
    Box(Modifier.fillMaxSize()) {
        val edge=if(floats) Modifier.frostedEdge(actionHeight) else Modifier.padding(bottom=actionHeight)
        Box(Modifier.fillMaxSize().then(edge)) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides focus) {
                body(space)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)
            .padding(bottom=if(floats) dock-12.dp else 0.dp)
            .onSizeChanged { height=it.height }) { actions() }
    }
}

@Composable
fun EditActions(enabled:Boolean,cancel:()->Unit,label:String=loc("Сохранить","Save","Kaydet"),apply:()->Unit) {
    val exit=LocalExit.current
    DisposableEffect(exit) { onDispose { exit.submit=null } }
    SideEffect { exit.submit=if(enabled) apply else null }
    val tap=pulse()
    val glass=LocalAppearance.current.glass
    val surface=if(glass) Modifier.lens(CircleShape,dock=true).padding(5.dp) else Modifier
    Row(Modifier.fillMaxWidth().padding(vertical=if(glass) 3.dp else 7.dp).then(surface),
        horizontalArrangement=Arrangement.spacedBy(8.dp), verticalAlignment=Alignment.CenterVertically) {
        TextButton(onClick={tap();cancel()},modifier=Modifier.weight(.85f).heightIn(min=48.dp),
            colors=ButtonDefaults.textButtonColors(containerColor=if(glass) accent.copy(.105f) else androidx.compose.ui.graphics.Color.Transparent),
            contentPadding=PaddingValues(6.dp)) { Text(loc("Отмена","Cancel","İptal")) }
        Button(onClick={tap();apply()},enabled=enabled,modifier=Modifier.weight(1.15f).heightIn(min=48.dp),
            contentPadding=PaddingValues(6.dp)) { Text(label) }
    }
}
