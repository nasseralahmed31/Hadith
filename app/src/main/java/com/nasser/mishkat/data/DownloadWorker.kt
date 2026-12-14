package com.nasser.mishkat.data
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.json.JSONArray

class DownloadWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
 override suspend fun doWork():Result{
  val pages=runCatching{JSONArray(inputData.getString("pages")?: "[]")}.getOrNull()?:return Result.failure()
  val hashes=runCatching{JSONArray(inputData.getString("hashes")?: "[]")}.getOrNull()?:JSONArray()
  val repo=HadithRepository(applicationContext)
  val total=pages.length()
  return try{
   for(i in 0 until total){
    if(isStopped)return Result.retry()
    val path=pages.optString(i)
    repo.page(path,hashes.optString(i),false)
    setProgress(androidx.work.workDataOf("completed" to i+1,"total" to total,"path" to path))
   }
   Result.success()
  }catch(e:Exception){Result.retry()}
 }
}
