package com.example.smarthome

import android.app.AlertDialog
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.*
import android.view.View
import android.view.ViewGroup

class ManageUsersActivity : AppCompatActivity() {

    private lateinit var refCua: DatabaseReference
    private lateinit var refLichSu: DatabaseReference
    private lateinit var auth: FirebaseAuth

    // Biến lưu tên thật của người đang cầm điện thoại
    private var tenChuNha: String = "Quản trị viên"

    private val listRFID = mutableListOf<String>()
    private val listFinger = mutableListOf<String>()

    private val mapRFID = mutableMapOf<String, String>()
    private val mapFinger = mutableMapOf<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manage_users)

        auth = FirebaseAuth.getInstance()
        val database = FirebaseDatabase.getInstance()
        refCua = database.getReference("ThietBi/Cua")
        refLichSu = database.getReference("LichSu")

        val lvRFID = findViewById<ListView>(R.id.lvRFID)
        val lvFinger = findViewById<ListView>(R.id.lvFinger)

        val btnAddRFID = findViewById<Button>(R.id.btnAddRFID_Manage)
        val btnAddFinger = findViewById<Button>(R.id.btnAddFinger_Manage)

        // Lấy tên admin đang đăng nhập để ghi log
        val uid = auth.currentUser?.uid
        if (uid != null) {
            database.getReference("Users").child(uid).child("fullname")
                .addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val name = snapshot.getValue(String::class.java)
                        if (!name.isNullOrEmpty()) {
                            tenChuNha = name
                        }
                    }
                    override fun onCancelled(error: DatabaseError) {}
                })
        }

        // Đọc danh sách RFID từ Firebase
        refCua.child("DanhSach_RFID").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                listRFID.clear()
                mapRFID.clear()

                for (data in snapshot.children) {
                    // Bước 1: Trích xuất mã UID từ khóa của node con (ví dụ khóa: "A1B2C3D4")
                    val uidCard = data.key ?: ""

                    // Bước 2: Đi sâu vào cấu trúc bên trong để bốc tách chính xác trường con "name"
                    val nameCard = data.child("name").getValue(String::class.java) ?: "Không tên"

                    // Bước 3: Đóng gói chuỗi hiển thị và lưu bản đồ mảng động
                    listRFID.add("$nameCard ($uidCard)")
                    mapRFID[nameCard] = uidCard
                }

                // Cập nhật lại giao diện danh sách hiển thị thẻ từ lên màn hình
                updateListView(lvRFID, listRFID, "RFID")
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@ManageUsersActivity, "Lỗi tải dữ liệu thẻ từ: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })

        // Đọc danh sách Vân Tay từ Firebase
        refCua.child("DanhSach_Finger").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                listFinger.clear()
                mapFinger.clear()

                for (data in snapshot.children) {
                    // Bước 1: Trích xuất khóa ID của node con (ví dụ khóa: "1", "2")
                    val keyFinger = data.key ?: ""

                    // Bước 2: Đi sâu vào cấu trúc bên trong để bốc tách chính xác từng trường dữ liệu con
                    val idFinger = data.child("id").getValue(Int::class.java)?.toString() ?: keyFinger
                    val nameFinger = data.child("name").getValue(String::class.java) ?: "Không tên"

                    // Bước 3: Đóng gói chuỗi hiển thị và lưu bản đồ mảng động
                    listFinger.add("ID: $idFinger - $nameFinger")
                    mapFinger[nameFinger] = idFinger
                }

                // Cập nhật lại giao diện danh sách cuộn ListView hiển thị cho người dùng
                updateListView(lvFinger, listFinger, "FINGER")
            }

            override fun onCancelled(error: DatabaseError) {
                // Xử lý lỗi bảo mật nếu bị từ chối truy cập đường truyền
                Toast.makeText(this@ManageUsersActivity, "Lỗi tải dữ liệu vân tay: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })

        // Sự kiện khi bấm nút Thêm RFID
        btnAddRFID.setOnClickListener {
            showAddDialog("THÊM THẺ TỪ RFID MỚI", "ADD_RFID")
        }

        // Sự kiện khi bấm nút Thêm Vân Tay
        btnAddFinger.setOnClickListener {
            showAddDialog("THÊM DẤU VÂN TAY MỚI", "ADD_FINGER")
        }
    }

    private fun updateListView(listView: ListView, dataList: List<String>, type: String) {
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, dataList) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)

                // 🌟 ÉP KIỂU VỀ TEXTVIEW ĐỂ CẤU HÌNH ĐỒ HỌA TRỰC QUAN
                val textView = view.findViewById<TextView>(android.R.id.text1)

                // 1. Đổi font chữ sang màu đen thuần để tăng độ tương phản mạnh mẽ
                textView.setTextColor(android.graphics.Color.parseColor("#000000"))

                // 2. Định kích thước chữ lên 16,0 sp để thầy cô nhìn rõ hơn
                textView.textSize = 16f

                // 3. Tăng độ đậm (Bold) cho dải chữ tiêu đề thêm tường minh
                textView.setTypeface(textView.typeface, android.graphics.Typeface.BOLD)

                view.setOnClickListener {
                    val itemText = dataList[position]
                    val displayName = itemText.substringBefore(" (").substringAfter("ID: ").substringAfter(" - ")
                    val idOrUid = if (type == "RFID") mapRFID[displayName] ?: "" else mapFinger[displayName] ?: ""
                    showConfirmDelete(type, idOrUid, displayName)
                }
                return view
            }
        }
        listView.adapter = adapter
    }

    private fun ghiLichSu(hanhDong: String) {
        val thoiGian = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val logData = mapOf(
            "time" to thoiGian,
            "fullname" to tenChuNha,
            "action" to hanhDong
        )
        refLichSu.push().setValue(logData)
    }

    private fun showAddDialog(title: String, cmd: String) {
        val input = EditText(this)
        input.hint = if (cmd == "ADD_FINGER") "Nhập tên người dùng vân tay..." else "Nhập tên gợi nhớ (VD: Bố, Mẹ...)"

        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("Bắt đầu học") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    val data = mapOf("cmd" to cmd, "status" to "WAITING", "temp_name" to name)
                    val commandRef = refCua.child("Admin_Command")
                    commandRef.setValue(data)

                    if (cmd == "ADD_FINGER") {
                        // Khởi tạo Dialog thông báo tiến trình quét vân tay 2 lần
                        val progressDialog = AlertDialog.Builder(this)
                            .setTitle("TIẾN TRÌNH QUÉT VÂN TAY")
                            .setMessage("Mời bạn đặt ngón tay lên cảm biến lần 1...")
                            .setNegativeButton("Hủy bỏ") { dialog, _ ->
                                commandRef.removeValue()
                                dialog.dismiss()
                            }
                            .setCancelable(false)
                            .create()

                        progressDialog.show()

                        // Thiết lập bộ lắng nghe Firebase thời gian thực để cập nhật trạng thái quét từ ESP32
                        val fingerListener = object : ValueEventListener {
                            var checkFirstScan = false

                            override fun onDataChange(snapshot: DataSnapshot) {
                                val currentStatus = snapshot.child("status").getValue(String::class.java) ?: ""

                                // Giả lập hoặc đọc cờ trạng thái quét lần 1 từ cấu trúc phần cứng nhúng
                                if (currentStatus == "WAITING" && !checkFirstScan) {
                                    // Trạng thái chờ ban đầu
                                    progressDialog.setMessage("Mời bạn đặt ngón tay lên cảm biến lần 1...")
                                } else if (currentStatus == "SCAN_1_OK" || (currentStatus == "WAITING" && checkFirstScan)) {
                                    // Khi ESP32 hoàn thành getImage() lần 1 và đang đợi lần 2
                                    progressDialog.setMessage("Đã nhận dạng lần 1 thành công!\n\nVUI LÒNG NHẤC TAY RA VÀ ĐẶT LẠI LẦN 2...")
                                    checkFirstScan = true
                                } else if (currentStatus == "SUCCESS") {
                                    // Khi ESP32 lưu model thành công
                                    Toast.makeText(this@ManageUsersActivity, "Thêm dấu vân tay thành công!", Toast.LENGTH_SHORT).show()
                                    ghiLichSu("Thêm thành công dấu vân tay mới: $name")
                                    commandRef.removeEventListener(this)
                                    progressDialog.dismiss()
                                } else if (currentStatus == "FAIL") {
                                    // Khi xảy ra lỗi quang học hoặc không trùng khớp mẫu
                                    Toast.makeText(this@ManageUsersActivity, "Lỗi quét vân tay! Vui lòng thử lại.", Toast.LENGTH_LONG).show()
                                    commandRef.removeEventListener(this)
                                    progressDialog.dismiss()
                                }
                            }

                            override fun onCancelled(error: DatabaseError) {
                                commandRef.removeEventListener(this)
                                progressDialog.dismiss()
                            }
                        }
                        commandRef.addValueEventListener(fingerListener)

                    } else {
                        // Đối với RFID chỉ cần thông báo đơn giản như cũ
                        Toast.makeText(this, "Mời quẹt thẻ từ lên đầu đọc sa bàn...", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Toast.makeText(this, "Tên không được để trống!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showConfirmDelete(type: String, idOrUid: String, displayName: String) {
        AlertDialog.Builder(this)
            .setTitle("XÁC NHẬN XÓA")
            .setMessage("Bạn có chắc muốn xóa $displayName?")
            .setPositiveButton("Xóa ngay") { _, _ ->
                val cmd = if (type == "RFID") "DEL_RFID" else "DEL_FINGER"
                val data = mapOf("cmd" to cmd, "target" to idOrUid, "status" to "WAITING")
                refCua.child("Admin_Command").setValue(data)

                val deleteRef = refCua.child("Admin_Command")
                deleteRef.addValueEventListener(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val status = snapshot.child("status").getValue(String::class.java) ?: ""
                        if (status == "SUCCESS") {
                            Toast.makeText(this@ManageUsersActivity, "Đã xóa thành công $displayName", Toast.LENGTH_SHORT).show()
                            ghiLichSu("Xóa quyền truy cập $type của: $displayName")
                            deleteRef.removeEventListener(this)
                        } else if (status == "FAIL") {
                            Toast.makeText(this@ManageUsersActivity, "Xóa thất bại! Vui lòng kiểm tra kết nối sa bàn.", Toast.LENGTH_SHORT).show()
                            deleteRef.removeEventListener(this)
                        }
                    }
                    override fun onCancelled(error: DatabaseError) {}
                })
            }
            .setNegativeButton("Hủy") { dialog, _ -> dialog.dismiss() }
            .show()
    }
}