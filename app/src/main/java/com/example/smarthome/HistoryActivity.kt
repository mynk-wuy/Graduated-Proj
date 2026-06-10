package com.example.smarthome

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener

// Khuôn chứa dữ liệu Lịch sử
data class HistoryItem(
    val time: String = "",
    val fullname: String = "",
    val action: String = ""
)

class HistoryActivity : AppCompatActivity() {

    private val historyList = ArrayList<HistoryItem>()
    private lateinit var adapter: HistoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_history)

        val recyclerHistory = findViewById<RecyclerView>(R.id.recyclerHistory)

        // Cài đặt danh sách chạy dọc
        recyclerHistory.layoutManager = LinearLayoutManager(this)
        adapter = HistoryAdapter(historyList)
        recyclerHistory.adapter = adapter

        // Kéo dữ liệu từ thư mục "LichSu" trên Firebase về
        val database = FirebaseDatabase.getInstance()
        database.getReference("LichSu").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                historyList.clear() // Xóa list cũ đi

                // Quét từng dòng lịch sử
                for (data in snapshot.children) {

                    // --- BÍ QUYẾT XỬ LÝ 2 KIỂU JSON Ở ĐÂY ---
                    // 1. Lấy Thời gian: Tìm "time" trước, không có thì tìm "thoiGian"
                    val timeValue = data.child("time").value?.toString()
                        ?: data.child("thoiGian").value?.toString()
                        ?: "Không rõ thời gian"

                    // 2. Lấy Tên: Tìm "fullname" trước, không có thì tìm "tenNguoiDung"
                    val fullnameValue = data.child("fullname").value?.toString()
                        ?: data.child("tenNguoiDung").value?.toString()
                        ?: "Hệ thống"

                    // 3. Lấy Hành động: Tìm "action" trước, không có thì tìm "hanhDong"
                    val actionValue = data.child("action").value?.toString()
                        ?: data.child("hanhDong").value?.toString()
                        ?: "Không xác định"

                    // Gói lại nhét vào danh sách
                    val item = HistoryItem(timeValue, fullnameValue, actionValue)
                    historyList.add(item)
                }

                historyList.reverse() // Lịch sử mới nhất nổi lên trên
                adapter.notifyDataSetChanged() // Báo cập nhật giao diện
            }

            override fun onCancelled(error: DatabaseError) {
                android.util.Log.e("Firebase_Loi", "Lỗi đọc lịch sử: ${error.message}")
            }
        })
    }

    // Bộ chuyển đổi (Adapter)
    inner class HistoryAdapter(private val list: List<HistoryItem>) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

        inner class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val txtTime: TextView = itemView.findViewById(R.id.txtTime)
            val txtFullname: TextView = itemView.findViewById(R.id.txtFullname)
            val txtAction: TextView = itemView.findViewById(R.id.txtAction)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false)
            return HistoryViewHolder(view)
        }

        override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
            val currentItem = list[position]
            holder.txtTime.text = currentItem.time
            holder.txtFullname.text = "Người dùng: ${currentItem.fullname}"
            holder.txtAction.text = "Hành động: ${currentItem.action}"
        }

        override fun getItemCount(): Int {
            return list.size
        }
    }
}