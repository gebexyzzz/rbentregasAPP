package com.rbentregas.scanner

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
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
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private lateinit var cameraView: PreviewView
    private lateinit var status: TextView
    private lateinit var count: TextView
    private lateinit var results: LinearLayout
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val executor = Executors.newSingleThreadExecutor()
    private val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
    private var provider: ProcessCameraProvider? = null
    private var candidate: Parcel? = null
    private var consecutive = 0
    private var lastSeenAt = 0L
    private var lastNotifiedId = ""
    private val parcels = mutableListOf<Parcel>()
    private val records = mutableMapOf<String, JSONObject>()
    private var routeOrder = listOf<String>()
    private var coordinates = emptyMap<String, Pair<Double, Double>>()
    private var pendingPhoto: File? = null
    private var photoTaken = false
    private var photoLabel: TextView? = null
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        photoTaken = ok && pendingPhoto?.length()?.let { it > 0L } == true
        if (!photoTaken) pendingPhoto?.delete()
        photoLabel?.text = if (photoTaken) "Foto registrada neste aparelho" else "Foto não registrada. Tente novamente."
    }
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
        root.addView(Button(this).apply { text = "Sugerir ordem das paradas"; setOnClickListener { generateRoute() } })
        root.addView(Button(this).apply { text = "Continuar escaneando"; setOnClickListener { startCamera() } })
        val scroll = ScrollView(this)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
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
        routeOrder = emptyList()
        save()
        refresh()
        status.text = "Caixa registrada! Mostre a próxima etiqueta"
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) vibrator.vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        else { @Suppress("DEPRECATION") vibrator.vibrate(80) }
        lastNotifiedId = parcel.id
    }

    private fun refresh() {
        count.text = "${parcels.size} caixa(s) lida(s)"
        results.removeAllViews()
        val ordered = if (routeOrder.isNotEmpty()) routeOrder.mapNotNull { id -> parcels.firstOrNull { it.id == id } } else parcels
        ordered.forEachIndexed { index, parcel ->
            val record = records[parcel.id]
            val state = record?.optString("state", "Pendente") ?: "Pendente"
            val label = TextView(this).apply {
                text = "${index + 1}. ${parcel.recipient} · $state\n${parcel.address}\nNúmero da rua na etiqueta: ${parcel.houseNumber}"
                setTextColor(Color.WHITE); textSize = 16f; setPadding(8, 16, 8, 8)
            }
            results.addView(label)
            if (state == "Pendente") {
                results.addView(Button(this).apply { text = "Abrir parada no Waze"; setOnClickListener { openWaze(parcel) } })
                results.addView(Button(this).apply { text = "Entregue · registrar comprovante"; setOnClickListener { proof(parcel) } })
                results.addView(Button(this).apply { text = "Insucesso"; setOnClickListener { failure(parcel) } })
            }
        }
    }

    private fun save() {
        val data = JSONArray()
        parcels.forEach { data.put(JSONObject().put("id", it.id).put("name", it.recipient).put("street", it.street).put("cep", it.cep).put("city", it.city)) }
        val recordJson = JSONObject()
        records.forEach { (key, value) -> recordJson.put(key, value) }
        getPreferences(MODE_PRIVATE).edit().putString("parcels", data.toString())
            .putString("records", recordJson.toString())
            .putString("route", JSONArray(routeOrder).toString()).apply()
    }

    private fun load() {
        val data = JSONArray(getPreferences(MODE_PRIVATE).getString("parcels", "[]"))
        for (i in 0 until data.length()) data.getJSONObject(i).let {
            parcels.add(Parcel(it.getString("id"), it.getString("name"), it.getString("street"), it.getString("cep"), it.getString("city")))
        }
        val saved = JSONObject(getPreferences(MODE_PRIVATE).getString("records", "{}") ?: "{}")
        saved.keys().forEach { records[it] = saved.getJSONObject(it) }
        val route = JSONArray(getPreferences(MODE_PRIVATE).getString("route", "[]"))
        routeOrder = (0 until route.length()).map { route.getString(it) }
    }

    private fun generateRoute() {
        val active = parcels.filter { records[it.id]?.optString("state") == null }
        if (active.isEmpty()) { status.text = "Nenhuma parada pendente"; return }
        provider?.unbindAll()
        status.text = "Conferindo número, CEP e cidade de todas as paradas…"
        executor.execute {
            val suggestion = RoutePlanner.suggest(this, active)
            runOnUiThread {
                if (suggestion.missingAddresses.isNotEmpty()) {
                    routeOrder = emptyList()
                    coordinates = emptyMap()
                    status.text = "Sem rota automática: localização exata não confirmada nas caixas ${suggestion.missingAddresses.joinToString()}. Confira endereço e número."
                } else {
                    routeOrder = suggestion.orderedIds + parcels.filter { it.id !in suggestion.orderedIds }.map { it.id }
                    coordinates = suggestion.coordinates
                    status.text = "Ordem sugerida por distância desde a base. Não considera ruas nem trânsito; confira cada parada."
                }
                save(); refresh()
            }
        }
    }

    private fun openWaze(parcel: Parcel) {
        status.text = "Conferindo destino e número antes de abrir o Waze…"
        executor.execute {
            val verified = RoutePlanner.suggest(this, listOf(parcel)).coordinates[parcel.id]
            runOnUiThread {
                if (verified == null) {
                    status.text = "Não foi possível confirmar o número ${parcel.houseNumber} no mapa. Navegação bloqueada; confira esta parada."
                    return@runOnUiThread
                }
                confirmWaze(parcel, verified)
            }
        }
    }

    private fun confirmWaze(parcel: Parcel, destination: Pair<Double, Double>) {
        AlertDialog.Builder(this).setTitle("Confira o número da rua")
            .setMessage("A etiqueta foi lida como:\n${parcel.address}\n\nNúmero: ${parcel.houseNumber}. O mapa confirmou os campos do endereço, mas a posição pode ser aproximada. Confira o destino exibido no Waze antes de dirigir.")
            .setNegativeButton("Cancelar", null).setPositiveButton("Abrir Waze") { _, _ ->
                val url = "https://waze.com/ul?ll=${destination.first},${destination.second}&navigate=yes"
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                catch (_: Exception) { status.text = "Não foi possível abrir o Waze." }
            }.show()
    }

    private fun failure(parcel: Parcel) {
        val reasons = arrayOf("Ausente", "Número não localizado", "Local fechado/ausente", "Horário", "Devolvida", "Recusa", "Não autorizado", "Pedido cancelado", "Chuvas/catástrofes", "Mudou endereço", "Insucesso na coleta de devolução")
        AlertDialog.Builder(this).setTitle("Motivo do insucesso")
            .setItems(reasons) { _, selected ->
                AlertDialog.Builder(this).setTitle("Confirmar insucesso")
                    .setMessage("${parcel.address}\nMotivo: ${reasons[selected]}")
                    .setNegativeButton("Voltar", null).setPositiveButton("Registrar") { _, _ ->
                        records[parcel.id] = JSONObject().put("state", "Insucesso").put("reason", reasons[selected]).put("at", System.currentTimeMillis())
                        save(); refresh()
                    }.show()
            }.show()
    }

    private fun proof(parcel: Parcel) {
        provider?.unbindAll()
        photoTaken = false
        pendingPhoto = null
        val contents = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 8) }
        val name = EditText(this).apply { hint = "Nome de quem recebeu" }
        val relation = EditText(this).apply { hint = "Vínculo: próprio, familiar, portaria…" }
        val sign = SignatureView(this)
        val pictureState = TextView(this).apply { text = "Foto do comprovante obrigatória" }
        photoLabel = pictureState
        contents.addView(name); contents.addView(relation)
        contents.addView(TextView(this).apply { text = "Assinatura de quem recebeu:" })
        contents.addView(sign)
        contents.addView(Button(this).apply { text = "Limpar assinatura"; setOnClickListener { sign.clear() } })
        contents.addView(Button(this).apply { text = "Fotografar comprovante"; setOnClickListener {
            val folder = File(filesDir, "proofs").apply { mkdirs() }
            pendingPhoto = File(folder, "${parcel.id}-${System.currentTimeMillis()}.jpg")
            photoTaken = false
            takePhoto.launch(FileProvider.getUriForFile(this@MainActivity, "$packageName.files", pendingPhoto!!))
        } })
        contents.addView(pictureState)
        val dialog = AlertDialog.Builder(this).setTitle("Confirmar entrega · ${parcel.id}")
            .setMessage("${parcel.address}\nConfira o número: ${parcel.houseNumber}")
            .setView(ScrollView(this).apply { addView(contents) })
            .setNegativeButton("Cancelar", null).setPositiveButton("Salvar entrega", null).create()
        dialog.setOnDismissListener { photoLabel = null; if (!photoTaken) pendingPhoto?.delete() }
        dialog.setOnShowListener { dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (name.text.isBlank() || relation.text.isBlank() || !sign.hasSignature || !photoTaken) {
                pictureState.text = "Informe nome, vínculo, assinatura e tire a foto antes de salvar."
                return@setOnClickListener
            }
            val signature = File(filesDir, "proofs/${parcel.id}-${System.currentTimeMillis()}-assinatura.png")
            try {
                FileOutputStream(signature).use { sign.snapshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                records[parcel.id] = JSONObject().put("state", "Entregue")
                    .put("receiver", name.text.toString().trim()).put("relation", relation.text.toString().trim())
                    .put("photo", pendingPhoto!!.name).put("signature", signature.name)
                    .put("at", System.currentTimeMillis())
                save(); refresh(); dialog.dismiss()
            } catch (_: Exception) { pictureState.text = "Não foi possível salvar o comprovante. Tente novamente." }
        } }
        dialog.show()
    }

    override fun onDestroy() { provider?.unbindAll(); recognizer.close(); executor.shutdown(); tone.release(); super.onDestroy() }
}
