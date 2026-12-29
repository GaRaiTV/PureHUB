package local.purehub.app
import androidx.core.content.edit

import android.app.job.*
import android.content.*
import androidx.core.net.toUri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*

private const val FOLDER="auto-folder"
private const val LAST="auto-last"
private const val FAILED="auto-error"
private const val JOB=4819
private const val RIGHT=Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
private val writing=Mutex()

fun Context.installBackupJob():Boolean {
    val scheduler=getSystemService(JobScheduler::class.java)
    if(scheduler.getPendingJob(JOB)!=null) return true
    val job=JobInfo.Builder(JOB,ComponentName(this,DailyCopy::class.java))
        .setPersisted(true).setPeriodic(DAY*1000).build()
    return runCatching { scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS }.getOrDefault(false)
}

internal fun Context.stopCopies() {
    getSystemService(JobScheduler::class.java).cancel(JOB)
    val old=devicePrefs.getString(FOLDER,null)
    devicePrefs.edit { remove(FOLDER).remove(FAILED).remove(LAST) }
    if(old!=null) runCatching { contentResolver.releasePersistableUriPermission(old.toUri(),RIGHT) }
}

internal suspend fun HubApp.writeCopy(force:Boolean)=writing.withLock {
    val prefs=devicePrefs
    val key=prefs.getString(FOLDER,null) ?: return@withLock
    val zone=ZoneId.systemDefault()
    val now=clock.instant()
    val day=now.atZone(zone).toLocalDate()
    if(!force && prefs.contains(LAST) && Instant.ofEpochSecond(prefs.getLong(LAST,0)).atZone(zone).toLocalDate()==day) return@withLock
    try {
        val data=Backup.encode(store.data.first())
        val root=key.toUri()
        val dir=DocumentsContract.buildDocumentUriUsingTree(root,DocumentsContract.getTreeDocumentId(root))
        if(prefs.getString(FOLDER,null)!=key) return@withLock
        val dest=checkNotNull(DocumentsContract.createDocument(contentResolver,dir,"application/json",
            "PureHUB-$day-${now.epochSecond}.json"))
        checkNotNull(contentResolver.openOutputStream(dest,"wt")).use { it.write(data) }
        checkNotNull(contentResolver.openInputStream(dest)).use { stream ->
            var pos=0
            val block=ByteArray(8192)
            while(true) {
                val n=stream.read(block)
                if(n<0) break
                check(n>0 && pos+n<=data.size)
                repeat(n) { check(data[pos++]==block[it]) }
            }
            check(pos==data.size)
        }
        if(prefs.getString(FOLDER,null)==key) prefs.edit { putLong(LAST,now.epochSecond).remove(FAILED) }
    } catch(e:CancellationException) { throw e }
    catch(_:Exception) {
        if(prefs.getString(FOLDER,null)==key) prefs.edit { putBoolean(FAILED,true) }
    }
}

class DailyCopy : JobService() {
    private var job:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        val app=application as HubApp
        job=app.io.launch {
            app.writeCopy(false)
            withContext(Dispatchers.Main) { jobFinished(params,false) }
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {
        job?.cancel()
        return devicePrefs.contains(FOLDER)
    }
}

@Composable
fun AutoBackupOption() {
    val app=LocalContext.current.applicationContext as HubApp
    val prefs=app.devicePrefs
    var show by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(prefs.contains(FOLDER)) }
    var last by remember { mutableLongStateOf(prefs.getLong(LAST,0)) }
    var error by remember { mutableStateOf(prefs.getBoolean(FAILED,false)) }
    var busy by remember { mutableStateOf(false) }
    fun reload() {
        enabled=prefs.contains(FOLDER)
        last=prefs.getLong(LAST,0)
        error=prefs.getBoolean(FAILED,false)
    }
    LifecycleResumeEffect(Unit) { reload();onPauseOrDispose {} }
    val scope=rememberCoroutineScope()
    fun runCopy() {
        busy=true
        scope.launch {
            try { withContext(Dispatchers.IO) { app.writeCopy(true) };reload() }
            finally { busy=false }
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if(uri!=null) {
            try {
                app.contentResolver.takePersistableUriPermission(uri,RIGHT)
                prefs.edit { putString(FOLDER,uri.toString()) }
                if(app.installBackupJob()) { enabled=true;runCopy() }
                else { app.stopCopies();error=true }
            } catch(_:Exception) { error=true }
        }
    }
    Spacer(Modifier.height(9.dp))
    Panel {
        Option(Mark.Export,loc("Ежедневная копия","Daily backup","Günlük yedek"),checked=enabled,enabled=!busy,toggle={ on ->
            if(on) show=true else { app.stopCopies(); reload() }
        })
        if(enabled || error) {
            val status=when {
                busy -> loc("Сохраняю копию…","Saving backup…","Yedek kaydediliyor…")
                error -> loc("Не удалось записать копию. Выключи автокопирование и выбери доступную папку.","Backup failed. Turn off daily backups, then select a writable folder.","Yedekleme başarısız. Günlük yedeklemeyi kapat ve yazma iznin olan bir klasör seç.")
                last>0 -> loc("Последняя копия · ","Last backup · ","Son yedek · ")+Instant.ofEpochSecond(last).atZone(ZoneId.systemDefault()).toLocalDate().readable()
                else -> loc("Ожидается первая копия.","Waiting for first backup.","İlk yedek bekleniyor.")
            }
            Text(status,Modifier.padding(horizontal=14.dp,vertical=6.dp),color=secondary,fontSize=14.sp)
            if(enabled) TextButton(onClick={runCopy()},enabled=!busy) { Text(loc("Создать сейчас","Back up now","Şimdi yedekle")) }
        }
    }
    if(show) AlertDialog(onDismissRequest={show=false},title={Text(loc("Ежедневная копия","Daily backup","Günlük yedek"))},
        text={Text(loc("Выбери личную папку. Первая копия сохранится сразу, затем Android будет создавать новый файл примерно раз в сутки. Незашифрованный JSON содержит личные данные, заметки, настроение, причины и письма себе. Облачная папка синхронизируется с её сервисом. Старые файлы удаляй вручную.","Choose a private folder. The first backup is immediate. Android then creates a new file roughly once a day. The unencrypted JSON contains personal data, notes, moods, reasons and letters. Cloud folders sync with their provider. Delete old files manually.","Özel bir klasör seç. İlk yedek hemen kaydedilir. Ardından Android yaklaşık günde bir yeni dosya oluşturur. Şifrelenmemiş JSON kişisel verileri, notları, ruh halini, nedenleri ve mektupları içerir. Bulut klasörleri hizmet sağlayıcıyla eşitlenir. Eski dosyaları elle sil."))},
        confirmButton={TextButton(onClick={show=false;picker.launch(null)}) { Text(loc("Выбрать папку","Choose folder","Klasör seç")) }},
        dismissButton={TextButton(onClick={show=false}) { Text(loc("Отмена","Cancel","İptal")) }})
}
