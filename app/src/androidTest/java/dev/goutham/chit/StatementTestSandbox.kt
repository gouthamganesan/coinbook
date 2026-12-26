package dev.goutham.chit

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/** Synthetic sources and databases live under a unique target-UID writable test sandbox. */
internal class StatementTestSandbox:AutoCloseable {
 private val instrumentation=InstrumentationRegistry.getInstrumentation()
 private val target=instrumentation.targetContext
 private val root=File(target.cacheDir,"statement-instrumentation-${UUID.randomUUID()}").apply{check(mkdirs())}
 private val sources=File(root,"sources").apply{mkdirs()}
 private val provider=object:ContentProvider(){
  override fun onCreate()=true
  private fun source(uri:Uri):File {
   val name=uri.lastPathSegment?:throw FileNotFoundException("Missing fixture")
   val file=File(sources,name)
   if(file.canonicalFile.parentFile!=sources.canonicalFile||!file.isFile)throw FileNotFoundException("Unknown fixture")
   return file
  }
  override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor {
   val file=source(uri);val columns=projection?:arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE)
   return MatrixCursor(columns).apply{addRow(columns.map{when(it){OpenableColumns.DISPLAY_NAME->file.name;OpenableColumns.SIZE->file.length();else->null}})}
  }
  override fun getType(uri:Uri):String=when(source(uri).extension.lowercase()){"pdf"->"application/pdf";"png"->"image/png";"csv"->"text/csv";"txt"->"text/plain";"xlsx"->"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";"xls"->"application/vnd.ms-excel";else->"application/octet-stream"}
  override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
   require(mode=="r"){"Test fixtures are read-only"}
   return ParcelFileDescriptor.open(source(uri),ParcelFileDescriptor.MODE_READ_ONLY)
  }
  override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
  override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
  override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
 }.apply{attachInfo(target,ProviderInfo().apply{authority="dev.goutham.chit.test.inprocess";exported=false})}
 private val resolver=ContentResolver.wrap(provider)
 val context:Context=object:ContextWrapper(target){
  override fun getCacheDir():File=File(root,"cache").apply{mkdirs()}
  override fun getFilesDir():File=File(root,"files").apply{mkdirs()}
  override fun getContentResolver():ContentResolver=resolver
  override fun getDatabasePath(name:String):File {
   require(name==File(name).name){"Only isolated test database names are allowed"}
   return File(root,"databases/$name").apply{parentFile!!.mkdirs()}
  }
  override fun openOrCreateDatabase(name:String,mode:Int,factory:SQLiteDatabase.CursorFactory?):SQLiteDatabase = openOrCreateDatabase(name,mode,factory,null)
  override fun openOrCreateDatabase(name:String,mode:Int,factory:SQLiteDatabase.CursorFactory?,errorHandler:DatabaseErrorHandler?):SQLiteDatabase {
   val flags=SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY or if(mode and Context.MODE_ENABLE_WRITE_AHEAD_LOGGING!=0)SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING else 0
   return SQLiteDatabase.openDatabase(getDatabasePath(name).absolutePath,factory,flags,errorHandler)
  }
  override fun deleteDatabase(name:String):Boolean=SQLiteDatabase.deleteDatabase(getDatabasePath(name))
 }
 init{check(context.getDatabasePath("chit.db").canonicalPath!=target.getDatabasePath("chit.db").canonicalPath)}
 fun uri(name:String):Uri {
  require(name==File(name).name)
  val file=File(sources,name)
  instrumentation.context.assets.open(name).use{input->file.outputStream().use{input.copyTo(it)}}
  return Uri.parse("content://dev.goutham.chit.test.inprocess/$name")
 }
 fun generatedUri(name:String,write:(File)->Unit):Uri {
  require(name==File(name).name)
  write(File(sources,name))
  return Uri.parse("content://dev.goutham.chit.test.inprocess/$name")
 }
 override fun close(){root.deleteRecursively()}
}
