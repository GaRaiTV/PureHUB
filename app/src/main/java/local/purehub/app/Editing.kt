package local.purehub.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
    var pending by mutableStateOf<(() -> Unit)?>(null)
    fun leave(action:()->Unit) {
        if (dirty) pending=action else action()
    }
}

val LocalExit = staticCompositionLocalOf { ExitGuard() }

@Composable
fun DiscardPrompt(stay:()->Unit,discard:()->Unit) {
    AlertDialog(onDismissRequest=stay,
        title={ Text(loc("Выйти без сохранения?","Discard changes?","Kaydetmeden çıkılsın mı?")) },
        text={ Text(loc("Несохранённые изменения будут потеряны.","Your unsaved changes will be lost.","Kaydedilmemiş değişiklikler kaybolacak.")) },
        confirmButton={ TextButton(onClick=discard) { Text(loc("Не сохранять","Discard","Kaydetme")) } },
        dismissButton={ TextButton(onClick=stay) { Text(loc("Продолжить правку","Keep editing","Düzenlemeye dön")) } })
}

@Composable
fun GuardHost(exit:ExitGuard,content:@Composable ()->Unit) {
    CompositionLocalProvider(LocalExit provides exit,content=content)
    exit.pending?.let { action ->
        DiscardPrompt({exit.pending=null}) { exit.pending=null; action() }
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

@Composable
fun EditActions(enabled:Boolean,cancel:()->Unit,label:String=loc("Сохранить","Save","Kaydet"),apply:()->Unit) {
    val tap=pulse()
    Row(Modifier.fillMaxWidth().padding(vertical=7.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TextButton(onClick=cancel,modifier=Modifier.weight(.85f).heightIn(min=48.dp),
            contentPadding=PaddingValues(6.dp)) { Text(loc("Отмена","Cancel","İptal")) }
        Button(onClick={tap();apply()},enabled=enabled,modifier=Modifier.weight(1.15f).heightIn(min=48.dp),
            contentPadding=PaddingValues(6.dp)) { Text(label) }
    }
}
