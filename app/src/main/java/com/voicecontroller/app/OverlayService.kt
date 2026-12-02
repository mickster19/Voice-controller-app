package com.voicecontroller.app

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.Toast

class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var speechRecognizer: SpeechRecognizer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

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
            y = 300
        }

        val inflater = LayoutInflater.from(this)
        bubbleView = inflater.inflate(R.layout.overlay_bubble, null)
        val micBtn = bubbleView?.findViewById<ImageButton>(R.id.bubbleMicBtn)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        micBtn?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        moved = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager?.updateViewLayout(bubbleView, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        startOverlayVoiceRecognition()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(bubbleView, params)
    }

    private fun startOverlayVoiceRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "SpeechRecognizer haipatikani", Toast.LENGTH_SHORT).show()
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Toast.makeText(applicationContext, "Sikiliza... (EN / SW)", Toast.LENGTH_SHORT).show()
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    Toast.makeText(applicationContext, "Sikuelewa sauti ($error)", Toast.LENGTH_SHORT).show()
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull().orEmpty()
                    if (spoken.isNotEmpty()) {
                        executeSpokenCommand(spoken)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val prefs = getSharedPreferences("voice_prefs", MODE_PRIVATE)
        val langCode = prefs.getString("lang_code", "sw-TZ") ?: "sw-TZ"

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langCode)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langCode)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun executeSpokenCommand(spoken: String) {
        val parsed = CommandEngine.parse(spoken)
        val acc = ScreenActionAccessibilityService.instance

        when (parsed.action) {
            "open_app" -> {
                val target = parsed.target
                if (target != null && CommandEngine.openInstalledApp(this, target)) {
                    Toast.makeText(this, "Imefungua: $target", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "App haijapatikana: ${target ?: spoken}", Toast.LENGTH_SHORT).show()
                }
            }
            "scroll_down" -> {
                if (acc != null) {
                    acc.performScroll(down = true)
                } else {
                    Toast.makeText(this, "Washa Accessibility Service kwanza", Toast.LENGTH_SHORT).show()
                }
            }
            "scroll_up" -> {
                if (acc != null) {
                    acc.performScroll(down = false)
                } else {
                    Toast.makeText(this, "Washa Accessibility Service kwanza", Toast.LENGTH_SHORT).show()
                }
            }
            "back" -> {
                if (acc != null) acc.performBackAction()
                else Toast.makeText(this, "Washa Accessibility Service kwanza", Toast.LENGTH_SHORT).show()
            }
            "home" -> {
                if (acc != null) acc.performHomeAction()
                else Toast.makeText(this, "Washa Accessibility Service kwanza", Toast.LENGTH_SHORT).show()
            }
            else -> {
                Toast.makeText(this, "Amri haijatambuliwa: \"$spoken\"", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        bubbleView?.let { windowManager?.removeView(it) }
        super.onDestroy()
    }
}
