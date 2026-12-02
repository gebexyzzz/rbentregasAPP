package com.rbentregas.operacao

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

class MainActivity:ComponentActivity(){
 private val yellow=0xffffcc00.toInt();private val bg=0xff080808.toInt();private val white=0xffffffff.toInt()
 private lateinit var api:Api;private lateinit var root:LinearLayout;private val main=Handler(Looper.getMainLooper());private var photo:ByteArray?=null
 private val camera=registerForActivityResult(ActivityResultContracts.TakePicturePreview()){ bmp:Bitmap? -> if(bmp!=null){val stream=ByteArrayOutputStream();bmp.compress(Bitmap.CompressFormat.JPEG,90,stream);photo=stream.toByteArray();toast("Foto registrada; confirme a entrega no app")}}
 private val permission=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){v->if(v[Manifest.permission.ACCESS_FINE_LOCATION]==true||v[Manifest.permission.ACCESS_COARSE_LOCATION]==true)beginShift() else toast("Localização necessária para iniciar a jornada")}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);api=Api(this);root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(22,40,22,22);setBackgroundColor(bg)};setContentView(ScrollView(this).apply{addView(root)});if(api.token()!=null){home();if(intent.getBooleanExtra("generate",false))generate()}else login()}
 private fun label(text:String,size:Float=18f)=TextView(this).apply{this.text=text;textSize=size;setTextColor(white);setPadding(0,12,0,12)}
 private fun field(hint:String,secret:Boolean=false)=EditText(this).apply{setHint(hint);setHintTextColor(0xffaaaaaa.toInt());setTextColor(white);setBackgroundColor(0xff252525.toInt());setPadding(16,12,16,12);if(secret)inputType=129}
 private fun button(text:String,action:()->Unit)=Button(this).apply{this.text=text;setTextColor(bg);setBackgroundColor(yellow);setOnClickListener{action()};root.addView(this,LinearLayout.LayoutParams(-1,-2).apply{topMargin=12})}
 private fun reset(title:String){root.removeAllViews();root.addView(ImageView(this).apply{setImageResource(com.rbentregas.operacao.R.drawable.rb_logo);scaleType=ImageView.ScaleType.FIT_START},LinearLayout.LayoutParams(-1,105));root.addView(label(title,29f))}
 private fun toast(message:String){main.post{Toast.makeText(this,message,Toast.LENGTH_LONG).show()}}
 private fun task(call:()->Unit){Thread{try{call()}catch(e:Exception){toast(e.message?:"Falha de conexão")}}.start()}
 private fun login(){reset("Acesso do funcionário");val username=field("Usuário");val password=field("Senha",true);root.addView(username);root.addView(password);button("ENTRAR"){task{val r=api.request("/login","POST",JSONObject().put("username",username.text.toString()).put("password",password.text.toString()));if(r.getJSONObject("user").getString("role")!="driver")error("Acesso reservado aos entregadores");api.storeToken(r.getString("token"));main.post{home()}}}}
 private fun home(){reset("Minha operação");root.addView(label("Use o aplicativo com o veículo parado. É necessária conexão para confirmar operações.",15f));button("INICIAR EXPEDIENTE"){if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.POST_NOTIFICATIONS)) else beginShift()};button("ESCANEAR ENTREGAS"){if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)ActivityCompat.requestPermissions(this,arrayOf(Manifest.permission.CAMERA),10) else startActivity(Intent(this,ScannerActivity::class.java))};button("FINALIZAR E GERAR ROTA"){generate()};button("VER MINHAS PARADAS"){stops()};button("ENCERRAR EXPEDIENTE"){task{api.request("/shifts/end","POST",JSONObject());stopService(Intent(this,TrackingService::class.java));toast("Expediente encerrado")}};button("SAIR"){task{try{api.request("/shifts/end","POST",JSONObject())}catch(_:Exception){};api.logout();main.post{stopService(Intent(this,TrackingService::class.java));login()}}}}
 private fun beginShift(){task{api.request("/shifts/start","POST",JSONObject());main.post{ContextCompat.startForegroundService(this,Intent(this,TrackingService::class.java))};toast("Expediente iniciado. Compartilhamento de localização ativo.")}}
 private fun lastLocation():Pair<Double,Double>?{if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED&&ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null;val manager=getSystemService(LOCATION_SERVICE) as LocationManager;val loc=manager.getProviders(true).mapNotNull{manager.getLastKnownLocation(it)}.maxByOrNull{it.time};return loc?.let{Pair(it.latitude,it.longitude)}}
 private fun generate(){val p=lastLocation();if(p==null){toast("Localização inicial indisponível");return};task{val r=api.request("/routes/generate","POST",JSONObject().put("lat",p.first).put("lon",p.second));toast("Rota gerada com ${r.getJSONArray("stops").length()} paradas");main.post{stops()}}}
 private fun stops(){task{val list=api.request("/routes").getJSONArray("items");main.post{reset("Minhas paradas");button("INÍCIO"){home()};if(list.length()==0)root.addView(label("Nenhuma rota calculada",16f));for(i in 0 until list.length()){val s=list.getJSONObject(i);if(s.getString("status")!="pending")continue;if(s.optBoolean("locked")){root.addView(label("${s.getInt("sequence")}. Entrega liberada após confirmar a coleta",15f));continue};root.addView(label("${s.getInt("sequence")}. ${s.optString("company_name")} · ${s.getString("kind")}",18f));root.addView(label(s.optString(if(s.getString("kind")=="pickup")"pickup_address" else "delivery_address"),15f));val lat=s.getDouble("lat");val lon=s.getDouble("lon");button("ABRIR WAZE · PARADA ${s.getInt("sequence")}"){val url=Uri.parse("https://waze.com/ul?ll=$lat,$lon&navigate=yes");try{startActivity(Intent(Intent.ACTION_VIEW,url))}catch(_:Exception){startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:$lat,$lon?q=$lat,$lon")))}};var hasDelivery=false;for(j in 0 until list.length()){val other=list.getJSONObject(j);if(other.getString("service_id")==s.getString("service_id")&&other.getString("kind")=="delivery")hasDelivery=true};if(s.getString("kind")=="pickup"&&hasDelivery){button("CONFIRMAR RETIRADA"){task{api.request("/services/pickup","POST",JSONObject().put("service_id",s.getString("service_id")));main.post{stops()}}}}else{button("ENTREGUE / COLETADO"){complete(s.getString("service_id"))}};button("REGISTRAR INSUCESSO"){failure(s.getString("service_id"))}}}}}
 private fun failure(service:String){reset("Registrar insucesso");val reasons=arrayOf("Ausente","Número não localizado","Local fechado ou ausente","Entrega prejudicada pelo horário","Mercadoria devolvida para o remetente","Recebedor recusa ou não aceita","Funcionário não autorizado para receber mercadorias","Recusa por falta de pedido de compra ou pedido cancelado","Excesso de chuvas ou catástrofes naturais","Cliente mudou de endereço","Insucesso na coleta de devolução");val pick=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,reasons)};root.addView(pick);val notes=field("Observações");root.addView(notes);button("CONFIRMAR INSUCESSO"){task{api.request("/attempts/failure","POST",JSONObject().put("service_id",service).put("reason",reasons[pick.selectedItemPosition]).put("notes",notes.text.toString()).put("event_id",UUID.randomUUID().toString()));main.post{stops()}}}}
 private fun complete(service:String){photo=null;reset("Comprovante");root.addView(label("Fotografe o comprovante com o veículo parado. Identifique quem recebeu e peça assinatura.",15f));val receiver=field("Nome de quem recebeu");val relation=field("Relação com destinatário (se aplicável)");root.addView(receiver);root.addView(relation);val signature=SignatureView(this);root.addView(label("Assinatura na tela"));root.addView(signature,LinearLayout.LayoutParams(-1,300));button("TIRAR FOTO"){camera.launch(null)};button("LIMPAR ASSINATURA"){signature.clear()};button("CONFIRMAR ENTREGA"){val image=photo;val sign=signature.png();if(receiver.text.isBlank()||image==null||sign==null){toast("Informe recebedor, foto e assinatura");return@button};task{val loc=lastLocation();val parts=mutableMapOf("service_id" to service,"receiver" to receiver.text.toString(),"relation" to relation.text.toString(),"event_id" to UUID.randomUUID().toString());if(loc!=null){parts["lat"]=loc.first.toString();parts["lon"]=loc.second.toString()};api.multipart("/attempts/success",parts,image,sign);photo=null;main.post{stops()};toast("Entrega registrada no servidor")}}}
}

class SignatureView(context:android.content.Context):View(context){private val path=Path();private var touched=false;private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xff080808.toInt();strokeWidth=5f;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND};init{setBackgroundColor(-1)}
 override fun onTouchEvent(e:MotionEvent):Boolean{when(e.action){MotionEvent.ACTION_DOWN->{path.moveTo(e.x,e.y);touched=true};MotionEvent.ACTION_MOVE->path.lineTo(e.x,e.y);MotionEvent.ACTION_UP->path.lineTo(e.x,e.y)};invalidate();return true}
 override fun onDraw(canvas:Canvas){canvas.drawPath(path,paint)}
 fun clear(){path.reset();touched=false;invalidate()}
 fun png():ByteArray?{if(!touched||width<=0||height<=0)return null;val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas(bitmap).apply{drawColor(-1);drawPath(path,paint)};val out=ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.PNG,100,out);return out.toByteArray()}
}
