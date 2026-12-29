package local.purehub.app

import android.app.Application
import android.content.Context
import androidx.datastore.core.*
import androidx.datastore.dataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.ZoneId

object PrefsSerializer : Serializer<Prefs> {
    override val defaultValue = starterPrefs()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    override suspend fun readFrom(input: InputStream): Prefs {
        try {
            val prefs=json.decodeFromString<Prefs>(input.readBytes().decodeToString()).also {
                if (it.version !in 0..2) throw IOException(loc("Несовместимая версия данных","Unsupported data version","Desteklenmeyen veri sürümü"))
            }
            return if (prefs.appearance.reducedEffects) prefs.copy(appearance=prefs.appearance.automatic()) else prefs
        } catch (e: SerializationException) {
            throw CorruptionException(loc("Не удалось прочитать настройки","Could not read settings","Ayarlar okunamadı"), e)
        }
    }
    override suspend fun writeTo(t: Prefs, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

// Schema 0 had no saved widget choices or selected page.
object VersionOne : DataMigration<Prefs> {
    override suspend fun shouldMigrate(currentData: Prefs) = currentData.version == 0
    override suspend fun migrate(currentData: Prefs): Prefs {
        val habits = Kind.entries.map { kind ->
            currentData.habits.find { it.id == kind.id } ?: Habit(kind.id)
        }
        return currentData.copy(version = 1, habits = habits).choose(currentData.selected)
    }
    override suspend fun cleanUp() = Unit
}

// Only change visibility. Never clear savings rates, history or individual widget settings.
object VersionTwo : DataMigration<Prefs> {
    override suspend fun shouldMigrate(currentData:Prefs)=currentData.version<2
    override suspend fun migrate(currentData:Prefs)=currentData.copy(version=2,
        appearance=currentData.appearance.copy(showSavings=false))
    override suspend fun cleanUp() = Unit
}

val Context.store by dataStore("purehub.json", PrefsSerializer, produceMigrations = { listOf(VersionOne,VersionTwo) })
typealias Edit = (Prefs) -> Prefs
typealias Save = (Edit) -> Unit

class HubApp : Application() {
    internal val session=UnlockSession()
    internal val wallRevision=androidx.compose.runtime.mutableIntStateOf(0)
    override fun onCreate() { super.onCreate();language=readLanguage();session.observe(this) }
    override fun onTrimMemory(level:Int) {
        super.onTrimMemory(level)
        WidgetImages.clear()
    }
    val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    var clock: Clock = Clock.systemUTC()
    val error = MutableStateFlow(false)

    // Accessed only within the same mutex as the DataStore transaction.
    internal val rendered=mutableMapOf<Int,WidgetSnapshot>()
    suspend fun sync(edit: Edit = { it }): Boolean = refresh(null,edit)
    private var scheduledAt:java.time.Instant?=null
    private var scheduleKnown=false
    internal suspend fun refresh(requested:Set<Int>?,edit:Edit,forceAlarm:Boolean=false): Boolean = mutex.withLock {
        try {
            val now = clock.instant()
            val zone = ZoneId.systemDefault()
            val allowed = notificationsAllowed()
            lateinit var result: Plan
            store.updateData { old ->
                result = plan(old, edit(old), now, zone, allowed)
                result.prefs
            }
            if(forceAlarm || !scheduleKnown || scheduledAt!=result.wake) {
                schedule(result.wake)
                scheduledAt=result.wake
                scheduleKnown=true
            }
            if(requested!=null || rendered.isNotEmpty() || result.prefs.widgets.isNotEmpty() || result.prefs.looks.isNotEmpty()) {
                drawWidgets(result.prefs,now,requested.orEmpty())
            }
            if (allowed && result.deliveries.isNotEmpty()) {
                val published = result.deliveries.filter { event ->
                    post(event,result.prefs.habits.find { it.id==event.id })
                }
                if (published.isNotEmpty()) store.updateData { it.record(published,now) }
            }
            error.value = false
            true
        } catch (_: IOException) {
            error.value = true
            false
        }
    }

    fun commit(edit: Edit = { it }, done: () -> Unit = {}) {
        io.launch {
            if (sync(edit)) withContext(Dispatchers.Main) { done() }
        }
    }
}

class HubModel(app: Application) : AndroidViewModel(app) {
    val practice=androidx.compose.runtime.mutableStateOf<Practice?>(null)
    private val hub = app as HubApp
    val state: StateFlow<Prefs?> = app.store.data.catch {
        if (it !is IOException) throw it
        hub.error.value = true
    }.stateIn(CoroutineScope(viewModelScope.coroutineContext + Dispatchers.IO),
        SharingStarted.Eagerly, null)
    val save: Save = { edit -> hub.commit(edit) }
}
