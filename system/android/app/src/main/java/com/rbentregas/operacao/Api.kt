package com.rbentregas.operacao

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class Api(private val context:Context) {
 private val prefs=context.getSharedPreferences("rb_secure",Context.MODE_PRIVATE)
 fun storeToken(value:String,userId:String){
  val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
  if(!store.containsAlias("rb_token")){val gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");gen.init(KeyGenParameterSpec.Builder("rb_token",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey()}
  val key=store.getKey("rb_token",null);val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key)
  if(!prefs.edit().putString("iv",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)).putString("token",Base64.encodeToString(cipher.doFinal(value.toByteArray()),Base64.NO_WRAP)).putString("owner_id",userId).commit())error("Não foi possível proteger a sessão")
 }
 fun token():String? = try{
  val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) };val key=store.getKey("rb_token",null)
  val iv=Base64.decode(prefs.getString("iv",null),Base64.NO_WRAP);val bytes=Base64.decode(prefs.getString("token",null),Base64.NO_WRAP)
  val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,iv));String(cipher.doFinal(bytes))
 }catch(_:Exception){null}
 fun ownerId():String?=if(token()!=null)prefs.getString("owner_id",null) else null
 fun logout(){prefs.edit().clear().apply()}
 fun request(path:String,method:String="GET",payload:JSONObject?=null):JSONObject{
  if(BuildConfig.API_BASE.endsWith(".invalid"))throw IllegalStateException("Servidor da RB ainda não configurado")
  val connection=(URL(BuildConfig.API_BASE.trimEnd('/')+"/api"+path).openConnection() as HttpURLConnection)
  try{
   connection.requestMethod=method;connection.connectTimeout=12000;connection.readTimeout=15000
   connection.setRequestProperty("X-RB-Client","android");token()?.let { connection.setRequestProperty("Authorization","Bearer $it") }
   if(payload!=null){connection.doOutput=true;connection.setRequestProperty("Content-Type","application/json");connection.outputStream.use{it.write(payload.toString().toByteArray())}}
   val code=connection.responseCode;val response=(if(code in 200..299)connection.inputStream else connection.errorStream)?.bufferedReader()?.use{it.readText()} ?: "{}"
   val result=JSONObject(response);if(code !in 200..299)throw IllegalStateException(result.optString("error","Falha HTTP $code"));return result
  }finally{connection.disconnect()}
 }
 fun multipart(path:String,parts:Map<String,String>,photo:ByteArray,signature:ByteArray):JSONObject{
  val boundary="rb-"+java.util.UUID.randomUUID();val c=(URL(BuildConfig.API_BASE.trimEnd('/')+"/api"+path).openConnection() as HttpURLConnection)
  try{
   c.requestMethod="POST";c.connectTimeout=20000;c.readTimeout=25000;c.doOutput=true;c.setRequestProperty("Authorization","Bearer ${token()?:error("Sessão necessária")}");c.setRequestProperty("X-RB-Client","android");c.setRequestProperty("Content-Type","multipart/form-data; boundary=$boundary")
   c.outputStream.use { out ->
    fun field(name:String,bytes:ByteArray,file:Boolean=false){val header="--$boundary\r\nContent-Disposition: form-data; name=\"$name\""+(if(file)"; filename=\"$name.png\"\r\nContent-Type: "+(if(name=="photo")"image/jpeg" else "image/png") else "")+"\r\n\r\n";out.write(header.toByteArray());out.write(bytes);out.write("\r\n".toByteArray())}
    parts.forEach{(k,v)->field(k,v.toByteArray())};field("photo",photo,true);field("signature",signature,true);out.write("--$boundary--\r\n".toByteArray())
   }
   val code=c.responseCode;val result=JSONObject((if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()});if(code !in 200..299)error(result.optString("error","Erro HTTP $code"));return result
  }finally{c.disconnect()}
 }
}
