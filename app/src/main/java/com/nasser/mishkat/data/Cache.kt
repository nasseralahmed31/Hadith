package com.nasser.mishkat.data
import android.content.Context
import androidx.room.*
@Entity(tableName="cached_pages")
data class CachedPage(@PrimaryKey val path:String,val json:String,val sha256:String="",val savedAt:Long=System.currentTimeMillis())
@Dao interface CacheDao {
 @Query("SELECT * FROM cached_pages WHERE path=:path") suspend fun get(path:String):CachedPage?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(page:CachedPage)
 @Query("SELECT * FROM cached_pages") suspend fun all():List<CachedPage>
 @Query("DELETE FROM cached_pages") suspend fun clear()
 @Query("SELECT COUNT(*) FROM cached_pages") suspend fun count():Int
}
@Database(entities=[CachedPage::class],version=1,exportSchema=false)
abstract class MishkatDatabase:RoomDatabase(){
 abstract fun cacheDao():CacheDao
 companion object {
  @Volatile private var instance:MishkatDatabase?=null
  fun get(context:Context):MishkatDatabase=instance?: synchronized(this){instance?:Room.databaseBuilder(context.applicationContext,MishkatDatabase::class.java,"mishkat.db").fallbackToDestructiveMigration().build().also{instance=it}}
 }
}
