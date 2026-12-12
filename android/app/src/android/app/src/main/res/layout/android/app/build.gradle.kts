package com.hablamos.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var prefs: SharedPreferences
    private lateinit var tts: TextToSpeech
    private var speechRecognizer: SpeechRecognizer? = null

    // Layouts (3 Screens)
    private lateinit var layoutHome: LinearLayout
    private lateinit var layoutConversation: LinearLayout
    private lateinit var layoutVocabulary: LinearLayout

    // UI Elements
    private lateinit var txtSpeechResult: TextView
    private lateinit var edtWordInput: EditText
    private lateinit var txtSavedVocabulary: TextView

    companion object {
        private const val REQUEST_RECORD_AUDIO_PERMISSION = 200
        private const val CHANNEL_ID = "hablamos_daily_reminder"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize SharedPreferences
        prefs = getSharedPreferences("HablamosPrefs", Context.MODE_PRIVATE)

        // Initialize TextToSpeech
        tts = TextToSpeech(this, this)

        // Initialize SpeechRecognizer
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {
                    txtSpeechResult.text = "Escuchando..."
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    txtSpeechResult.text = "Error al reconocer voz. Inténtalo de nuevo."
                }
                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val spokenText = matches[0]
                        txtSpeechResult.text = "Has dicho: \"$spokenText\" ¡Excelente pronunciación!"
                        saveOfflineVocabulary("Pronunciado: $spokenText")
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        // Bind Layouts
        layoutHome = findViewById(R.id.layoutHome)
        layoutConversation = findViewById(R.id.layoutConversation)
        layoutVocabulary = findViewById(R.id.layoutVocabulary)

        // Bind Navigation Buttons
        findViewById<Button>(R.id.navHome).setOnClickListener { showScreen(1) }
        findViewById<Button>(R.id.navConversation).setOnClickListener { showScreen(2) }
        findViewById<Button>(R.id.navVocabulary).setOnClickListener { showScreen(3) }

        // Bind Lesson Audio Buttons
        findViewById<Button>(R.id.btnPlayLesson1).setOnClickListener {
            speakOut("Hola. Bienvenidos a Hablamos. Lección 1: Saludos y Presentaciones.")
        }
        findViewById<Button>(R.id.btnPlayLesson2).setOnClickListener {
            speakOut("Por favor, un café con leche y un cruasán, gracias.")
        }

        // Bind Speech Button
        txtSpeechResult = findViewById(R.id.txtSpeechResult)
        findViewById<Button>(R.id.btnSpeak).setOnClickListener {
            checkAudioPermissionAndStartListening()
        }

        // Bind Vocabulary Saving
        edtWordInput = findViewById(R.id.edtWordInput)
        txtSavedVocabulary = findViewById(R.id.txtSavedVocabulary)
        findViewById<Button>(R.id.btnSaveOffline).setOnClickListener {
            val word = edtWordInput.text.toString().trim()
            if (word.isNotEmpty()) {
                saveOfflineVocabulary(word)
                edtWordInput.text.clear()
                Toast.makeText(this, "Guardado offline correctamente", Toast.LENGTH_SHORT).show()
            }
        }

        // Load saved offline vocabulary
        loadSavedVocabulary()

        // Create notification channel & trigger daily reminder
        createNotificationChannel()
        sendDailyReminderNotification()
    }

    private fun showScreen(screenNumber: Int) {
        layoutHome.visibility = if (screenNumber == 1) View.VISIBLE else View.GONE
        layoutConversation.visibility = if (screenNumber == 2) View.VISIBLE else View.GONE
        layoutVocabulary.visibility = if (screenNumber == 3) View.VISIBLE else View.GONE
        if (screenNumber == 3) {
            loadSavedVocabulary()
        }
    }

    private fun speakOut(text: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("es", "ES"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Toast.makeText(this, "Idioma español no soportado en TTS", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkAudioPermissionAndStartListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO_PERMISSION)
        } else {
            startVoiceRecognition()
        }
    }

    private fun startVoiceRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla ahora en español...")
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            txtSpeechResult.text = "Error al iniciar el reconocimiento de voz."
        }
    }

    private fun saveOfflineVocabulary(item: String) {
        val existing = prefs.getString("saved_vocab", "") ?: ""
        val updated = if (existing.isEmpty()) item else "$existing\n$item"
        prefs.edit().putString("saved_vocab", updated).apply()
        loadSavedVocabulary()
    }

    private fun loadSavedVocabulary() {
        val saved = prefs.getString("saved_vocab", "Aún no hay elementos guardados offline.")
        txtSavedVocabulary.text = saved
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Hablamos Daily Reminder"
            val descriptionText = "Notificación diaria matutina para tu lección de español"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun sendDailyReminderNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                return
            }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle("¡Hora de practicar español! 🇪🇸")
            .setContentText("Tu lección diaria de Hablamos te espera. ¡Mantén tu racha!")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(this)) {
            notify(1001, builder.build())
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_AUDIO_PERMISSION) {
            if ((grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)) {
                startVoiceRecognition()
            } else {
                Toast.makeText(this, "Se requiere permiso de micrófono para la práctica de voz", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}
