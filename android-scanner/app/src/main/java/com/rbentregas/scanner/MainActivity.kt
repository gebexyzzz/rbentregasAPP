package com.rbentregas.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private lateinit var cameraView: PreviewView
    private lateinit var status: TextView
    private lateinit var count: TextView
    private lateinit var results: TextView
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val executor = Executors.newSingleThreadExecutor()
    private val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    private var provider: ProcessCameraProvider? = null
    private var candidate: Parcel? = null
    private var consecutive = 0
    private var lastSeenAt = 0L
    private var lastNotifiedId = ""
    private val parcels = mutableListOf<Parcel>()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) startCamera() else status.text = "Permita o acesso à câmera para escanear."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(8, 8, 8)); setPadding(16, 24, 16, 16) }
        val title = TextView(this).apply { text = "RB ENTREGAS  •  Scanner"; textSize = 22f; setTextColor(Color.rgb(255, 204, 0)); gravity = Gravity.CENTER }
        root.addView(title)
        count = TextView(this).apply { setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER; setPadding(0, 10, 0, 10) }
        root.addView(count)
        cameraView = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        root.addView(cameraView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 3f))
        status = TextView(this).apply { text = "Aponte para a etiqueta impressa"; textSize = 17f; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(8, 12, 8, 12) }
        root.addView(status)
        val button = Button(this).apply {
            text = "Finalizar leitura e ver caixas"
            setOnClickListener { provider?.unbindAll(); status.text = "Leitura pausada. As caixas estão salvas neste aparelho." }
        }
        root.addView(button)
        root.addView(Button(this).apply { text = "Continuar escaneando"; setOnClickListener { startCamera() } })
        val scroll = ScrollView(this)
        results = TextView(this).apply { setTextColor(Color.WHITE); textSize = 14f; setPadding(8, 8, 8, 8) }
        scroll.addView(results)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 2f))
        setContentView(root)
        refresh()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.CAMERA); return
        }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = cameraView.surfaceProvider }
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor) { frame ->
                    val media = frame.image
                    if (media == null) { frame.close(); return@setAnalyzer }
                    val input = InputImage.fromMediaImage(media, frame.imageInfo.rotationDegrees)
                    recognizer.process(input).addOnSuccessListener { text ->
                        val parsed = LabelParser.parse(text.text)
                        if (parsed != null) consider(parsed)
                        else if (System.currentTimeMillis() - lastSeenAt > 1500) {
                            candidate = null; consecutive = 0
                        }
                    }.addOnFailureListener { status.text = "NÃO IDENTIFICADO — Tente novamente" }
                        .addOnCompleteListener { frame.close() }
                }
                provider?.unbindAll()
                provider?.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                status.text = "Câmera aberta · aponte para uma etiqueta de cada vez"
            } catch (e: Exception) { status.text = "Não foi possível abrir a câmera: ${e.javaClass.simpleName}" }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun consider(parcel: Parcel) {
        val now = System.currentTimeMillis()
        lastSeenAt = now
        if (candidate == parcel) consecutive++ else { candidate = parcel; consecutive = 1 }
        if (consecutive < 3) return
        if (parcels.any { it.id == parcel.id }) {
            if (lastNotifiedId != parcel.id) { status.text = "Caixa já escaneada · mostre a próxima"; lastNotifiedId = parcel.id }
            return
        }
        parcels.add(parcel)
        save()
        refresh()
        status.text = "Caixa registrada! Mostre a próxima etiqueta"
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        lastNotifiedId = parcel.id
    }

    private fun refresh() {
        count.text = "${parcels.size} caixa(s) lida(s)"
        results.text = parcels.joinToString("\n\n") { "#${it.id}  ${it.recipient}\n${it.address}" }
    }

    private fun save() {
        val data = JSONArray()
        parcels.forEach { data.put(JSONObject().put("id", it.id).put("name", it.recipient).put("street", it.street).put("cep", it.cep).put("city", it.city)) }
        getPreferences(MODE_PRIVATE).edit().putString("parcels", data.toString()).apply()
    }

    private fun load() {
        val data = JSONArray(getPreferences(MODE_PRIVATE).getString("parcels", "[]"))
        for (i in 0 until data.length()) data.getJSONObject(i).let {
            parcels.add(Parcel(it.getString("id"), it.getString("name"), it.getString("street"), it.getString("cep"), it.getString("city")))
        }
    }

    override fun onDestroy() { provider?.unbindAll(); recognizer.close(); executor.shutdown(); tone.release(); super.onDestroy() }
}
