package com.adarsh.tvvoice;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Lightweight, on-demand voice overlay Activity (zero background services).
 * Listens via Android SpeechRecognizer (en-IN / hi-IN) and routes via {@link VoiceRouter}.
 */
public class MainActivity extends Activity {
    private static final int REQ_RECORD_AUDIO = 101;
    private static final String PREFS = "tv_voice_prefs";
    private static final String KEY_LANG = "lang";
    private static final String LANG_EN = "en-IN";
    private static final String LANG_HI = "hi-IN";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private TextView txtStatus;
    private TextView txtHeard;
    private Button btnLang;
    private Button btnRetry;
    private View micCircle;
    private String currentLang = LANG_EN;
    private boolean isListening = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        currentLang = prefs.getString(KEY_LANG, LANG_EN);

        txtStatus = findViewById(R.id.txtStatus);
        txtHeard = findViewById(R.id.txtHeard);
        btnLang = findViewById(R.id.btnLang);
        btnRetry = findViewById(R.id.btnRetry);
        micCircle = findViewById(R.id.micCircle);

        updateLangButton();
        btnLang.setOnClickListener(v -> toggleLanguage());
        btnRetry.setOnClickListener(v -> startListeningFlow());
        btnRetry.requestFocus();

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            txtStatus.setText(R.string.status_unavailable);
            return;
        }
        startListeningFlow();
    }

    private void toggleLanguage() {
        currentLang = LANG_EN.equals(currentLang) ? LANG_HI : LANG_EN;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_LANG, currentLang).apply();
        updateLangButton();
        startListeningFlow();
    }

    private void updateLangButton() {
        btnLang.setText(LANG_HI.equals(currentLang) ? "HI" : "EN");
    }

    private void startListeningFlow() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            txtStatus.setText(R.string.status_no_mic);
            requestPermissions(new String[]{ Manifest.permission.RECORD_AUDIO }, REQ_RECORD_AUDIO);
            return;
        }
        stopRecognizer();

        txtStatus.setText("Starting mic…");
        txtHeard.setVisibility(View.GONE);
        txtHeard.setText("");
        micCircle.setScaleX(0.95f);
        micCircle.setScaleY(0.95f);

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                isListening = true;
                txtStatus.setText("Speak now…");
                micCircle.animate().scaleX(1.1f).scaleY(1.1f).setDuration(200).start();
            }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {
                float scale = 1.0f + Math.max(0f, Math.min(0.22f, rmsdB / 40f));
                micCircle.setScaleX(scale);
                micCircle.setScaleY(scale);
            }
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {
                isListening = false;
                txtStatus.setText(R.string.status_processing);
                micCircle.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180).start();
            }
            @Override public void onError(int error) {
                isListening = false;
                micCircle.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180).start();
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    txtStatus.setText(R.string.status_no_speech);
                } else {
                    txtStatus.setText(getString(R.string.status_unknown));
                }
            }
            @Override public void onResults(Bundle results) {
                isListening = false;
                micCircle.animate().scaleX(1.0f).scaleY(1.0f).setDuration(180).start();
                ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches == null || matches.isEmpty()) {
                    txtStatus.setText(R.string.status_no_speech);
                    return;
                }
                String heard = matches.get(0);
                txtHeard.setText("Heard: \"" + heard + "\"");
                txtHeard.setVisibility(View.VISIBLE);

                VoiceRouter.RouteResult res = VoiceRouter.route(MainActivity.this, heard);
                txtStatus.setText(res.message);
                if (res.asyncWeather) {
                    WeatherLookup.fetch(MainActivity.this, handler, line -> {
                        txtStatus.setText(line);
                        handler.postDelayed(() -> finish(), 6000);
                    });
                } else if (res.matched) {
                    handler.postDelayed(() -> finish(), 650);
                }
            }
            @Override public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    txtHeard.setText(matches.get(0));
                    txtHeard.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onEvent(int eventType, Bundle params) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLang);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLang);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        recognizer.startListening(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_RECORD_AUDIO && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListeningFlow();
        } else {
            txtStatus.setText(R.string.status_no_mic);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            finish();
            return true;
        }
        if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                && !btnLang.hasFocus() && !btnRetry.hasFocus() && !isListening) {
            startListeningFlow();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void stopRecognizer() {
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) {}
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
        isListening = false;
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopRecognizer();
        super.onDestroy();
    }
}
