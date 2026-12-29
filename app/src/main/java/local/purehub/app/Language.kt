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
private const val SYSTEM="system"
fun Context.readLanguage():Language {
    // Builds up to 13 implicitly used Russian when no language key existed.
    // Choose system language only for an installation with no prior data.
    if(!devicePrefs.contains("language")) {
        val old=filesDir.resolve("datastore/purehub.json").isFile
        devicePrefs.edit { putString("language",if(old) "ru" else SYSTEM) }
    }
    val selected=devicePrefs.getString("language",SYSTEM)
    val code=if(selected==SYSTEM) resources.configuration.locales[0].language else selected
    return Language.entries.find { it.code==code } ?: Language.EN
}

@Composable
fun LanguageOption() {
    var visible by remember { mutableStateOf(false) }
    val context=LocalContext.current
    val host=androidx.activity.compose.LocalActivity.current
    val automatic=loc("Как в системе","System","Sistem")
    Option(Mark.Globe,loc("Язык","Language","Dil"),if(context.devicePrefs.getString("language",SYSTEM)==SYSTEM) automatic else language.title,action={visible=true})
    if(visible) AlertDialog(onDismissRequest={visible=false},title={Text(loc("Язык","Language","Dil"))},text={
        Column {
            TextButton(onClick={
                visible=false
                context.devicePrefs.edit { putString("language",SYSTEM) }
                host?.recreate()
            }) { Text(automatic) }
            Language.entries.forEach { lang ->
                TextButton(onClick={
                    visible=false
                    if(lang.code!=context.devicePrefs.getString("language",SYSTEM)) {
                        context.devicePrefs.edit { putString("language",lang.code) }
                        language=lang
                        host?.recreate()
                    }
                }) { Text(lang.title) }
            }
        }
    },confirmButton={TextButton(onClick={visible=false}) { Text(loc("Закрыть","Close","Kapat")) }})
}
