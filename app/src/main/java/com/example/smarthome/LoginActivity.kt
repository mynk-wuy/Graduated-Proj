package com.example.smarthome

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        val auth = FirebaseAuth.getInstance()
        // KIỂM TRA XEM ĐÃ ĐĂNG NHẬP TỪ TRƯỚC CHƯA?
        if (auth.currentUser != null) {
            // Nếu có tài khoản đang lưu rồi thì đá thẳng vào màn hình điều khiển
            startActivity(android.content.Intent(this, MainActivity::class.java))
            finish() // Đóng màn hình Login luôn
        }

        val edtUsername = findViewById<EditText>(R.id.edtUsername) // Lát nhớ nhập Email vào ô này
        val edtPassword = findViewById<EditText>(R.id.edtPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val btnRegister = findViewById<Button>(R.id.btnRegister)

        // Ánh xạ cái dòng chữ Quên Mật Khẩu vừa tạo
        val tvForgotPass = findViewById<android.widget.TextView>(R.id.tvForgotPass)

        // Bắt sự kiện khi người dùng bấm vào chữ Quên Mật Khẩu
        tvForgotPass.setOnClickListener {
            // Lấy cái email mà người dùng đang gõ dở ở ô trên cùng
            val email = edtUsername.text.toString().trim()

            // Bắt nó phải nhập email vào mới biết gửi link cho ai chứ!
            if (email.isEmpty()) {
                android.widget.Toast.makeText(this@LoginActivity, "Nhập cái Email của bạn vào ô trên cùng rồi hẵng bấm Quên Mật Khẩu nhé!", android.widget.Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            // GỌI TỔNG ĐÀI FIREBASE GỬI LINK RESET
            auth.sendPasswordResetEmail(email)
                .addOnCompleteListener(this@LoginActivity) { task ->
                    if (task.isSuccessful) {
                        android.widget.Toast.makeText(this@LoginActivity, "Đã gửi thư! Mở hộp thư Gmail thật ra để đổi pass nhé!", android.widget.Toast.LENGTH_LONG).show()
                    } else {
                        // Ví dụ nhập email sai hoặc email chưa đăng ký bao giờ
                        android.widget.Toast.makeText(this@LoginActivity, "Lỗi : ${task.exception?.message}", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
        }

        // 1. Khi bấm nút ĐĂNG KÝ -> Chuyển sang màn hình RegisterActivity
        btnRegister.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }

        // 2. Khi bấm nút ĐĂNG NHẬP -> Gửi lên Firebase kiểm tra
        btnLogin.setOnClickListener {
            val email = edtUsername.text.toString().trim()
            val pass = edtPassword.text.toString().trim()

            if (email.isEmpty() || pass.isEmpty()) {
                Toast.makeText(this, "Nhập tài khoản đi đã!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // 🌟 MA THUẬT ĐĂNG NHẬP NẰM Ở ĐÂY 🌟
            auth.signInWithEmailAndPassword(email, pass)
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        Toast.makeText(this, "Đăng nhập thành công!", Toast.LENGTH_SHORT).show()

                        // Chuyển thẳng sang màn hình Điều khiển (MainActivity)
                        val intent = Intent(this, MainActivity::class.java)
                        startActivity(intent)
                        finish() // Đóng vĩnh viễn cái màn hình Login này lại
                    } else {
                        Toast.makeText(this, "Sai Email hoặc Mật khẩu rồi!", Toast.LENGTH_SHORT).show()
                    }
                }
        }
    }
}