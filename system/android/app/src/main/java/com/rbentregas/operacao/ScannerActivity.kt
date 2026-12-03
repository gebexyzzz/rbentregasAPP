package com.rbentregas.operacao

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class ScannerActivity:ComponentActivity(){
 private val api by lazy { Api(this) };private val main=Handler(Looper.getMainLooper());private val executor=Executors.newSingleThreadExecutor()
 private val recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);private val barcodes=BarcodeScanning.getClient()
 private lateinit var info:TextView;private lateinit var count:TextView;private var camera:Camera?=null;private var scanned=0;private var lastText="";private var consecutive=0;private var lastTime=0L;private val sending=AtomicBoolean(false);private val tone=ToneGenerator(AudioManager.STREAM_NOTIFICATION,80)
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);val column=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(14,12,14,12);setBackgroundColor(0xff080808.toInt())};setContentView(column);count=TextView(this).apply{text="0 encomendas identificadas";textSize=20f;setTextColor(0xffffcc00.toInt())};column.addView(count);val preview=PreviewView(this);column.addView(preview,LinearLayout.LayoutParams(-1,0,1f));info=TextView(this).apply{text="Aponte para o nome e endereço na etiqueta";textSize=18f;setTextColor(-1);setPadding(6,12,6,12)};column.addView(info);val torch=Button(this).apply{text="LANTERNA";setOnClickListener{camera?.cameraControl?.enableTorch(camera?.cameraInfo?.torchState?.value!=1)}};column.addView(torch);column.addView(Button(this).apply{text="FINALIZAR E GERAR ROTA";setOnClickListener{startActivity(Intent(this@ScannerActivity,MainActivity::class.java).putExtra("generate",true));finish()}});if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)open(preview)else{info.text="Autorize a câmera nas configurações do Android"}}
 @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
 private fun open(view:PreviewView){val future=ProcessCameraProvider.getInstance(this);future.addListener({val provider=future.get();val preview=Preview.Builder().build().also{it.surfaceProvider=view.surfaceProvider};val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();analysis.setAnalyzer(executor){frame->
   val media=frame.image;if(media==null||sending.get()){frame.close();return@setAnalyzer}
   val input=InputImage.fromMediaImage(media,frame.imageInfo.rotationDegrees)
   barcodes.process(input).addOnCompleteListener{barcodeTask->val code=if(barcodeTask.isSuccessful)barcodeTask.result?.firstOrNull()?.rawValue else null;recognizer.process(input).addOnSuccessListener{result->val text=result.text.trim();if(text.length>25&&text==lastText){consecutive++}else{lastText=text;consecutive=1};if(consecutive>=2&&System.currentTimeMillis()-lastTime>1700){lastTime=System.currentTimeMillis();submit(text,code)}}.addOnCompleteListener{frame.close()}}
  };provider.unbindAll();camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,preview,analysis)},ContextCompat.getMainExecutor(this))}
 private fun submit(ocr:String,barcode:String?){if(!sending.compareAndSet(false,true))return;Thread{try{
  // Pass only routing fields, never whole-label OCR containing documents or unrelated codes.
  val rawLines=ocr.lines().map{it.trim().replace(Regex("(?i)\\b(CPF|RG|CNPJ)\\b.*"),"")}
  val postalIndex=rawLines.indexOfFirst{it.contains(Regex("\\b\\d{5}[- ]?\\d{3}\\b"))}
  val safe=rawLines.filterIndexed{index,it -> (index==postalIndex-1&&it.matches(Regex("^[\\p{L} .'-]{3,120}$")))||it.matches(Regex("(?i)^(DESTINAT[ÁA]RIO|RECEBEDOR|NOME)\\s*:.*"))||it.matches(Regex("(?i)^(RUA|R\\.|AVENIDA|AV\\.|TRAVESSA|ALAMEDA|ESTRADA|RODOVIA|PRAÇA)\\s+.*"))||it.matches(Regex(".*\\b\\d{5}[- ]?\\d{3}\\b.*"))||it.matches(Regex(".*\\b(PR|SC|SP|RS|RJ|MG|MS|MT|GO|DF|ES|BA)\\b.*"))}.joinToString("\n").take(3000)
  val payload=JSONObject().put("ocr_text",safe).put("event_id",UUID.randomUUID().toString());if(barcode!=null)payload.put("barcode",barcode);val result=api.request("/scan","POST",payload);scanned++;main.post{count.text="$scanned encomendas identificadas";info.setTextColor(0xff84e1a6.toInt());info.text=result.optString("address");tone.startTone(ToneGenerator.TONE_PROP_BEEP,140)}}catch(e:Exception){main.post{info.setTextColor(0xffff7777.toInt());info.text="NÃO IDENTIFICADO\nTente novamente. ${e.message?:""}";tone.startTone(ToneGenerator.TONE_PROP_NACK,220)}}finally{lastText="";consecutive=0;sending.set(false)}}.start()}
 override fun onDestroy(){super.onDestroy();executor.shutdown();recognizer.close();barcodes.close();tone.release()}
}
