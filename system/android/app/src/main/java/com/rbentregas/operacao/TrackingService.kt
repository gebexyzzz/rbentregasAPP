package com.rbentregas.operacao

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import org.json.JSONObject

class TrackingService:Service(){private lateinit var manager:LocationManager;private val listener=LocationListener { location:Location ->Thread{try{Api(this).request("/gps","POST",JSONObject().put("lat",location.latitude).put("lon",location.longitude).put("accuracy_m",location.accuracy.toDouble()))}catch(_:Exception){/* last signal stays stale in administration */}}.start() }
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onCreate(){super.onCreate();val channel=NotificationChannel("rb_shift","Localização durante expediente",NotificationManager.IMPORTANCE_LOW);(getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel);val intent=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE);val notification=Notification.Builder(this,"rb_shift").setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("RB Entregas · expediente ativo").setContentText("Sua localização está sendo compartilhada com a administração").setContentIntent(intent).setOngoing(true).build();if(Build.VERSION.SDK_INT>=29)startForeground(110,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)else startForeground(110,notification);manager=getSystemService(LOCATION_SERVICE) as LocationManager;if(ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED){try{manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,15000L,15f,listener)}catch(_:Exception){};try{manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER,15000L,15f,listener)}catch(_:Exception){}}}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int)=START_NOT_STICKY
 override fun onDestroy(){if(::manager.isInitialized)manager.removeUpdates(listener);super.onDestroy()}
}
