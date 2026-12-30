package com.tavocounter.pro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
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
    private val prefs by lazy { getSharedPreferences("tavo_counter", MODE_PRIVATE) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopListening()
            else -> startListening()
        }
        return START_NOT_STICKY
    }

    private fun startListening() {
        if (listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            createChannel()
            getSystemService(NotificationManager::class.java).notify(
                NOTIFICATION_ID, buildNotification("No hay servicio de reconocimiento de voz disponible")
            )
            stopSelf()
            return
        }
        createChannel()
        val notification = buildNotification("Iniciando reconocimiento de voz")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else startForeground(NOTIFICATION_ID, notification)
        listening = true
        beginRecognition()
    }

    private fun beginRecognition() {
        if (!listening) return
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
        } catch (_: Exception) {
            updateNotification("No se pudo iniciar el reconocimiento; reintentando")
            scheduleRestart()
        }
    }

    private fun scheduleRestart() {
        if (!listening) return
        Handler(mainLooper).postDelayed({
            if (listening) beginRecognition()
        }, 1200)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        countedThisUtterance = false
        updateNotification("Escuchando · Español (México)")
    }

    override fun onResults(results: Bundle?) {
        process(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
        scheduleRestart()
    }

    override fun onPartialResults(partialResults: Bundle?) {
        process(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
    }

    private fun process(matches: ArrayList<String>?) {
        if (countedThisUtterance) return
        val text = matches?.firstOrNull()?.lowercase(Locale.ROOT) ?: return
        val normalized = text.replace(Regex("[^\\p{L}\\s]"), " ")
        if (!Regex("\\btavo\\b").containsMatchIn(normalized)) return

        countedThisUtterance = true
        val count = prefs.getInt("count", 0) + 1
        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val oldHistory = prefs.getString("history", "") ?: ""
        prefs.edit().putInt("count", count).putString("history", "$stamp — Tavo\\n$oldHistory").apply()
        updateNotification("¡Tavo detectado! Total: $count")
    }

    override fun onError(error: Int) {
        updateNotification("Error de reconocimiento ($error); reintentando")
        scheduleRestart()
    }

    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun stopListening() {
        listening = false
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
        try { recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        super.onDestroy()
    }
}
