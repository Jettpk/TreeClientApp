package com.example.christmastree

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var webView: WebView
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var lastShakeTime = 0L

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyBarColor("#040914")

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#040914"))
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/tree.html")

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    private fun applyBarColor(hex: String) {
        try {
            val c = Color.parseColor(hex)
            window.statusBarColor = c
            window.navigationBarColor = c
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        if (::webView.isInitialized) {
            webView.onResume()
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager?.unregisterListener(this)
        if (::webView.isInitialized) {
            webView.evaluateJavascript("window.onAppPause && window.onAppPause();", null)
            webView.onPause()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val e = event ?: return
        if (e.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = e.values[0]
        val y = e.values[1]
        val z = e.values[2]
        val gForce = sqrt((x * x + y * y + z * z).toDouble()) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (gForce > 2.35 && now - lastShakeTime > 2200L) {
            lastShakeTime = now
            runOnUiThread {
                webView.evaluateJavascript("window.triggerShakeBurst && window.triggerShakeBurst();", null)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    inner class AndroidBridge {

        @JavascriptInterface
        fun vibrate(ms: Long) {
            try {
                val safeMs = ms.coerceIn(10L, 400L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vm.defaultVibrator.vibrate(
                        VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    v.vibrate(
                        VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    v.vibrate(safeMs)
                }
            } catch (_: Exception) {
            }
        }

        @JavascriptInterface
        fun setSystemBarColor(hex: String) {
            runOnUiThread { applyBarColor(hex) }
        }

        @JavascriptInterface
        fun getConfigJson(): String {
            val prefs = getSharedPreferences("tree_client_prefs", Context.MODE_PRIVATE)
            return prefs.getString("config_json", "") ?: ""
        }

        @JavascriptInterface
        fun saveConfigJson(json: String) {
            getSharedPreferences("tree_client_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("config_json", json)
                .apply()
        }

        @JavascriptInterface
        fun getAppVersion(): String = "1.0.0"
    }
}
