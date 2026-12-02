package com.voicecontroller.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private var overlayRunning = false

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            updateStatusText()
            Toast.makeText(
                this,
                if (granted) "Ruhusa ya Mic imetolewa" else "Ruhusa ya Mic imekataliwa",
                Toast.LENGTH_SHORT
            ).show()
        }

    private val voiceActivityLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = matches?.firstOrNull().orEmpty()
                if (spoken.isNotEmpty()) {
                    handleDirectCommand(spoken)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        val langSpinner = findViewById<Spinner>(R.id.langSpinner)
        val btnMic = findViewById<Button>(R.id.btnMicPermission)
        val btnOverlay = findViewById<Button>(R.id.btnOverlayPermission)
        val btnAcc = findViewById<Button>(R.id.btnAccessibility)
        val btnToggleOverlay = findViewById<Button>(R.id.btnToggleOverlay)
        val btnListenNow = findViewById<Button>(R.id.btnListenNow)

        val languages = listOf(
            "Kiswahili (sw-TZ)" to "sw-TZ",
            "English (en-US)" to "en-US"
        )
        val prefs = getSharedPreferences("voice_prefs", MODE_PRIVATE)
        val savedCode = prefs.getString("lang_code", "sw-TZ") ?: "sw-TZ"

        langSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            languages.map { it.first }
        )
        langSpinner.setSelection(languages.indexOfFirst { it.second == savedCode }.coerceAtLeast(0))

        langSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                prefs.edit().putString("lang_code", languages[position].second).apply()
                updateStatusText()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnMic.setOnClickListener {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        btnOverlay.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Ruhusa ya Overlay tayari ipo", Toast.LENGTH_SHORT).show()
            }
        }

        btnAcc.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnToggleOverlay.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Toa ruhusa ya Overlay kwanza (Hatua ya 2)", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val serviceIntent = Intent(this, OverlayService::class.java)
            if (!overlayRunning) {
                startService(serviceIntent)
                overlayRunning = true
                Toast.makeText(this, "Floating bubble imewashwa", Toast.LENGTH_SHORT).show()
            } else {
                stopService(serviceIntent)
                overlayRunning = false
                Toast.makeText(this, "Floating bubble imezimwa", Toast.LENGTH_SHORT).show()
            }
            updateStatusText()
        }

        btnListenNow.setOnClickListener {
            val langCode = prefs.getString("lang_code", "sw-TZ") ?: "sw-TZ"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langCode)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Sema amri (EN / SW): mf. Open TikTok / Fungua eFootball")
            }
            voiceActivityLauncher.launch(intent)
        }

        updateStatusText()
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
    }

    private fun handleDirectCommand(spoken: String) {
        val parsed = CommandEngine.parse(spoken)
        when (parsed.action) {
            "open_app" -> {
                val target = parsed.target
                if (target != null && CommandEngine.openInstalledApp(this, target)) {
                    tvStatus.text = "Imefungua '$target' (kutoka: \"$spoken\")"
                } else {
                    tvStatus.text = "Sikupata app '${target ?: spoken}' kwenye simu"
                }
            }
            "scroll_down" -> {
                ScreenActionAccessibilityService.instance?.performScroll(down = true)
                tvStatus.text = "Amri: Scroll Down (\"$spoken\")"
            }
            "scroll_up" -> {
                ScreenActionAccessibilityService.instance?.performScroll(down = false)
                tvStatus.text = "Amri: Scroll Up (\"$spoken\")"
            }
            "back" -> {
                ScreenActionAccessibilityService.instance?.performBackAction()
                tvStatus.text = "Amri: Back (\"$spoken\")"
            }
            "home" -> {
                ScreenActionAccessibilityService.instance?.performHomeAction()
                tvStatus.text = "Amri: Home (\"$spoken\")"
            }
            else -> {
                tvStatus.text = "Haijatambuliwa: \"$spoken\""
            }
        }
    }

    private fun updateStatusText() {
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else true
        val accOk = ScreenActionAccessibilityService.instance != null
        val langCode = getSharedPreferences("voice_prefs", MODE_PRIVATE).getString("lang_code", "sw-TZ")

        tvStatus.text = """
            Lugha ya Sauti: $langCode
            Microphone: ${if (micOk) "IMEWASHWA" else "HAJAWASHWA"}
            Overlay: ${if (overlayOk) "IMEWASHWA" else "HAJAWASHWA"}
            Accessibility: ${if (accOk) "IMEWASHWA" else "HAJAWASHWA"}
            Floating Bubble: ${if (overlayRunning) "INAFANYA KAZI" else "IMEZIMWA"}
        """.trimIndent()
    }
}
