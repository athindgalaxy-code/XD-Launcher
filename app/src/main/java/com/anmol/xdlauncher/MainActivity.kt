package com.anmol.xdlauncher

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var tvClock: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvDriveState: TextView
    private lateinit var tvGpsStatus: TextView
    private lateinit var tvTrackLabel: TextView
    private lateinit var ivCarAnim: ImageView
    private lateinit var tvSpeed: TextView
    private lateinit var tvTripKm: TextView
    private lateinit var tvMaxSpeed: TextView
    private lateinit var tvVolPercent: TextView
    private lateinit var volumeBar: ProgressBar
    private lateinit var btnPlayPause: Button

    private lateinit var locationManager: LocationManager
    private lateinit var audioManager: AudioManager

    private var lastLocation: Location? = null
    private var totalDistanceMeters = 0f
    private var maxSpeedKmh = 0
    private var isPlaying = false

    private val handler = Handler(Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            val now = Date()
            tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            tvDate.text = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
            updateVolumeDisplay()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        enableImmersiveMode()

        tvClock = findViewById(R.id.tvClock)
        tvDate = findViewById(R.id.tvDate)
        tvDriveState = findViewById(R.id.tvDriveState)
        tvGpsStatus = findViewById(R.id.tvGpsStatus)
        tvTrackLabel = findViewById(R.id.tvTrackLabel)
        ivCarAnim = findViewById(R.id.ivCarAnim)
        tvSpeed = findViewById(R.id.tvSpeed)
        tvTripKm = findViewById(R.id.tvTripKm)
        tvMaxSpeed = findViewById(R.id.tvMaxSpeed)
        tvVolPercent = findViewById(R.id.tvVolPercent)
        volumeBar = findViewById(R.id.volumeBar)
        btnPlayPause = findViewById(R.id.btnPlayPause)

        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        ObjectAnimator.ofFloat(ivCarAnim, "translationY", 0f, -6f, 0f).apply {
            duration = 2400
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        findViewById<Button>(R.id.btnPrev).setOnClickListener {
            bounce(it)
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
        btnPlayPause.setOnClickListener {
            bounce(it)
            isPlaying = !isPlaying
            btnPlayPause.text = if (isPlaying) "⏸" else "▶"
            tvTrackLabel.text = if (isPlaying) "Media Active" else "Bluetooth Audio"
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        findViewById<Button>(R.id.btnNext).setOnClickListener {
            bounce(it)
            sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        }

        findViewById<Button>(R.id.btnVolDown).setOnClickListener {
            bounce(it)
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            updateVolumeDisplay()
            pulseView(volumeBar)
        }
        findViewById<Button>(R.id.btnVolUp).setOnClickListener {
            bounce(it)
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            updateVolumeDisplay()
            pulseView(volumeBar)
        }

        findViewById<Button>(R.id.btnYouTube).setOnClickListener {
            bounce(it)
            launchAppByPackages(listOf("com.google.android.youtube", "org.schabi.newpipe"), "YouTube not installed")
        }
        findViewById<Button>(R.id.btnMaps).setOnClickListener {
            bounce(it)
            launchAppByPackages(listOf("com.google.android.apps.maps"), "Google Maps not installed")
        }
        findViewById<Button>(R.id.btnAllApps).setOnClickListener {
            bounce(it)
            showAppDrawer()
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            bounce(it)
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }

        tvTripKm.setOnLongClickListener {
            totalDistanceMeters = 0f
            lastLocation = null
            tvTripKm.text = "0.0 km  TRIP"
            Toast.makeText(this, "Trip reset", Toast.LENGTH_SHORT).show()
            true
        }
        tvMaxSpeed.setOnLongClickListener {
            maxSpeedKmh = 0
            tvMaxSpeed.text = "0 km/h  MAX"
            Toast.makeText(this, "Max speed reset", Toast.LENGTH_SHORT).show()
            true
        }

        updateVolumeDisplay()
        startGps()
    }

    private fun enableImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun bounce(view: View) {
        view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }.start()
    }

    private fun pulseView(view: View) {
        view.animate().scaleY(1.35f).setDuration(90).withEndAction {
            view.animate().scaleY(1f).setDuration(140).start()
        }.start()
    }

    private fun updateVolumeDisplay() {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val pct = (cur * 100) / max
        ObjectAnimator.ofInt(volumeBar, "progress", volumeBar.progress, pct).apply {
            duration = 150
            start()
        }
        tvVolPercent.text = "VOL $pct%"
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        handler.post(clockRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(clockRunnable)
    }

    private fun sendMediaKey(keyCode: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun launchAppByPackages(packages: List<String>, fallbackMsg: String) {
        for (pkg in packages) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, fallbackMsg, Toast.LENGTH_SHORT).show()
    }

    private fun showAppDrawer() {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = packageManager.queryIntentActivities(intent, 0)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("All Apps")
            .setItems(labels) { _, which ->
                val pkg = apps[which].activityInfo.packageName
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 101)
            return
        }
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 1f, this)
            tvGpsStatus.text = "● GPS..."
        } catch (_: Exception) {
            tvGpsStatus.text = "● NO GPS"
        }
        try {
            locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, this)
        } catch (_: Exception) {
            // Ignore if network location is unavailable
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startGps()
        }
    }

    override fun onLocationChanged(location: Location) {
        val kmh = (location.speed * 3.6f).toInt()
        tvSpeed.text = kmh.toString()
        tvGpsStatus.text = "● GPS LIVE"
        tvDriveState.text = if (kmh >= 3) "CRUISING" else "PARKED"

        val boost = (kmh.coerceAtMost(120) / 120f)
        ivCarAnim.alpha = 0.75f + (boost * 0.25f)
        ivCarAnim.scaleX = 1f + (boost * 0.08f)
        ivCarAnim.scaleY = 1f + (boost * 0.08f)

        if (kmh > maxSpeedKmh) {
            maxSpeedKmh = kmh
            tvMaxSpeed.text = "$maxSpeedKmh km/h  MAX"
        }

        lastLocation?.let { prev ->
            val delta = prev.distanceTo(location)
            if (delta in 1f..500f) {
                totalDistanceMeters += delta
                val km = totalDistanceMeters / 1000f
                tvTripKm.text = String.format(Locale.getDefault(), "%.1f km  TRIP", km)
            }
        }
        lastLocation = location
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Keep launcher pinned
    }
}
