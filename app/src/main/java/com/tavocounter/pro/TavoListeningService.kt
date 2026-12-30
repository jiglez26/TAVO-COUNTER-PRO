package com.tavocounter.pro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TavoListeningService : Service(), RecognitionListener {
    companion object {
        const val ACTION_START = "com.tavocounter.pro.START"
        const val ACTION_STOP = "com.tavocounter.pro.STOP"
        private const val CHANNEL_ID = "tavo_listener"
        private const val NOTIFICATION_ID = 701
    }

    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var countedThisUtterance = false
    private val handler = Handler()
    private val prefs by lazy { getSharedPreferences("tavo_counter", MODE_PRIVATE) }
    private val restartTask = Runnable { if (listening) beginRecognition() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopListening() else startListening()
        return START_NOT_STICKY
    }

    private fun setStatus(value: String) {
        prefs.edit().putString("status", value).apply()
        updateNotification(value)
    }

    private fun startListening() {
        if (listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            createChannel()
            setStatus("No hay servicio de reconocimiento disponible")
            stopSelf()
            return
        }
        createChannel()
        val notification = buildNotification("Preparando reconocimiento de voz")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else startForeground(NOTIFICATION_ID, notification)
        listening = true
        prefs.edit().putBoolean("listening", true).apply()
        setStatus("Preparando reconocimiento…")
        beginRecognition()
    }

    private fun beginRecognition() {
        if (!listening) return
        handler.removeCallbacks(restartTask)
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also {
                it.setRecognitionListener(this)
            }
            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-MX")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            }
            recognizer?.startListening(speechIntent)
            prefs.edit().putString("status", "Solicitud de escucha enviada").apply()
        } catch (e: Exception) {
            setStatus("No se pudo iniciar: ${e.javaClass.simpleName}")
            scheduleRestart()
        }
    }

    private fun scheduleRestart() {
        if (!listening) return
        handler.removeCallbacks(restartTask)
        handler.postDelayed(restartTask, 900)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        countedThisUtterance = false
        setStatus("Escuchando · Español (México)")
    }

    override fun onBeginningOfSpeech() {
        prefs.edit().putString("status", "Voz detectada · analizando").apply()
    }

    override fun onResults(results: Bundle?) {
        process(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
        setStatus(if (listening) "Procesando resultado · reiniciando escucha" else "Pausado")
        scheduleRestart()
    }

    override fun onPartialResults(partialResults: Bundle?) {
        process(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
    }

    private fun process(matches: ArrayList<String>?) {
        if (countedThisUtterance || matches.isNullOrEmpty()) return
        val found = matches.any { candidate ->
            val normalized = candidate.lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\s]"), " ")
            Regex("\\btavo\\b").containsMatchIn(normalized)
        }
        if (!found) return

        countedThisUtterance = true
        val count = prefs.getInt("count", 0) + 1
        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val oldHistory = prefs.getString("history", "") ?: ""
        prefs.edit()
            .putInt("count", count)
            .putString("history", "$stamp — Tavo\\n$oldHistory")
            .putString("last_detected", stamp)
            .apply()
        setStatus("¡Tavo detectado! Total: $count")
    }

    override fun onError(error: Int) {
        val label = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "error de audio"
            SpeechRecognizer.ERROR_CLIENT -> "error del cliente"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "faltan permisos"
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "error de conexión"
            SpeechRecognizer.ERROR_NO_MATCH -> "no se reconoció una frase"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "reconocedor ocupado"
            SpeechRecognizer.ERROR_SERVER -> "error del servidor de voz"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no se detectó voz"
            else -> "error $error"
        }
        setStatus("Reconocimiento: $label · reintentando")
        scheduleRestart()
    }

    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {
        prefs.edit().putString("status", "Fin de voz · esperando resultado").apply()
    }
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun stopListening() {
        listening = false
        handler.removeCallbacks(restartTask)
        prefs.edit().putBoolean("listening", false).putString("status", "Escucha pausada").apply()
        try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "TAVO Counter", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("TAVO COUNTER PRO")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        listening = false
        handler.removeCallbacks(restartTask)
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        super.onDestroy()
    }
}