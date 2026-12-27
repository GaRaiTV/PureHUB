package local.purehub.app
import androidx.core.content.edit

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

class Words(private val russian:String,private val english:String=russian,private val turkish:String=russian) {
    val value get()=loc(russian,english,turkish)
}

enum class Language(val code:String,val title:String) {
    RU("ru","Русский"), EN("en","English"), TR("tr","Türkçe")
}
@Volatile var language=Language.RU
val appLocale:Locale get()=when(language) {
    Language.RU -> Locale.forLanguageTag("ru-RU")
    Language.EN -> Locale.UK
    Language.TR -> Locale.forLanguageTag("tr-TR")
}
fun loc(r:String,e:String,t:String)=when(language) {
    Language.RU -> r
    Language.EN -> e
    Language.TR -> t
}
fun Context.readLanguage()=Language.entries.find { it.code==devicePrefs.getString("language","ru") } ?: Language.RU

@Composable
fun LanguageOption() {
    var visible by remember { mutableStateOf(false) }
    val context=LocalContext.current
    val host=androidx.activity.compose.LocalActivity.current
    Option(Mark.Globe,loc("Язык","Language","Dil"),language.title,action={visible=true})
    if(visible) AlertDialog(onDismissRequest={visible=false},title={Text(loc("Язык","Language","Dil"))},text={
        Column {
            Language.entries.forEach { lang ->
                TextButton(onClick={
                    visible=false
                    if(lang!=language) {
                        context.devicePrefs.edit { putString("language",lang.code) }
                        language=lang
                        host?.recreate()
                    }
                }) { Text(lang.title) }
            }
        }
    },confirmButton={TextButton(onClick={visible=false}) { Text(loc("Закрыть","Close","Kapat")) }})
}
