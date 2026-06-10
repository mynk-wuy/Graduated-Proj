package com.example.smarthome // NHỚ ĐỔI LẠI ĐÚNG TÊN CỦA MÀY NHÉ!

import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Khung chứa dữ liệu từ ESP32 gửi lên
data class SensorData(val value: Float = 0f, val timestamp: Long = 0L)

class ChartActivity : AppCompatActivity() {

    private val fullDataList = ArrayList<SensorData>()
    private var currentFilter = "30S" // Mặc định mở lên là xem 1 Giờ qua

    private var selectedStartTime = 0L
    private var selectedEndTime = 0L

    private lateinit var lineChart: LineChart
    private lateinit var tvMaxStat: TextView
    private lateinit var tvMinStat: TextView
    private var chartLabel = ""
    private var chartColor = Color.BLACK
    private var donVi = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chart)

        lineChart = findViewById(R.id.lineChart)
        val tvChartTitle = findViewById<TextView>(R.id.tvChartTitle)
        val tvCurrentValueInChart = findViewById<TextView>(R.id.tvCurrentValueInChart)
        tvMaxStat = findViewById(R.id.tvMaxStat)
        tvMinStat = findViewById(R.id.tvMinStat)
        val btnBack = findViewById<Button>(R.id.btnBackFromChart)

        btnBack.setOnClickListener { finish() }

        // 1. Nhận lệnh phân loại Đồ thị
        val loaiBieuDo = intent.getStringExtra("LOAI_BIEU_DO") ?: "NhietDo"

        when (loaiBieuDo) {
            "NhietDo" -> { tvChartTitle.text = getString(R.string.chart_title_temp); chartColor = ContextCompat.getColor(this, R.color.chart_temp); chartLabel = getString(R.string.label_temp); donVi = getString(R.string.unit_temp) }
            "DoAm" -> { tvChartTitle.text = getString(R.string.chart_title_humidity); chartColor = ContextCompat.getColor(this, R.color.chart_humidity); chartLabel = getString(R.string.label_humidity); donVi = getString(R.string.unit_percent) }
            "AnhSang" -> { tvChartTitle.text = getString(R.string.chart_title_light); chartColor = ContextCompat.getColor(this, R.color.chart_light); chartLabel = getString(R.string.label_light); donVi = getString(R.string.unit_lux) }
            "Gas" -> { tvChartTitle.text = getString(R.string.chart_title_gas); chartColor = ContextCompat.getColor(this, R.color.chart_gas); chartLabel = getString(R.string.label_gas); donVi = getString(R.string.unit_percent) }
        }
        tvChartTitle.setTextColor(chartColor)

        // Cấu hình UI Đồ thị
        lineChart.description.isEnabled = false
        lineChart.xAxis.position = XAxis.XAxisPosition.BOTTOM
        lineChart.axisRight.isEnabled = false
        lineChart.setNoDataText(getString(R.string.no_data_text))
        lineChart.setNoDataTextColor(Color.GRAY)

        val database = FirebaseDatabase.getInstance()


        // 3. KÉO TOÀN BỘ LỊCH SỬ CHỨA TIMESTAMP TỪ ESP32
        database.getReference("LichSuCamBien/$loaiBieuDo").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                fullDataList.clear()
                for (data in snapshot.children) {
                    // Múc dữ liệu JSON về
                    val v = data.child("value").getValue(Double::class.java)?.toFloat()
                    val t = data.child("timestamp").getValue(Long::class.java)
                    if (v != null && t != null) {
                        fullDataList.add(SensorData(v, t))
                    }
                }

                // 🌟 FIX: Lấy con số cuối cùng trong Lịch sử làm Giá trị hiện tại
                val currentValue = fullDataList.lastOrNull()?.value
                if (currentValue != null) {
                    tvCurrentValueInChart.text = getString(R.string.current_value, currentValue, donVi)
                    tvCurrentValueInChart.setTextColor(chartColor)
                }

                veLaiDoThi() // Kéo xong thì bắt đầu lọc và vẽ
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        // 4. BẮT SỰ KIỆN CÁC NÚT LỌC THỜI GIAN VÀ ĐỔI MÀU NÚT
        val btn30S = findViewById<Button>(R.id.btnFilter30S)
        val btn1M = findViewById<Button>(R.id.btnFilter1M)
        val btn1H = findViewById<Button>(R.id.btnFilter1H)
        val btn6H = findViewById<Button>(R.id.btnFilter6H)
        val btn12H = findViewById<Button>(R.id.btnFilter12H)
        val btn24H = findViewById<Button>(R.id.btnFilter24H)
        val btnDate = findViewById<Button>(R.id.btnFilterDate)

        val danhSachNut = listOf(btn30S, btn1M, btn1H, btn6H, btn12H, btn24H, btnDate)

        // Hàm Tự động Nhuộm màu Nút đang được chọn
        fun capNhatUIChonNut(nutDuocChon: Button) {
            for (nut in danhSachNut) {
                nut.setBackgroundColor(Color.TRANSPARENT) // Xóa màu nền các nút khác
                nut.setTextColor(ContextCompat.getColor(this@ChartActivity, R.color.button_gray)) // Trả chữ về màu Xám
            }
            // Tô màu rực rỡ cho nút đang chọn (Lấy luôn màu của Đồ thị cho xịn)
            nutDuocChon.setBackgroundColor(chartColor)
            nutDuocChon.setTextColor(Color.WHITE)
        }

        // Mặc định lúc mới vào App là đang xem 1 Giờ, nên nhuộm màu nút 1H trước
        capNhatUIChonNut(btn1H)

        val clickListener = android.view.View.OnClickListener { view ->
            capNhatUIChonNut(view as Button) // Bấm nút nào, nhuộm màu nút đó

            when (view.id) {
                R.id.btnFilter30S -> currentFilter = "30S"
                R.id.btnFilter1M -> currentFilter = "1M"
                R.id.btnFilter1H -> currentFilter = "1H"
                R.id.btnFilter6H -> currentFilter = "6H"
                R.id.btnFilter12H -> currentFilter = "12H"
                R.id.btnFilter24H -> currentFilter = "24H"
            }
            veLaiDoThi()
        }

        btn30S.setOnClickListener(clickListener)
        btn1M.setOnClickListener(clickListener)
        btn1H.setOnClickListener(clickListener)
        btn6H.setOnClickListener(clickListener)
        btn12H.setOnClickListener(clickListener)
        btn24H.setOnClickListener(clickListener)

        // Nút Chọn ngày xử lý riêng: Chỉ nhuộm màu KHI NGƯỜI DÙNG ĐÃ CHỌN NGÀY XONG
        btnDate.setOnClickListener {
            val cal = Calendar.getInstance()
            android.app.DatePickerDialog(this, { _, year, month, day ->
                val startCal = Calendar.getInstance().apply { set(year, month, day, 0, 0, 0) }
                val endCal = Calendar.getInstance().apply { set(year, month, day, 23, 59, 59) }
                selectedStartTime = startCal.timeInMillis / 1000
                selectedEndTime = endCal.timeInMillis / 1000

                currentFilter = "DATE"
                capNhatUIChonNut(btnDate) // Nhuộm màu cái nút Chọn Ngày
                veLaiDoThi()

            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
    }

    // ==========================================
    // THUẬT TOÁN LỌC, TÌM MAX/MIN VÀ VẼ ĐỒ THỊ
    // ==========================================
    private fun veLaiDoThi() {
        val nowUnix = System.currentTimeMillis() / 1000 // Giây hiện tại trên điện thoại

        // Tính mốc thời gian bắt đầu quét
        val startTime = when (currentFilter) {
            "30S" -> nowUnix - 30
            "1M" -> nowUnix - 60        // Cách đây 60 giây
            "1H" -> nowUnix - 3600      // Cách đây 1 giờ
            "6H" -> nowUnix - 21600     // 6 giờ
            "12H" -> nowUnix - 43200    // 12 giờ
            "24H" -> nowUnix - 86400    // 24 giờ
            "DATE" -> selectedStartTime
            else -> 0L
        }
        val endTime = if (currentFilter == "DATE") selectedEndTime else nowUnix

        // Lọc những điểm data nằm trong khoảng thời gian này
        val filteredList = fullDataList.filter { it.timestamp in startTime..endTime }

        if (filteredList.isEmpty()) {
            lineChart.clear()
            tvMaxStat.text = getString(R.string.max_stat_no_data)
            tvMinStat.text = getString(R.string.min_stat_no_data)
            return
        }

        // --- 1. TÌM MAX VÀ MIN KÈM THỜI GIAN ---
        val maxItem = filteredList.maxByOrNull { it.value }
        val minItem = filteredList.minByOrNull { it.value }
        val sdfFull = SimpleDateFormat("HH:mm:ss - dd/MM/yyyy", Locale.getDefault())

        if (maxItem != null && minItem != null) {
            val timeMax = sdfFull.format(Date(maxItem.timestamp * 1000))
            val timeMin = sdfFull.format(Date(minItem.timestamp * 1000))
            tvMaxStat.text = getString(R.string.max_stat, maxItem.value, donVi, timeMax)
            tvMinStat.text = getString(R.string.min_stat, minItem.value, donVi, timeMin)
        }

        // --- 2. VẼ ĐỒ THỊ VỚI TRỤC X LÀ THỜI GIAN ---
        val entries = ArrayList<Entry>()
        val baseTime = filteredList.first().timestamp // Lấy thằng đầu tiên làm gốc để tính trục X

        for (item in filteredList) {
            // Trục X phải là Float, nên ta lấy Thời gian của điểm đó trừ đi điểm gốc (Ra khoảng cách tính bằng giây)
            val xValue = (item.timestamp - baseTime).toFloat()
            entries.add(Entry(xValue, item.value))
        }

        val dataSet = LineDataSet(entries, "$chartLabel ($currentFilter)")
        dataSet.color = chartColor
        dataSet.valueTextColor = Color.BLACK
        dataSet.valueTextSize = 10f
        dataSet.lineWidth = 2.5f
        dataSet.setCircleColor(chartColor)
        dataSet.circleRadius = 4f
        dataSet.setDrawFilled(true)
        dataSet.fillColor = chartColor

        lineChart.data = LineData(dataSet)

        // Phép màu: Dịch trục X từ số (khoảng cách giây) ngược lại thành Giờ:Phút:Giây
        lineChart.xAxis.valueFormatter = object : IndexAxisValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                val actualTimestamp = value.toLong() + baseTime
                val date = Date(actualTimestamp * 1000)
                return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(date)
            }
        }

        lineChart.invalidate() // Refresh!
    }
}