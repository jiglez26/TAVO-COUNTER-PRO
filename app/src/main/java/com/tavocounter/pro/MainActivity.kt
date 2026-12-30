package com.tavocounter.pro

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var countView: TextView
    private lateinit var statusView: TextView
    private val prefs by lazy { getSharedPreferences("tavo_counter", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() {
            if (::countView.isInitialized) { updateCount(); updateStatus() }
            handler.postDelayed(this, 500)
        }
    }
    private val requestCode = 41

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        updateCount()
        requestNeededPermissions()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(Color.rgb(8, 12, 27))
        }
        val title = TextView(this).apply {
            text = "TAVO  /  COUNTER PRO"
            textSize = 23f
            setTextColor(Color.rgb(69, 225, 255))
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "DETECCIÓN DE VOZ · ESPAÑOL"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 38)
        }
        countView = TextView(this).apply {
            text = "0"
            textSize = 76f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val countLabel = TextView(this).apply {
            text = "VECES QUE SE HA DETECTADO «TAVO»"
            textSize = 12f
            setTextColor(Color.rgb(69, 225, 255))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 35)
        }
        statusView = TextView(this).apply {
            text = "MICRÓFONO EN ESPERA"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }
        val start = makeButton("INICIAR ESCUCHA") {
            if (hasAudioPermission()) {
                val i = Intent(this, TavoListeningService::class.java).setAction(TavoListeningService.ACTION_START)
                try {
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                    statusView.text = "INICIANDO MICRÓFONO…"
                } catch (e: Exception) {
                    statusView.text = "NO SE PUDO INICIAR: " + e.javaClass.simpleName
                    Toast.makeText(this, "No se pudo iniciar el servicio. Revisa permisos.", Toast.LENGTH_LONG).show()
                }
            } else requestNeededPermissions()
        }
        val stop = makeButton("PAUSAR") {
            startService(Intent(this, TavoListeningService::class.java).setAction(TavoListeningService.ACTION_STOP))
            statusView.text = "ESCUCHA PAUSADA"
        }
        val reset = makeButton("REINICIAR CONTADOR") {
            prefs.edit().putInt("count", 0).putString("history", "").apply()
            updateCount()
            Toast.makeText(this, "Contador reiniciado", Toast.LENGTH_SHORT).show()
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(countView)
        root.addView(countLabel)
        root.addView(statusView)
        root.addView(start)
        root.addView(stop)
        root.addView(reset)
        val note = TextView(this).apply {
            text = "La escucha utiliza el micrófono del teléfono. Android mostrará una notificación mientras esté activa."
            textSize = 11f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        root.addView(note)
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
        val p = LinearLayout.LayoutParams(-1, -2)
        p.setMargins(0, 7, 0, 7)
        layoutParams = p
    }

    private fun hasAudioPermission() =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestNeededPermissions() {
        val missing = mutableListOf<String>()
        if (!hasAudioPermission()) missing.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), requestCode)
    }

    private fun updateCount() {
        countView.text = prefs.getInt("count", 0).toString()
    }

    private fun updateStatus() {
        val value = prefs.getString("status", null)
        if (!value.isNullOrBlank()) statusView.text = value.uppercase()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTask)
        super.onPause()
    }
}
