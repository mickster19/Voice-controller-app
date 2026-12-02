package com.voicecontroller.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast

class OverlayService : Service() {

    companion object {
        const val ACTION_SET_MIC_ALWAYS_ON = "com.voicecontroller.app.SET_MIC_ALWAYS_ON"
        const val ACTION_SET_LANG = "com.voicecontroller.app.SET_LANG"
        const val EXTRA_MIC_ENABLED = "extra_mic_enabled"
        const val EXTRA_LANG = "extra_lang"
        private const val CHANNEL_ID = "voice_overlay_channel"
        private const val NOTIF_ID = 101
    }

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var statusText: TextView? = null
    private var micButton: View? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var micAlwaysOn = true
    private var currentLang = "sw-TZ"
    private var isDestroyed = false

    private val restartRunnable = Runnable {
        if (!isDestroyed && micAlwaysOn) {
            startListeningInternal()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        setupBubbleView()
        initSpeechRecognizer()
        if (micAlwaysOn) {
            scheduleRestart(250L)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SET_MIC_ALWAYS_ON -> {
                val enabled = intent.getBooleanExtra(EXTRA_MIC_ENABLED, true)
                setMicAlwaysOn(enabled)
            }
            ACTION_SET_LANG -> {
                val lang = intent.getStringExtra(EXTRA_LANG)
                if (!lang.isNullOrBlank()) {
                    currentLang = lang
                    if (micAlwaysOn) {
                        restartListeningNow()
                    }
                }
            }
            else -> {
                if (micAlwaysOn && !isListening) {
                    scheduleRestart(300L)
                }
            }
        }
        return START_STICKY
    }

    private fun setMicAlwaysOn(enabled: Boolean) {
        micAlwaysOn = enabled
        mainHandler.removeCallbacks(restartRunnable)
        if (enabled) {
            updateUiState(listening = false, label = "MIC ON")
            scheduleRestart(200L)
        } else {
            isListening = false
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            updateUiState(listening = false, label = "MIC OFF")
        }
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateUiState(listening = false, label = "NO STT")
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    updateUiState(listening = true, label = "LISTENING")
                }

                override fun onBeginningOfSpeech() {
                    isListening = true
                    updateUiState(listening = true, label = "SPEAKING")
                }

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListening = false
                    updateUiState(listening = false, label = if (micAlwaysOn) "MIC ON" else "MIC OFF")
                }

                override fun onError(error: Int) {
                    isListening = false
                    if (!micAlwaysOn || isDestroyed) {
                        updateUiState(listening = false, label = "MIC OFF")
                        return
                    }
                    updateUiState(listening = false, label = "MIC ON")
                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 400L
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 900L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            micAlwaysOn = false
                            updateUiState(listening = false, label = "NO MIC PERM")
                            return
                        }
                        else -> 700L
                    }
                    scheduleRestart(delayMs)
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull().orEmpty().trim()
                    if (spoken.isNotEmpty()) {
                        handleVoiceCommand(spoken)
                    }
                    if (micAlwaysOn && !isDestroyed) {
                        scheduleRestart(350L)
                    } else {
                        updateUiState(listening = false, label = "MIC OFF")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isDestroyed || !micAlwaysOn) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun restartListeningNow() {
        mainHandler.removeCallbacks(restartRunnable)
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        isListening = false
        scheduleRestart(250L)
    }

    private fun startListeningInternal() {
        if (isDestroyed || !micAlwaysOn) return
        if (speechRecognizer == null) {
            initSpeechRecognizer()
        }
        val recognizer = speechRecognizer ?: return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLang)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            initSpeechRecognizer()
            scheduleRestart(800L)
        }
    }

    private fun handleVoiceCommand(spokenText: String) {
        val parsed = CommandEngine.parse(spokenText)
        when (parsed.action) {
            "open_app" -> {
                val target = parsed.target
                if (target.isNullOrBlank()) {
                    showToast("Sema jina la app: $spokenText")
                } else {
                    val opened = CommandEngine.openInstalledApp(this, target)
                    if (!opened) {
                        showToast("Haikupatikana app ya: $target")
                    }
                }
            }
            "scroll_down" -> {
                val ok = ScreenActionAccessibilityService.instance?.scrollDown() == true
                if (!ok) showToast("Washa Accessibility Service")
            }
            "scroll_up" -> {
                val ok = ScreenActionAccessibilityService.instance?.scrollUp() == true
                if (!ok) showToast("Washa Accessibility Service")
            }
            "back" -> {
                val ok = ScreenActionAccessibilityService.instance?.pressBack() == true
                if (!ok) showToast("Washa Accessibility Service")
            }
            "home" -> {
                val ok = ScreenActionAccessibilityService.instance?.pressHome() == true
                if (!ok) showToast("Washa Accessibility Service")
            }
            else -> {
                showToast("Imesikika: $spokenText")
            }
        }
    }

    private fun setupBubbleView() {
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.overlay_bubble, null)
        bubbleView = view

        val statusResId = resources.getIdentifier("bubbleMicBtn", "id", packageName)
        val btnResId = resources.getIdentifier("bubbleMicBtn", "id", packageName)

        statusText = if (statusResId != 0) view.findViewById<TextView>(statusResId) else null
        micButton = if (btnResId != 0) view.findViewById<View>(btnResId) else view

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 260
        }

        micButton?.setOnClickListener {
            setMicAlwaysOn(!micAlwaysOn)
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (kotlin.math.abs(dx) > 8 || kotlin.math.abs(dy) > 8) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        try {
                            windowManager.updateViewLayout(view, params)
                        } catch (_: Exception) {
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        try {
            windowManager.addView(view, params)
            updateUiState(listening = false, label = if (micAlwaysOn) "MIC ON" else "MIC OFF")
        } catch (_: Exception) {
        }
    }

    private fun updateUiState(listening: Boolean, label: String) {
        mainHandler.post {
            statusText?.text = label
            micButton?.alpha = if (listening || micAlwaysOn) 1.0f else 0.55f
        }
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Voice Controller Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Voice Controller EN/SW")
            .setContentText("Mic iko tayari kusikiliza mfululizo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isDestroyed = true
        micAlwaysOn = false
        mainHandler.removeCallbacks(restartRunnable)
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
        super.onDestroy()
    }
}
