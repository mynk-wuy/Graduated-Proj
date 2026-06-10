package com.example.smarthome

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth

class RegisterActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_register)
        val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
        val database = com.google.firebase.database.FirebaseDatabase.getInstance() // Thêm cục DB này

        // Ánh xạ toàn bộ ổ nhập từ activity_register.xml của mày
        val edtEmail = findViewById<android.widget.EditText>(R.id.edtEmail)
        val edtPass = findViewById<android.widget.EditText>(R.id.edtPass)
        val edtUser = findViewById<android.widget.EditText>(R.id.edtUser)
        val edtName = findViewById<android.widget.EditText>(R.id.edtName)
        val edtPhone = findViewById<android.widget.EditText>(R.id.edtPhone)
        val btnSubmit = findViewById<android.widget.Button>(R.id.btnSubmit)

        btnSubmit.setOnClickListener {
            val email = edtEmail.text.toString().trim()
            val pass = edtPass.text.toString().trim()
            val username = edtUser.text.toString().trim()
            val fullname = edtName.text.toString().trim()
            val phone = edtPhone.text.toString().trim()

            if (email.isEmpty() || pass.isEmpty() || username.isEmpty() || fullname.isEmpty() || phone.isEmpty()) {
                android.widget.Toast.makeText(this, "Người dùng phải nhập đầy đủ thông tin!", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // 1. Dùng Email & Pass để tạo tài khoản Authen
            auth.createUserWithEmailAndPassword(email, pass)
                .addOnCompleteListener(this@RegisterActivity) { task -> // FIX LỖI this@RegisterActivity
                    if (task.isSuccessful) {

                        // 2. Lấy cái ID độc nhất (UID) của thằng user vừa tạo
                        val userId = auth.currentUser?.uid

                        // 3. Đóng gói đống thông tin còn lại vào 1 cái Map
                        val userInfo = mapOf(
                            "username" to username,
                            "fullname" to fullname,
                            "phone" to phone,
                            "email" to email
                        )

                        // 4. Bắn cái cục Map này lên Realtime Database, lưu trong thư mục "Users"
                        if (userId != null) {
                            database.getReference("Users").child(userId).setValue(userInfo)
                                .addOnSuccessListener {
                                    android.widget.Toast.makeText(this@RegisterActivity, "Tạo tài khoản thành công!", android.widget.Toast.LENGTH_SHORT).show()
                                    finish() // Đóng màn hình này, quay về Login
                                }
                        }
                    } else {
                        android.widget.Toast.makeText(this@RegisterActivity, "Lỗi: ${task.exception?.message}", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
        }
    }
}