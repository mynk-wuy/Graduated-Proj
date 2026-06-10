package com.example.smarthome

import android.animation.ObjectAnimator
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    // Firebase
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private lateinit var refCamBien: DatabaseReference
    private lateinit var refCaiDat: DatabaseReference
    private lateinit var refThietBi: DatabaseReference
    private lateinit var refLichSu: DatabaseReference
    private lateinit var refUsers: DatabaseReference

    private var tenNguoiDung: String = "Người dùng"
    private var dangChayNha = false
    private val KANH_BAO_ID = "KENH_BAO_CHAY_SA_BAN"

    // Cảm biến
    private lateinit var tvGreeting: TextView
    private lateinit var tvNhietDo: TextView
    private lateinit var tvDoAm: TextView
    private lateinit var tvAnhSang: TextView
    private lateinit var tvGas: TextView

    // Hệ Ánh Sáng
    private lateinit var switchLampMode: Switch
    private lateinit var layoutAutoMode: LinearLayout
    private lateinit var layoutManualMode: LinearLayout
    private lateinit var sbTargetLux: SeekBar
    private lateinit var tvTargetLuxLabel: TextView
    private lateinit var switchLampOnOff: Switch
    private lateinit var tvFanStatus: TextView

    // Hệ Quạt Hút
    private lateinit var switchFanMode: Switch
    private lateinit var layoutFanManual: LinearLayout
    private lateinit var layoutFanAuto: LinearLayout
    private lateinit var switchQuat: Switch
    private var tvFanIcon: TextView? = null
    private var rotateAnim: ObjectAnimator? = null

    // Cửa & Quản lý
    private lateinit var tvDoorStatus: TextView
    private lateinit var btnUnlockRemote: Button
    private lateinit var btnManageUsers: Button

    private lateinit var btnHistory: Button
    private lateinit var btnLogout: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance()
        refCamBien = database.getReference("CamBien")
        refCaiDat = database.getReference("CaiDat")
        refThietBi = database.getReference("ThietBi")
        refLichSu = database.getReference("LichSu")
        refUsers = database.getReference("Users")

        taoKenhNotification() // Khởi tạo kênh thông báo an ninh hệ thống
        initViews()
        kiemTraVaXinQuyenNotification() // Xin quyền Runtime cấp phép một lần duy nhất cho Android 13+
        fetchUserInfo()
        setupChartIntents()
        listenSensorData()
        listenSettingsData()
        setupEventListeners()
    }

    private fun initViews() {
        tvGreeting = findViewById(R.id.tvGreeting)
        tvNhietDo = findViewById(R.id.tvNhietDo)
        tvDoAm = findViewById(R.id.tvDoAm)
        tvAnhSang = findViewById(R.id.tvAnhSang)
        tvGas = findViewById(R.id.tvGas)
        tvFanStatus = findViewById(R.id.tvFanStatus)

        switchLampMode = findViewById(R.id.switchLampMode)
        layoutAutoMode = findViewById(R.id.layoutAutoMode)
        layoutManualMode = findViewById(R.id.layoutManualMode)
        sbTargetLux = findViewById(R.id.sbTargetLux)
        tvTargetLuxLabel = findViewById(R.id.tvTargetLuxLabel)
        switchLampOnOff = findViewById(R.id.switchLampOnOff)

        switchFanMode = findViewById(R.id.switchFanMode)
        layoutFanManual = findViewById(R.id.layoutFanManual)
        layoutFanAuto = findViewById(R.id.layoutFanAuto)
        switchQuat = findViewById(R.id.switchQuat)
        tvFanIcon = findViewById(R.id.tvFanIcon)

        tvDoorStatus = findViewById(R.id.tvDoorStatus)
        btnUnlockRemote = findViewById(R.id.btnUnlockRemote)
        btnManageUsers = findViewById(R.id.btnManageUsers)

        btnHistory = findViewById(R.id.btnHistory)
        btnLogout = findViewById(R.id.btnLogout)

        if (tvFanIcon != null) {
            rotateAnim = ObjectAnimator.ofFloat(tvFanIcon, "rotation", 0f, 360f)
            rotateAnim?.duration = 800
            rotateAnim?.repeatCount = ObjectAnimator.INFINITE
            rotateAnim?.interpolator = LinearInterpolator()
        }
    }

    private fun fetchUserInfo() {
        val userId = auth.currentUser?.uid
        if (userId != null) {
            refUsers.child(userId).child("fullname")
                .addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val tenThat = snapshot.value?.toString()
                        if (tenThat != null) {
                            tenNguoiDung = tenThat
                            tvGreeting.text = "Xin chào, $tenNguoiDung! 👋"
                        }
                    }
                    override fun onCancelled(error: DatabaseError) {}
                })
        }
    }

    private fun setupChartIntents() {
        tvNhietDo.setOnClickListener { startActivity(Intent(this, ChartActivity::class.java).putExtra("LOAI_BIEU_DO", "NhietDo")) }
        tvDoAm.setOnClickListener { startActivity(Intent(this, ChartActivity::class.java).putExtra("LOAI_BIEU_DO", "DoAm")) }
        tvAnhSang.setOnClickListener { startActivity(Intent(this, ChartActivity::class.java).putExtra("LOAI_BIEU_DO", "AnhSang")) }
        tvGas.setOnClickListener { startActivity(Intent(this, ChartActivity::class.java).putExtra("LOAI_BIEU_DO", "Gas")) }
    }

    private fun listenSensorData() {
        refCamBien.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists()) {
                    val nhietDo = snapshot.child("NhietDo").value?.toString() ?: "0.0"
                    val doAm = snapshot.child("DoAm").value?.toString() ?: "0.0"
                    val anhSang = snapshot.child("AnhSang").value?.toString() ?: "0"
                    val gasStatus = snapshot.child("Gas").value?.toString() ?: "AN TOÀN"

                    tvNhietDo.text = "$nhietDo °C"
                    tvDoAm.text = "$doAm %"
                    tvAnhSang.text = "$anhSang Lux"
                    tvGas.text = gasStatus

                    // 🌟 GIẢI PHÁP SỬA LỖI: Chuyển đổi chuỗi gasStatus sang số Float để so sánh ngưỡng định lượng
                    val gasValue = gasStatus.toFloatOrNull() ?: 0f

                    if (gasStatus == "CÓ KHÓI/CHÁY!" || gasStatus == "1" || gasValue > 400f) {
                        tvGas.setTextColor(Color.RED)
                        if (!dangChayNha) {
                            dangChayNha = true
                            baoDongKhuyenCap() // Thực thi phát còi hú và đẩy Notification thả màn hình tức thời
                        }
                    } else {
                        tvGas.setTextColor(Color.parseColor("#1B5E20"))
                        dangChayNha = false
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun listenSettingsData() {
        refCaiDat.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val modeLight = snapshot.child("Mode_Light").value?.toString() ?: "AUTO"
                val isLightManual = modeLight == "MANUAL"
                switchLampMode.isChecked = isLightManual
                updateLightUI(isLightManual)

                val manualLightState = snapshot.child("Manual_State_Light").value?.toString() ?: "OFF"
                switchLampOnOff.isChecked = (manualLightState == "ON")

                val targetLux = snapshot.child("PID_Lux").value?.toString()?.toIntOrNull() ?: 300
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) sbTargetLux.setProgress(targetLux, true) else sbTargetLux.progress = targetLux
                tvTargetLuxLabel.text = "🎯 Độ sáng mục tiêu: $targetLux Lux"

                val modeFan = snapshot.child("Mode_Fan").value?.toString() ?: "AUTO"
                val isFanManual = modeFan == "MANUAL"
                switchFanMode.isChecked = isFanManual
                updateFanUI(isFanManual)
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        // Đồng bộ trạng thái quạt vô điều kiện ở bất kỳ cấu hình chế độ nào
        refThietBi.child("Quat").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val quatStatus = snapshot.value?.toString() ?: "OFF"
                switchQuat.isChecked = (quatStatus == "ON")

                if (quatStatus == "ON") {
                    rotateAnim?.start()
                    tvFanStatus.text = "Trạng thái: ĐANG BẬT"
                    tvFanStatus.setTextColor(Color.RED)
                } else {
                    rotateAnim?.cancel()
                    tvFanStatus.text = "Trạng thái: ĐANG TẮT"
                    tvFanStatus.setTextColor(Color.parseColor("#2C3E50"))
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        // Cửa Status
        refThietBi.child("Cua").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val status = snapshot.child("Status").value?.toString() ?: "LOCKED"
                if (status == "OPEN") {
                    tvDoorStatus.text = "Trạng thái: ĐANG MỞ"
                    tvDoorStatus.setTextColor(Color.RED)
                } else {
                    tvDoorStatus.text = "Trạng thái: ĐANG KHÓA"
                    tvDoorStatus.setTextColor(Color.parseColor("#2C3E50"))
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun setupEventListeners() {
        // ĐÈN
        switchLampMode.setOnCheckedChangeListener { _, isChecked ->
            val mode = if (isChecked) "MANUAL" else "AUTO"
            refCaiDat.child("Mode_Light").setValue(mode)
            updateLightUI(isChecked)
            ghiLichSu("Chuyển Đèn sang: $mode")
        }
        sbTargetLux.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvTargetLuxLabel.text = "🎯 Độ sáng mục tiêu: $progress Lux"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val targetLux = seekBar?.progress ?: 300
                refCaiDat.child("PID_Lux").setValue(targetLux)
                ghiLichSu("Cài mục tiêu sáng: $targetLux Lux")
            }
        })
        switchLampOnOff.setOnCheckedChangeListener { _, isChecked ->
            if (switchLampMode.isChecked) {
                val status = if (isChecked) "ON" else "OFF"
                refCaiDat.child("Manual_State_Light").setValue(status)
                ghiLichSu("Bật/Tắt đèn: $status")
            }
        }

        // QUẠT
        switchFanMode.setOnCheckedChangeListener { _, isChecked ->
            val mode = if (isChecked) "MANUAL" else "AUTO"
            refCaiDat.child("Mode_Fan").setValue(mode)
            updateFanUI(isChecked)
            ghiLichSu("Chuyển Quạt sang: $mode")
        }
        switchQuat.setOnCheckedChangeListener { _, isChecked ->
            val status = if (isChecked) "ON" else "OFF"
            refThietBi.child("Quat").setValue(status)
            ghiLichSu("Bật/Tắt quạt: $status")
        }

        // CỬA
        btnUnlockRemote.setOnClickListener {
            refThietBi.child("Cua").child("Remote_Unlock").setValue("ON")
            ghiLichSu("Mở cửa từ xa qua App")
        }

        btnManageUsers.setOnClickListener {
            startActivity(Intent(this, ManageUsersActivity::class.java))
        }

        // NAV
        btnHistory.setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
        btnLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Đã đăng xuất!", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun updateLightUI(isManual: Boolean) {
        if (isManual) {
            layoutAutoMode.visibility = View.GONE
            layoutManualMode.visibility = View.VISIBLE
            switchLampMode.text = " THỦ CÔNG "
            switchLampMode.setTextColor(Color.parseColor("#27AE60"))
            switchLampMode.thumbTintList = ColorStateList.valueOf(Color.parseColor("#27AE60"))
            switchLampMode.trackTintList = ColorStateList.valueOf(Color.parseColor("#A9DFBF"))
        } else {
            layoutAutoMode.visibility = View.VISIBLE
            layoutManualMode.visibility = View.GONE
            switchLampMode.text = " TỰ ĐỘNG "
            switchLampMode.setTextColor(Color.parseColor("#2980B9"))
            switchLampMode.thumbTintList = ColorStateList.valueOf(Color.parseColor("#2980B9"))
            switchLampMode.trackTintList = ColorStateList.valueOf(Color.parseColor("#AED6F6"))
        }
    }

    private fun updateFanUI(isManual: Boolean) {
        if (isManual) {
            layoutFanAuto.visibility = View.GONE
            layoutFanManual.visibility = View.VISIBLE
            switchFanMode.text = " THỦ CÔNG "
            switchFanMode.setTextColor(Color.parseColor("#E67E22"))
            switchFanMode.thumbTintList = ColorStateList.valueOf(Color.parseColor("#E67E22"))
            switchFanMode.trackTintList = ColorStateList.valueOf(Color.parseColor("#F5B041"))
        } else {
            layoutFanAuto.visibility = View.VISIBLE
            layoutFanManual.visibility = View.GONE
            switchFanMode.text = " TỰ ĐỘNG "
            switchFanMode.setTextColor(Color.parseColor("#2980B9"))
            switchFanMode.thumbTintList = ColorStateList.valueOf(Color.parseColor("#2980B9"))
            switchFanMode.trackTintList = ColorStateList.valueOf(Color.parseColor("#AED6F6"))
        }
    }

    private fun ghiLichSu(hanhDong: String) {
        val thoiGian = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val logData = mapOf("time" to thoiGian, "fullname" to tenNguoiDung, "action" to hanhDong)
        refLichSu.push().setValue(logData)
    }

    private fun taoKenhNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Hệ thống cảnh báo an toàn sa bàn"
            val descriptionText = "Kênh truyền tải thông tin báo cháy khẩn cấp thời gian thực"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(KANH_BAO_ID, name, importance).apply {
                description = descriptionText
                enableLights(true)
                lightColor = Color.RED
                enableVibration(true)
            }
            val notificationManager: NotificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun kiemTraVaXinQuyenNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                androidx.core.app.ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    // 🌟 HÀM TỐI ƯU HÓA: BỎ TOÀN BỘ PHẦN KIỂM TRA ĐIỀU KIỆN QUYỀN TRÙNG LẶP
    private fun baoDongKhuyenCap() {
        // 1. Thực hiện khâu rung phần cứng máy điện thoại
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(1500, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(1500)
        }

        // 2. Kích hoạt tiếng còi hú âm thanh hệ thống
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(applicationContext, uri).play()
        } catch (e: Exception) { e.printStackTrace() }

        // 3. Thực hiện đẩy thẳng thông báo Notification lên màn hình
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(this, KANH_BAO_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("🚨 CẢNH BÁO CHÁY NỔ NGUY HIỂM!")
            .setContentText("Phát hiện nồng độ khí Gas/Khói vượt ngưỡng an toàn!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(100, builder.build())
    }
}