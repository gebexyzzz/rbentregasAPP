package com.rbentregas.operacao

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.*
import android.view.Gravity
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.io.IOException
import android.util.Base64

class MainActivity:ComponentActivity(){
 private val yellow=0xffffcc00.toInt();private val bg=0xff080808.toInt();private val white=0xffffffff.toInt()
 private lateinit var api:Api;private lateinit var root:LinearLayout;private val main=Handler(Looper.getMainLooper());private var photo:ByteArray?=null
 private val camera=registerForActivityResult(ActivityResultContracts.TakePicturePreview()){ bmp:Bitmap? -> if(bmp!=null){val stream=ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,90,stream);photo=stream.toByteArray();toast("Foto registrada; confirme a entrega no app")}}
 private val permission=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){v->if(v[Manifest.permission.ACCESS_FINE_LOCATION]==true||v[Manifest.permission.ACCESS_COARSE_LOCATION]==true)beginShift() else toast("Localização necessária para iniciar a jornada")}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);api=Api(this);root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(22,40,22,22);setBackgroundColor(bg)};setContentView(ScrollView(this).apply{addView(root)});if(api.token()!=null){OfflineQueue.schedule(this);home();if(intent.getBooleanExtra("generate",false))generate()}else login()}
 private fun label(text:String,size:Float=18f)=TextView(this).apply{this.text=text;textSize=size;setTextColor(white);setPadding(0,12,0,12)}
 private fun field(hint:String,secret:Boolean=false)=EditText(this).apply{setHint(hint);setHintTextColor(0xffaaaaaa.toInt());setTextColor(white);setBackgroundColor(0xff252525.toInt());setPadding(16,12,16,12);if(secret)inputType=129}
 private fun button(text:String,action:()->Unit)=Button(this).apply{this.text=text;setTextColor(bg);setBackgroundColor(yellow);setOnClickListener{action()};root.addView(this,LinearLayout.LayoutParams(-1,-2).apply{topMargin=12})}
 private fun reset(title:String){root.removeAllViews();root.addView(ImageView(this).apply{setImageResource(com.rbentregas.operacao.R.drawable.rb_logo);scaleType=ImageView.ScaleType.FIT_START},LinearLayout.LayoutParams(-1,105));root.addView(label(title,29f))}
 private fun toast(message:String){main.post{Toast.makeText(this,message,Toast.LENGTH_LONG).show()}}
 private fun task(call:()->Unit){Thread{try{call()}catch(e:Exception){toast(e.message?:"Falha de conexão")}}.start()}
 private fun login(){reset("Acesso do funcionário");val username=field("Usuário");val password=field("Senha",true);root.addView(username);root.addView(password);button("ENTRAR"){task{val r=api.request("/login","POST",JSONObject().put("username",username.text.toString()).put("password",password.text.toString()));if(r.getJSONObject("user").getString("role")!="driver")error("Acesso reservado aos entregadores");api.storeToken(r.getString("token"),r.getJSONObject("user").getString("id"));OfflineQueue.schedule(this);main.post{home()}}}}
 private fun panel(color:Int=0xff181818.toInt(),stroke:Int=0xff353535.toInt())=GradientDrawable().apply{setColor(color);cornerRadius=18f;setStroke(1,stroke)}
 private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
 private fun dashText(value:String,size:Float=16f,color:Int=white,bold:Boolean=false)=label(value,size).apply{setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD}
 private fun actionTile(icon:String,title:String,primary:Boolean=false,onTap:()->Unit)=LinearLayout(this).apply{
  orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(8,14,8,14);background=panel(if(primary)yellow else 0xff1b1b1b.toInt())
  val fg=if(primary)bg else white
  addView(dashText(icon,28f,if(primary)bg else yellow,true));addView(dashText(title,15f,fg,true).apply{gravity=Gravity.CENTER})
  setOnClickListener{onTap()}
 }
 private fun routeCard(stop:JSONObject,position:Int)=LinearLayout(this).apply{
  orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(14,12,14,12);background=panel()
  val number=dashText(position.toString(),18f,bg,true).apply{gravity=Gravity.CENTER;background=panel(if(stop.optString("status")=="done")0xff31b655.toInt() else yellow)}
  addView(number,LinearLayout.LayoutParams(dp(38),dp(38)))
  val info=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.VERTICAL;setPadding(12,0,4,0)}
  val title=if(stop.isNull("recipient")||stop.optString("recipient").isBlank())stop.optString("company_name") else stop.optString("recipient")
  info.addView(dashText(title,16f,white,true));val address=if(stop.optString("kind")=="pickup")stop.optString("pickup_address") else stop.optString("delivery_address")
  info.addView(dashText(if(stop.optBoolean("locked"))"Destino liberado após a coleta" else address,13f,0xffc5c5c5.toInt()))
  addView(info,LinearLayout.LayoutParams(0,-2,1f));addView(dashText("›",27f,yellow))
  setOnClickListener{stops()}
 }
 private fun navigateNext(){task{val items=api.request("/routes").getJSONArray("items");val pending=OfflineQueue(this).pendingServices();val next=(0 until items.length()).map{items.getJSONObject(it)}.firstOrNull{it.optString("status")=="pending"&&!it.optBoolean("locked")&&it.optString("service_id") !in pending}?:throw IllegalStateException("Nenhuma parada pronta para navegação");val lat=next.getDouble("lat");val lon=next.getDouble("lon");main.post{val waze=Intent(Intent.ACTION_VIEW,Uri.parse("https://waze.com/ul?ll=$lat,$lon&navigate=yes"));try{startActivity(waze)}catch(_:Exception){startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:$lat,$lon?q=$lat,$lon")))}}}}
 private fun home(){renderDashboard(null,false);task{try{val items=api.request("/routes").getJSONArray("items");OfflineQueue(this).cacheRoute(items);main.post{renderDashboard(items,false)}}catch(_:IOException){val cached=OfflineQueue(this).cachedRoute();main.post{renderDashboard(cached,true)}}}}
 private fun renderDashboard(items:org.json.JSONArray?,offline:Boolean){
  root.removeAllViews()
  val head=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(12,4,12,12);background=panel(bg,yellow)}
  head.addView(ImageView(this).apply{setImageResource(R.drawable.rb_logo);scaleType=ImageView.ScaleType.FIT_CENTER},LinearLayout.LayoutParams(-1,dp(90)))
  root.addView(head,LinearLayout.LayoutParams(-1,-2))
  root.addView(dashText("Minha rota de hoje",28f,white,true))
  val date=java.text.SimpleDateFormat("EEE, dd/MM",java.util.Locale("pt","BR")).format(java.util.Date())
  val count=items?.let{(0 until it.length()).count{index->it.getJSONObject(index).optString("status")=="pending"&&!it.getJSONObject(index).optBoolean("locked")}}?:0
  root.addView(dashText("$date   |   $count paradas pendentes",16f,0xffcccccc.toInt()))
  root.addView(dashText(if(offline)"Sem conexão · rota salva no aparelho" else "GPS compartilhado apenas durante o expediente",14f,if(offline)0xffff7777.toInt() else 0xff82dc96.toInt()))
  val grid=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  val first=LinearLayout(this);val second=LinearLayout(this)
  fun add(row:LinearLayout,view:View){row.addView(view,LinearLayout.LayoutParams(0,dp(126),1f).apply{setMargins(0,0,dp(8),dp(8))})}
  add(first,actionTile("▥","Escanear entregas",true){if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.CAMERA),10) else startActivity(Intent(this,ScannerActivity::class.java))})
  add(first,actionTile("⌁","Gerar melhor rota"){generate()})
  add(second,actionTile("➤","Abrir Waze"){navigateNext()})
  add(second,actionTile("▣","Finalizar entrega"){stops()})
  grid.addView(first);grid.addView(second);root.addView(grid)
  root.addView(dashText("Paradas da rota",22f,white,true))
  if(items==null)root.addView(dashText("Carregando paradas…",15f,0xffaaaaaa.toInt()))
  else if(items.length()==0)root.addView(dashText("Ainda não há rota calculada para você.",15f,0xffaaaaaa.toInt()))
  else for(i in 0 until items.length()){val card=routeCard(items.getJSONObject(i),i+1);root.addView(card,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})}
  button("VER ROTA E NAVEGAR"){stops()}
  root.addView(dashText("Operações aguardando sincronização: ${OfflineQueue(this).count()}",14f,0xffbbbbbb.toInt()))
  val nav=LinearLayout(this).apply{gravity=Gravity.CENTER;setPadding(0,12,0,8)}
  for((title,action) in listOf<Pair<String,()->Unit>>("Início" to {home()},"Scanner" to {startActivity(Intent(this,ScannerActivity::class.java))},"Rotas" to {stops()},"Perfil" to {profile()})){
   nav.addView(dashText(title,14f,if(title=="Início")yellow else white).apply{gravity=Gravity.CENTER;setOnClickListener{action()}},LinearLayout.LayoutParams(0,dp(54),1f))
  }
  root.addView(nav)
 }
 private fun profile(){reset("Meu perfil");button("INÍCIO"){home()};button("MEUS SERVIÇOS E HISTÓRICO"){services()};button("AVISOS"){notices()};button("COMUNICAÇÃO / PEDIR AJUDA"){messages()};button("SINCRONIZAR PENDÊNCIAS"){OfflineQueue.schedule(this);toast("Sincronização agendada")};button("INICIAR EXPEDIENTE"){if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.POST_NOTIFICATIONS)) else beginShift()};button("ENCERRAR EXPEDIENTE"){endShift(false)};button("SAIR"){endShift(true)}}
 private fun endShift(logout:Boolean){stopService(Intent(this,TrackingService::class.java));task{try{api.request("/shifts/end","POST",JSONObject());toast("Expediente encerrado no servidor")}catch(e:IOException){OfflineQueue(this).enqueue(JSONObject().put("kind","shift_end").put("event_id",UUID.randomUUID().toString()));toast("GPS desligado. Encerramento aguardando sincronização")}finally{if(logout){api.logout();main.post{login()}}}}}
 private fun beginShift(){task{api.request("/shifts/start","POST",JSONObject());main.post{ContextCompat.startForegroundService(this,Intent(this,TrackingService::class.java))};toast("Expediente iniciado. Compartilhamento de localização ativo.")}}
 private fun lastLocation():Pair<Double,Double>?{if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED&&ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null;val manager=getSystemService(LOCATION_SERVICE) as LocationManager;val loc=manager.getProviders(true).mapNotNull{manager.getLastKnownLocation(it)}.maxByOrNull{it.time};return loc?.let{Pair(it.latitude,it.longitude)}}
 private fun generate(){val p=lastLocation();if(p==null){toast("Localização inicial indisponível");return};task{val r=api.request("/routes/generate","POST",JSONObject().put("lat",p.first).put("lon",p.second));toast("Rota gerada com ${r.getJSONArray("stops").length()} paradas");main.post{stops()}}}
 private fun services(){task{val data=api.request("/services").getJSONArray("items");main.post{reset("Meus serviços");button("INÍCIO"){home()};if(data.length()==0)root.addView(label("Nenhum serviço atribuído",16f));for(i in 0 until data.length()){val s=data.getJSONObject(i);root.addView(label("${s.optString("company_name")} · ${s.optString("kind")} · ${s.optString("status")}",18f));root.addView(label(s.optString("pickup_address",s.optString("delivery_address","Endereço aguardando confirmação")),15f))}}}}
 private fun notices(){task{val data=api.request("/notifications").getJSONArray("items");main.post{reset("Avisos recebidos");button("INÍCIO"){home()};if(data.length()==0)root.addView(label("Nenhum aviso",16f));for(i in 0 until data.length()){val n=data.getJSONObject(i);root.addView(label(n.optString("body"),18f));root.addView(label("${n.optString("created_at")} · ${n.optString("status")}",13f))}}}}
 private fun messages(){task{val data=api.request("/messages").getJSONArray("items");main.post{reset("Comunicação");button("INÍCIO"){home()};val draft=field("Mensagem para a administração");root.addView(draft);button("ENVIAR MENSAGEM"){val value=draft.text.toString().trim();if(value.isEmpty()){toast("Escreva a mensagem");return@button};task{api.request("/messages","POST",JSONObject().put("body",value));main.post{messages()}}};if(data.length()==0)root.addView(label("Nenhuma mensagem",16f));for(i in 0 until data.length()){val item=data.getJSONObject(i);root.addView(label(item.optString("body"),17f));root.addView(label(item.optString("created_at"),13f))}}}}
 private fun stops(){task{val queue=OfflineQueue(this);var offline=false;val list=try{api.request("/routes").getJSONArray("items").also{queue.cacheRoute(it)}}catch(e:IOException){offline=true;queue.cachedRoute()?:throw IllegalStateException("Rota ainda não disponível sem conexão")};val pending=queue.pendingServices();main.post{reset("Minhas paradas");if(offline)root.addView(label("Rota salva no aparelho. Operações pendentes ainda não foram sincronizadas.",15f));button("INÍCIO"){home()};if(list.length()==0)root.addView(label("Nenhuma rota calculada",16f));for(i in 0 until list.length()){val s=list.getJSONObject(i);if(s.getString("status")!="pending")continue;if(s.getString("service_id") in pending){root.addView(label("${s.getInt("sequence")}. Operação aguardando sincronização",15f));continue};if(s.optBoolean("locked")){root.addView(label("${s.getInt("sequence")}. Entrega liberada após confirmar a coleta",15f));continue};root.addView(label("${s.getInt("sequence")}. ${s.optString("company_name")} · ${s.getString("kind")}",18f));root.addView(label(s.optString(if(s.getString("kind")=="pickup")"pickup_address" else "delivery_address"),15f));val lat=s.getDouble("lat");val lon=s.getDouble("lon");button("ABRIR WAZE · PARADA ${s.getInt("sequence")}"){val url=Uri.parse("https://waze.com/ul?ll=$lat,$lon&navigate=yes");try{startActivity(Intent(Intent.ACTION_VIEW,url))}catch(_:Exception){startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:$lat,$lon?q=$lat,$lon")))}};var hasDelivery=false;for(j in 0 until list.length()){val other=list.getJSONObject(j);if(other.getString("service_id")==s.getString("service_id")&&other.getString("kind")=="delivery")hasDelivery=true};if(s.getString("kind")=="pickup"&&hasDelivery){button("CONFIRMAR RETIRADA"){task{api.request("/services/pickup","POST",JSONObject().put("service_id",s.getString("service_id")));main.post{stops()}}}}else{button("ENTREGUE / COLETADO"){complete(s.getString("service_id"))}};button("REGISTRAR INSUCESSO"){failure(s.getString("service_id"))}}}}}
 private fun failure(service:String){reset("Registrar insucesso");val reasons=arrayOf("Ausente","Número não localizado","Local fechado ou ausente","Entrega prejudicada pelo horário","Mercadoria devolvida para o remetente","Recebedor recusa ou não aceita","Funcionário não autorizado para receber mercadorias","Recusa por falta de pedido de compra ou pedido cancelado","Excesso de chuvas ou catástrofes naturais","Cliente mudou de endereço","Insucesso na coleta de devolução");val pick=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,reasons)};root.addView(pick);val notes=field("Observações");root.addView(notes);button("CONFIRMAR INSUCESSO"){val payload=JSONObject().put("service_id",service).put("reason",reasons[pick.selectedItemPosition]).put("notes",notes.text.toString()).put("event_id",UUID.randomUUID().toString());task{try{api.request("/attempts/failure","POST",payload);main.post{stops()}}catch(e:IOException){OfflineQueue(this).enqueue(JSONObject().put("kind","failure").put("event_id",payload.getString("event_id")).put("payload",payload));toast("Insucesso salvo no aparelho; aguardando sincronização");main.post{home()}}}}}
 private fun complete(service:String){photo=null;reset("Comprovante");root.addView(label("Fotografe o comprovante com o veículo parado. Identifique quem recebeu e peça assinatura.",15f));val receiver=field("Nome de quem recebeu");val relation=field("Relação com destinatário (se aplicável)");root.addView(receiver);root.addView(relation);val signature=SignatureView(this);root.addView(label("Assinatura na tela"));root.addView(signature,LinearLayout.LayoutParams(-1,300));button("TIRAR FOTO"){camera.launch(null)};button("LIMPAR ASSINATURA"){signature.clear()};button("CONFIRMAR ENTREGA"){val image=photo;val sign=signature.png();if(receiver.text.isBlank()||image==null||sign==null){toast("Informe recebedor, foto e assinatura");return@button};task{val loc=lastLocation();val parts=mutableMapOf("service_id" to service,"receiver" to receiver.text.toString(),"relation" to relation.text.toString(),"event_id" to UUID.randomUUID().toString());if(loc!=null){parts["lat"]=loc.first.toString();parts["lon"]=loc.second.toString()};try{api.multipart("/attempts/success",parts,image,sign);photo=null;main.post{stops()};toast("Entrega registrada no servidor")}catch(e:IOException){val fields=JSONObject();parts.forEach{(k,v)->fields.put(k,v)};OfflineQueue(this).enqueue(JSONObject().put("kind","success").put("event_id",parts.getValue("event_id")).put("parts",fields).put("photo",Base64.encodeToString(image,Base64.NO_WRAP)).put("signature",Base64.encodeToString(sign,Base64.NO_WRAP)));photo=null;toast("Comprovante protegido no aparelho; aguardando sincronização");main.post{home()}}}}}
}

class SignatureView(context:android.content.Context):View(context){private val path=Path();private var touched=false;private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xff080808.toInt();strokeWidth=5f;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND};init{setBackgroundColor(-1)}
 override fun onTouchEvent(e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{path.moveTo(e.x,e.y);touched=true};MotionEvent.ACTION_MOVE->path.lineTo(e.x,e.y);MotionEvent.ACTION_UP->path.lineTo(e.x,e.y)};invalidate();return true}
 override fun onDraw(canvas:Canvas){canvas.drawPath(path,paint)}
 fun clear(){path.reset();touched=false;invalidate()}
 fun png():ByteArray?{if(!touched||width<=0||height<=0)return null;val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas(bitmap).apply{drawColor(-1);drawPath(path,paint)};val out=ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,out);return out.toByteArray()}
}
