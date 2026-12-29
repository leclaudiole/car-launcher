package com.example.carlauncher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), LocationListener {

    // 讀曲目用的空殼服務（不處理通知本身）
    class MediaListener : NotificationListenerService()

    private lateinit var tvSpeed: TextView
    private lateinit var tvTime: TextView
    private lateinit var tvDate: TextView
    private lateinit var tvTrack: TextView
    private lateinit var locationManager: LocationManager
    private lateinit var audioManager: AudioManager

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("bind", MODE_PRIVATE) }
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.TAIWAN)
    private val dateFmt = SimpleDateFormat("yyyy/MM/dd EEEE", Locale.TAIWAN)

    private val clockTask = object : Runnable {
        override fun run() {
            val now = Date()
            tvTime.text = timeFmt.format(now)
            tvDate.text = dateFmt.format(now)
            updateTrack()
            handler.postDelayed(this, 5000) // 5 秒刷新一次即可
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        tvSpeed = findViewById(R.id.tvSpeed)
        tvTime = findViewById(R.id.tvTime)
        tvDate = findViewById(R.id.tvDate)
        tvTrack = findViewById(R.id.tvTrack)
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

        // 按鈕圓角色塊（程式產生，不用圖片資源）
        styleButton(R.id.btnNav, "#1565C0")
        styleButton(R.id.btnCam, "#2E7D32")
        styleButton(R.id.btnApps, "#37474F")
        styleButton(R.id.btnPrev, "#263238")
        styleButton(R.id.btnPlay, "#263238")
        styleButton(R.id.btnNext, "#263238")

        findViewById<Button>(R.id.btnPrev).setOnClickListener { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        findViewById<Button>(R.id.btnPlay).setOnClickListener { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<Button>(R.id.btnNext).setOnClickListener { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        findViewById<android.view.View>(R.id.musicPanel).setOnLongClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); true
        }

        val btnNav = findViewById<Button>(R.id.btnNav)
        btnNav.setOnClickListener { launchNavAndSpeed() }
        btnNav.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setTitle("設定綁定")
                .setItems(arrayOf("設定導航 App", "設定測速 App")) { _, which ->
                    pickApp(if (which == 0) "nav_pkg" else "speed_pkg")
                }.show()
            true
        }

        val btnCam = findViewById<Button>(R.id.btnCam)
        btnCam.setOnClickListener {
            val pkg = prefs.getString("cam_pkg", null)
            if (pkg == null) toast("請先長按此按鈕綁定前車影像 App") else launchPkg(pkg)
        }
        btnCam.setOnLongClickListener { pickApp("cam_pkg"); true }

        findViewById<Button>(R.id.btnApps).setOnClickListener { showAllApps() }
    }

    // ---- 嚴格休眠：離開桌面立刻停 GPS 與所有刷新 ----
    override fun onResume() {
        super.onResume()
        handler.post(clockTask)
        startGps()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(clockTask)  // 只停時鐘，保留一鍵雙開的延遲啟動
        locationManager.removeUpdates(this)
    }

    private fun startGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 1)
            return
        }
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, this
            )
        } catch (e: Exception) {
            tvSpeed.text = "--"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startGps()
    }

    override fun onLocationChanged(location: Location) {
        tvSpeed.text = if (location.hasSpeed())
            (location.speed * 3.6f).toInt().toString() else "--"
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) { tvSpeed.text = "--" }

    // ---- 音樂 ----
    private fun mediaKey(code: Int) {
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun updateTrack() {
        try {
            val msm = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = msm.getActiveSessions(ComponentName(this, MediaListener::class.java))
            val meta = sessions.firstOrNull()?.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            tvTrack.text = when {
                title.isNullOrEmpty() -> "音樂控制"
                artist.isNullOrEmpty() -> title
                else -> "$title\n$artist"
            }
        } catch (e: SecurityException) {
            tvTrack.text = "音樂控制" // 未開通知存取權
        }
    }

    // ---- App 綁定與啟動 ----
    private fun installedApps(): List<Pair<String, String>> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .filter { it.second != packageName }
            .distinctBy { it.second }
            .sortedBy { it.first }
    }

    private fun pickApp(prefKey: String) {
        val apps = installedApps()
        AlertDialog.Builder(this)
            .setTitle("選擇要綁定的 App")
            .setItems(apps.map { it.first }.toTypedArray()) { _, which ->
                prefs.edit().putString(prefKey, apps[which].second).apply()
                toast("已綁定：${apps[which].first}")
            }.show()
    }

    private fun showAllApps() {
        val apps = installedApps()
        AlertDialog.Builder(this)
            .setTitle("所有程式")
            .setItems(apps.map { it.first }.toTypedArray()) { _, which ->
                launchPkg(apps[which].second)
            }.show()
    }

    private fun launchNavAndSpeed() {
        val nav = prefs.getString("nav_pkg", null)
        val speed = prefs.getString("speed_pkg", null)
        when {
            nav != null && speed != null -> {
                launchPkg(speed)                       // 先開測速（背景）
                handler.postDelayed({ launchPkg(nav) }, 1000) // 1 秒後開導航
            }
            nav != null -> launchPkg(nav)
            speed != null -> launchPkg(speed)
            else -> toast("請先長按此按鈕綁定導航／測速 App")
        }
    }

    private fun launchPkg(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) toast("找不到該 App，可能已被移除")
        else startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun styleButton(id: Int, color: String) {
        findViewById<Button>(id).background = GradientDrawable().apply {
            cornerRadius = 36f
            setColor(Color.parseColor(color))
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
