package local.purehub.app

import android.app.job.JobScheduler
import android.database.Cursor
import android.database.MatrixCursor
import android.content.pm.ProviderInfo
import android.os.*
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.time.*

/** A test-only SAF provider. All files stay in the sandbox for this test. */
class LocalDocuments:DocumentsProvider() {
    val docs=mutableListOf<File>()
    override fun onCreate()=true
    override fun queryRoots(projection:Array<out String>?):Cursor=MatrixCursor(arrayOf("root_id"))
    override fun queryDocument(documentId:String,projection:Array<out String>?):Cursor=MatrixCursor(arrayOf("document_id"))
    override fun queryChildDocuments(parentDocumentId:String,projection:Array<out String>?,sortOrder:String?):Cursor=
        MatrixCursor(arrayOf("document_id"))
    override fun isChildDocument(parentDocumentId:String,documentId:String)=parentDocumentId=="root"
    override fun createDocument(parentDocumentId:String,mimeType:String,displayName:String):String {
        val file=File(requireNotNull(context).cacheDir,displayName)
        check(file.createNewFile())
        docs+=file
        return file.name
    }
    override fun openDocument(documentId:String,mode:String,signal:CancellationSignal?):ParcelFileDescriptor {
        val file=docs.single { it.name==documentId }
        return ParcelFileDescriptor.open(file,ParcelFileDescriptor.parseMode(mode))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class DeviceBackupTest {
    @Test fun dailyCopiesAreSeparateReadableAndOptional()=runBlocking {
        val app=ApplicationProvider.getApplicationContext<HubApp>()
        val now=Instant.parse("2026-12-27T12:00:00Z")
        app.clock=Clock.fixed(now,ZoneOffset.UTC)
        val p=Prefs(ready=true,selected="sugar").update(Habit("sugar",true,now.epochSecond-12*DAY))
        app.store.updateData { p }
        val provider=LocalDocuments()
        val authority="local.purehub.testprovider"
        val info=ProviderInfo().apply {
            this.authority=authority
            exported=true
            grantUriPermissions=true
            readPermission="android.permission.MANAGE_DOCUMENTS"
            writePermission=readPermission
        }
        provider.attachInfo(app,info)
        ShadowContentResolver.registerProviderInternal(authority,provider)
        val tree=DocumentsContract.buildTreeDocumentUri(authority,"root")
        val jobs=app.getSystemService(JobScheduler::class.java)
        app.writeCopy(false)
        assertTrue(provider.docs.isEmpty())
        app.devicePrefs.edit().putString("auto-folder",tree.toString()).apply()
        assertTrue(app.installBackupJob())
        assertTrue(jobs.allPendingJobs.any { it.isPersisted && it.isPeriodic && it.intervalMillis==DAY*1000 })
        app.writeCopy(true)
        assertFalse(app.devicePrefs.getBoolean("auto-error",false))
        assertEquals(p,Backup.decode(provider.docs.single().inputStream(),now))
        app.writeCopy(false)
        assertEquals(1,provider.docs.size)
        app.clock=Clock.fixed(now.plusSeconds(DAY),ZoneOffset.UTC)
        app.writeCopy(false)
        assertEquals(2,provider.docs.size)
        app.stopCopies()
        assertFalse(app.devicePrefs.contains("auto-folder"))
        assertFalse(jobs.allPendingJobs.any { it.service.className==DailyCopy::class.java.name })
        app.writeCopy(true)
        assertEquals(2,provider.docs.size)
    }
}
