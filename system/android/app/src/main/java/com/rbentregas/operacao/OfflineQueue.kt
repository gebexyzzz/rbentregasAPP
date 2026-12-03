package com.rbentregas.operacao

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** Only an opaque event ID is visible in the filename. The complete event is encrypted at rest. */
class OfflineQueue(private val context:Context) {
 private val folder=File(context.noBackupFilesDir,"pending-operations")
 private val lock=OfflineQueue::class.java
 private fun key():java.security.Key {
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  if(!store.containsAlias("rb_offline_events")){
   val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
   generator.init(KeyGenParameterSpec.Builder("rb_offline_events",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
   generator.generateKey()
  }
  return store.getKey("rb_offline_events",null)
 }
 private fun encrypt(data:ByteArray):ByteArray {val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());return c.iv+c.doFinal(data)}
 private fun decrypt(data:ByteArray):ByteArray {require(data.size>28);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data.copyOfRange(0,12)));return c.doFinal(data.copyOfRange(12,data.size))}
 fun count():Int= synchronized(lock){folder.listFiles()?.count{it.name.endsWith(".event")}?:0}
 fun pendingServices():Set<String> = synchronized(lock){
  folder.listFiles()?.filter{it.name.endsWith(".event")}?.mapNotNull{file->try{
   val event=JSONObject(String(decrypt(file.readBytes()),Charsets.UTF_8))
   if(event.optString("owner_id")!=Api(context).ownerId())null else when(event.optString("kind")){
    "failure"->event.getJSONObject("payload").optString("service_id")
    "success"->event.getJSONObject("parts").optString("service_id")
    else->null
   }
  }catch(_:Exception){null}}?.toSet()?:emptySet()
 }
 fun cacheRoute(items:org.json.JSONArray){
  val owner=Api(context).ownerId()?:return
  synchronized(lock){if(!folder.exists()&&!folder.mkdirs())return
   val temp=File(folder,"route.tmp");val target=File(folder,"route.enc")
   try{FileOutputStream(temp).use{it.write(encrypt(JSONObject().put("owner_id",owner).put("items",items).toString().toByteArray(Charsets.UTF_8)));it.fd.sync()};if(!temp.renameTo(target))error("Não foi possível salvar a rota")}
   finally{temp.delete()}
  }
 }
 fun cachedRoute():org.json.JSONArray?=synchronized(lock){try{
  val event=JSONObject(String(decrypt(File(folder,"route.enc").readBytes()),Charsets.UTF_8))
  if(event.optString("owner_id")==Api(context).ownerId())event.getJSONArray("items") else null
 }catch(_:Exception){null}}
 fun enqueue(event:JSONObject){
  val owner=Api(context).ownerId()?:error("Entre na conta antes de salvar uma operação")
  val id=event.getString("event_id");require(Regex("[a-f0-9-]{36}").matches(id))
  synchronized(lock){
   if(!folder.exists()&&!folder.mkdirs())error("Não foi possível criar o armazenamento local")
   val target=File(folder,"$id.event");if(target.exists())return
   event.put("owner_id",owner)
   val temp=File(folder,"$id.tmp")
   try{FileOutputStream(temp).use{it.write(encrypt(event.toString().toByteArray(Charsets.UTF_8)));it.fd.sync()};if(!temp.renameTo(target))error("Falha ao salvar a operação localmente")}
   finally{temp.delete()}
  }
  schedule(context)
 }
 fun drain():Boolean? {
  val api=Api(context);val owner=api.ownerId()?:return null
  synchronized(lock){
   for(file in folder.listFiles()?.filter{it.name.endsWith(".event")}?.sortedBy{it.name}.orEmpty()){
    val event=try{JSONObject(String(decrypt(file.readBytes()),Charsets.UTF_8))}catch(_:Exception){return null}
    if(event.optString("owner_id")!=owner)continue
    try{
     when(event.getString("kind")){
      "failure"->api.request("/attempts/failure","POST",event.getJSONObject("payload"))
      "shift_end"->api.request("/shifts/end","POST",JSONObject())
      "success"->{val parts=event.getJSONObject("parts");val fields=mutableMapOf<String,String>();for(name in arrayOf("event_id","service_id","receiver","relation","lat","lon"))if(parts.has(name))fields[name]=parts.getString(name)
       api.multipart("/attempts/success",fields,Base64.decode(event.getString("photo"),Base64.NO_WRAP),Base64.decode(event.getString("signature"),Base64.NO_WRAP))}
      else->return null
     }
    }catch(_:IOException){return false}catch(_:Exception){return null}
    if(!file.delete())return null
   }
  }
  return true
 }
 companion object {
  fun schedule(context:Context){val constraints=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
   val work=OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
   WorkManager.getInstance(context).enqueueUniqueWork("rb-sync-operations",ExistingWorkPolicy.KEEP,work)}
 }
}

class SyncWorker(context:Context,params:WorkerParameters):Worker(context,params){
 override fun doWork():Result=when(OfflineQueue(applicationContext).drain()){true->Result.success();false->Result.retry();null->Result.failure()}
}
