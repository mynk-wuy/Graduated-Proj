
#include "soc/soc.h"
#include "soc/rtc_cntl_reg.h"

// THƯ VIỆN ĐƯỢC TÍCH HỢP
#include <WiFi.h>
#include <WiFiManager.h>
#include <FirebaseESP32.h>
#include <Wire.h>
#include <SPI.h>
#include <time.h>
#include <BH1750.h>
#include "Adafruit_SHT31.h"
#include <MFRC522.h>
#include <Adafruit_Fingerprint.h>
#include <HardwareSerial.h>
#include <U8g2lib.h> 

#define FIREBASE_HOST "smarthome-andrew-default-rtdb.asia-southeast1.firebasedatabase.app"
#define FIREBASE_AUTH "etZePlTazJS7ZwIQMNHv2I5Z8tacR2VEDlDMvLvz"

const char* ntpServer      = "pool.ntp.org";
const long  gmtOffset_sec  = 7 * 3600; // Múi giờ UTC+7 (Việt Nam)
const int   daylightOffset = 0;

FirebaseData fbdo;
FirebaseAuth auth;
FirebaseConfig config;

#define LAMP_PIN   26   // Đèn LED điều khiển xung PWM
#define PWM_FREQ   5000
#define PWM_RES    8

#define LOCK_PIN   33   // Khóa từ LY03: HIGH = Mở khóa | LOW = Khóa
#define FAN_PIN    25   // Quạt thông gió 12V: HIGH = Bật | LOW = Tắt
#define BUZZER_PIN 13   // Còi báo động Buzzer

#define SS_PIN     5    // Chân chọn chip RFID RC522
#define RST_PIN    27   // Chân Reset RFID RC522
MFRC522 rfid(SS_PIN, RST_PIN);

HardwareSerial fpSerial(2); // Cảm biến vân tay AS608 dùng UART2 (RX16, TX17)
Adafruit_Fingerprint finger = Adafruit_Fingerprint(&fpSerial);

BH1750 lightMeter;          // Cảm biến cường độ ánh sáng I2C
Adafruit_SHT31 sht31 = Adafruit_SHT31(); // Cảm biến Nhiệt độ - Độ ẩm I2C
#define MQ2_PIN        34   // Chân đọc Analog nồng độ Gas/Khói
const int GAS_THRESHOLD = 1000; // Ngưỡng kích hoạt báo động Gas

// Định nghĩa màn hình OLED 1.3 inch giao tiếp I2C sử dụng driver SH1106
U8G2_SH1106_128X64_NONAME_F_HW_I2C u8g2(U8G2_R0, /* reset=*/ U8X8_PIN_NONE);


float Kp       = 1.7313;
float Ki       = 1.3831;
float integral = 0;
float currentLux = 0;

String modeLight        = "AUTO";
int    pidLux           = 300;
String manualStateLight = "OFF";
int    manualPWMLight   = 255;

String modeFan    = "AUTO";
String stateFan   = "OFF"; 

float currentTemp     = 0;
float currentHumidity = 0;
int   gasValue        = 0;

#define MAX_RFID 20
String uidList[MAX_RFID];
int    totalRFID   = 0;
int    totalFinger = 0;

bool isWelcomeActive = false;       
unsigned long oledWelcomeTimeout = 0;

bool hasBH1750 = false; // Cờ kiểm tra vật lý cảm biến ánh sáng
bool hasSHT30  = false; // Cờ kiểm tra vật lý cảm biến nhiệt ẩm

// TIMER KIỂM SOÁT THỜI GIAN (Non-blocking)

unsigned long lastFirebaseSync = 0;
unsigned long lastHistoryPush  = 0;
unsigned long lastPIDTime      = 0; 
unsigned long lastRFID         = 0;
unsigned long lastFinger       = 0;
unsigned long lastOledUpdate   = 0; 

// HÀM KHAI BÁO BÁO TRƯỚC (PROTOTYPES)
unsigned long getTimestamp();
void syncRFIDFromFirebase();
void handleFirebaseSync();
void handleLight();
void handleFan();
void handleRFID();
void handleFinger();
void checkRemoteUnlock();
void checkAdminCommand();
void openDoor(String actionMsg, String userMsg);
void updateOLED();
String readUID();
bool   checkUID(String uid);
void   learnCard(String userName);
void   deleteCard(String uid);
int    getFingerprintID();
void   learnFinger(String userName);
void   deleteFinger(int id);
void   successAdmin();
void   failAdmin();
void   beepOK();
void   beepError();

// HÀM LẤY UNIX TIMESTAMP 
unsigned long getTimestamp() {
  time_t now;
  struct tm timeinfo;
  if (!getLocalTime(&timeinfo)) return 0;
  time(&now);
  return (unsigned long)now;
}

// CẤU HÌỂU CẤU HÌNH BAN ĐẦU (SETUP)
void setup() {
  WRITE_PERI_REG(RTC_CNTL_BROWN_OUT_REG, 0);

  Serial.begin(115200);
  Serial.println("\n==============================");
  Serial.println("  SMARTHOME ESP32 SYSTEM v3.2");
  Serial.println("==============================");

  pinMode(LOCK_PIN,   OUTPUT);
  pinMode(FAN_PIN,    OUTPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  pinMode(MQ2_PIN,    INPUT);
  
  digitalWrite(LOCK_PIN,   LOW);
  digitalWrite(FAN_PIN,    LOW);
  digitalWrite(BUZZER_PIN, LOW);

  Wire.begin();
  
  // Khởi động màn hình OLED lập tức khi cấp nguồn
  u8g2.begin();
  u8g2.clearBuffer();
  u8g2.setFont(u8g2_font_6x10_tf);
  u8g2.drawStr(10, 25, "OLED Initialized.");
  u8g2.drawStr(10, 45, "Connecting WiFi...");
  u8g2.sendBuffer();
  Serial.println("[OK] OLED Screen Initialized.");

  // Khởi động an toàn cảm biến ánh sáng, không có dây thì bypass tránh treo chip
  if (lightMeter.begin(BH1750::CONTINUOUS_HIGH_RES_MODE)) {
    Serial.println("[OK] BH1750 Real Sensor found.");
    hasBH1750 = true;
  } else {
    Serial.println("[WARN] Missing BH1750! Bypass completed.");
  }

  // Khởi động an toàn cảm biến nhiệt độ độ ẩm, không có dây thì bypass tránh treo chip
  if (sht31.begin(0x44)) {
    Serial.println("[OK] SHT30 Real Sensor found.");
    hasSHT30 = true;
  } else {
    Serial.println("[WARN] Missing SHT30! Bypass completed.");
  }

  ledcAttach(LAMP_PIN, PWM_FREQ, PWM_RES);
  ledcWrite(LAMP_PIN, 0);

  SPI.begin();
  rfid.PCD_Init();

  fpSerial.begin(57600, SERIAL_8N1, 16, 17);
  finger.begin(57600);
  finger.verifyPassword();

  analogReadResolution(12);

  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFiManager wm;
  if (!wm.autoConnect("SMARTHOME_SETUP")) {
    delay(3000);
    ESP.restart();
  }

  // Tiến trình đồng bộ giờ NTP chống treo mạng
  configTime(gmtOffset_sec, daylightOffset, ntpServer);
  Serial.println("[NTP] Dang yeu cau dong bo gio tu server...");
  
  u8g2.clearBuffer();
  u8g2.drawStr(10, 35, "Syncing NTP Time...");
  u8g2.sendBuffer();

  struct tm timeinfo;
  int ntpRetry = 0;
  while (!getLocalTime(&timeinfo, 1000) && ntpRetry < 5) {
    ntpRetry++;
    Serial.print(".");
    delay(1000);
  }

  if(ntpRetry >= 5) {
    Serial.println("\n[WARN] NTP Timeout! Tam thoi lay Unix = 0.");
  } else {
    char timeBuf[50];
    strftime(timeBuf, sizeof(timeBuf), "%d/%m/%Y %H:%M:%S", &timeinfo);
    Serial.printf("\n[OK] NTP SYNC THANH CONG! Gio hien tai: %s\n", timeBuf);
  }

  config.host = FIREBASE_HOST;
  config.signer.tokens.legacy_token = FIREBASE_AUTH;
  config.timeout.serverResponse = 1500;
  
  // Ép kết nối Firebase gọn gàng, tránh nghẽn luồng
  Firebase.begin(&config, &auth);
  Firebase.reconnectWiFi(true);
  fbdo.setResponseSize(2048);

  syncRFIDFromFirebase();
  
  u8g2.clearBuffer();
  u8g2.drawStr(15, 35, "SYSTEM READY !");
  u8g2.sendBuffer();
  Serial.println("\n>>> HE THONG DA SAN SANG VAN HANH <<<\n");
  beepOK();
}

// CHƯƠNG TRÌNH VÒNG LẶP CHÍNH (LOOP)
void loop() {
  if (millis() - lastFirebaseSync > 3000) { 
    handleFirebaseSync();
  }
  
  // --- CHU KỲ ĐƯỢC CHỈNH VỀ 100MS: PHÙ HỢP VỚI CẢM BIẾN VÀ TRIỆT TIÊU LỖI LỆCH MỘT NỬA SETPOINT ---
  if (millis() - lastPIDTime > 100) { 
    handleLight();
  }
  
  handleFan();
  if (millis() - lastRFID > 500) { 
    lastRFID = millis();
    handleRFID();
  }
  if (millis() - lastFinger > 100) { 
    lastFinger = millis();
    handleFinger();
  }
  if (millis() - lastOledUpdate > 400) { 
    lastOledUpdate = millis();
    updateOLED();
  }
}

//   MÔ TẢ CHI TIẾT CÁC HÀM CHỨC NĂNG

void updateOLED() {
  if (isWelcomeActive) {
    if (millis() < oledWelcomeTimeout) return;
    else isWelcomeActive = false;
  }

  u8g2.clearBuffer();
  u8g2.drawFrame(0, 0, 128, 64);
  u8g2.drawHLine(0, 14, 128);
  u8g2.setFont(u8g2_font_6x10_tf);
  u8g2.drawStr(16, 11, "SMARTHOME SYSTEM");

  u8g2.setCursor(5, 32);
  if (hasSHT30) u8g2.print("Temp: " + String(currentTemp, 1) + " C");
  else u8g2.print("Temp: N/A");

  u8g2.setCursor(5, 52);
  if (hasSHT30) u8g2.print("Humi: " + String(currentHumidity, 0) + " %");
  else u8g2.print("Humi: N/A");

  u8g2.setCursor(68, 32);
  if (hasBH1750) u8g2.print("Lux: " + String((int)currentLux));
  else u8g2.print("Lux: N/A");

  u8g2.setCursor(68, 52);
  u8g2.print("Gas: " + String(gasValue));

  u8g2.sendBuffer();
}

void handleFirebaseSync() {
  lastFirebaseSync = millis();
  if (hasSHT30) {
    float t = sht31.readTemperature();
    float h = sht31.readHumidity();
    if (!isnan(t) && !isnan(h)) { currentTemp = t; currentHumidity = h; }
  }
  gasValue = analogRead(MQ2_PIN);
  unsigned long timestamp = getTimestamp();
  
  FirebaseJson updateData;
  updateData.set("NhietDo", currentTemp);
  updateData.set("DoAm",    currentHumidity);
  updateData.set("AnhSang", currentLux);
  updateData.set("Gas",      gasValue);
  
  Firebase.updateNode(fbdo, "/CamBien", updateData);
  Firebase.setString(fbdo, "/CanhBao/Gas", (gasValue > GAS_THRESHOLD) ? "DANGER" : "SAFE");

  if (timestamp > 1000000000 && (millis() - lastHistoryPush > 30000)) {
    lastHistoryPush = millis();
    FirebaseJson jsonNhietDo, jsonDoAm, jsonAnhSang, jsonGas;
    jsonNhietDo.set("value", currentTemp); jsonNhietDo.set("timestamp", timestamp);
    jsonDoAm.set("value", currentHumidity); jsonDoAm.set("timestamp", timestamp);
    jsonAnhSang.set("value", (int)currentLux); jsonAnhSang.set("timestamp", timestamp);
    jsonGas.set("value", gasValue);
    jsonGas.set("timestamp", timestamp);
    
    Firebase.pushJSON(fbdo, "/LichSuCamBien/NhietDo",  jsonNhietDo);
    Firebase.pushJSON(fbdo, "/LichSuCamBien/DoAm",     jsonDoAm);
    Firebase.pushJSON(fbdo, "/LichSuCamBien/AnhSang",  jsonAnhSang);
    Firebase.pushJSON(fbdo, "/LichSuCamBien/Gas",      jsonGas);
  }

  if (Firebase.getString(fbdo, "/CaiDat/Mode_Light"))         modeLight        = fbdo.stringData();
  if (Firebase.getInt(fbdo,    "/CaiDat/PID_Lux"))            pidLux           = fbdo.intData();
  if (Firebase.getString(fbdo, "/CaiDat/Manual_State_Light")) manualStateLight = fbdo.stringData();
  if (Firebase.getInt(fbdo,    "/CaiDat/Manual_PWM_Light"))   manualPWMLight   = fbdo.intData();
  if (Firebase.getString(fbdo, "/CaiDat/Mode_Fan"))           modeFan          = fbdo.stringData();
  if (Firebase.getString(fbdo, "/ThietBi/Quat"))              stateFan         = fbdo.stringData();
  
  checkRemoteUnlock();
  checkAdminCommand();
}

void handleLight() {
  float dt = (millis() - lastPIDTime) / 1000.0;
  lastPIDTime = millis();
  
  if (hasBH1750) {
    float rawLux = lightMeter.readLightLevel();
    
    // --- BỘ LỌC THÔNG THẤP (LOW-PASS FILTER): GIẢI QUYẾT TRIỆT TIÊU LỖI NHẢY LOẠN XUÂN KHI ĐỔI GÓC ---
    if (rawLux >= 0) {
      currentLux = (0.15 * rawLux) + (0.85 * currentLux);
    }
  }
  
  if (modeLight == "AUTO") {
    float error = (float)pidLux - currentLux;
    
    if (error > -100 && error < 100) { 
      integral += error * dt; 
    } else { 
      integral = 0;
    }
    
    float output = (Kp * error) + (Ki * integral);
    int pwmValue = (int)output;
    if (pwmValue > 255) pwmValue = 255;
    if (pwmValue < 0)   pwmValue = 0;
    
    ledcWrite(LAMP_PIN, pwmValue);
    
    // In log giám sát dao động mượt mà của bộ lọc và xung PWM xuất ra
    static unsigned long lastDebugPrint = 0;
    if (millis() - lastDebugPrint > 300) { 
      lastDebugPrint = millis();
      Serial.printf("[PI LIGHT] Target:%d | FilteredLux:%.1f | Error:%.1f | PWM_Out:%d\n", 
                    pidLux, currentLux, error, pwmValue);
    }
    
  } else if (modeLight == "MANUAL") {
    integral = 0;
    ledcWrite(LAMP_PIN, (manualStateLight == "ON") ? manualPWMLight : 0);
  }
}

void openDoor(String actionMsg, String userMsg) {
  Serial.println("=== " + actionMsg + " | " + userMsg + " ===");
  Firebase.setString(fbdo, "/ThietBi/Cua/Status", "OPEN");

  if (actionMsg.indexOf("RFID") != -1 || actionMsg.indexOf("Van tay") != -1) {
    isWelcomeActive = true;
    oledWelcomeTimeout = millis() + 3000; 
    u8g2.clearBuffer();
    u8g2.drawFrame(0, 0, 128, 64);
    u8g2.setFont(u8g2_font_7x14B_tf); 
    u8g2.drawStr(34, 25, "WELCOME");
    u8g2.drawStr(24, 45, "SMARTHOME");
    u8g2.sendBuffer();
  }

  digitalWrite(LOCK_PIN, HIGH);
  beepOK();
  
  struct tm timeinfo; 
  String timeStr = "Khong ro thoi gian";
  if (getLocalTime(&timeinfo, 10)) { 
    char buf[50]; 
    strftime(buf, sizeof(buf), "%d/%m/%Y %H:%M:%S", &timeinfo); 
    timeStr = String(buf);
  }
  
  FirebaseJson json; 
  json.set("action", actionMsg); 
  json.set("fullname", userMsg); 
  json.set("time", timeStr);
  Firebase.pushJSON(fbdo, "/LichSu", json);
  
  delay(3000); 
  digitalWrite(LOCK_PIN, LOW);
  Firebase.setString(fbdo, "/ThietBi/Cua/Status", "LOCKED");
}

void syncRFIDFromFirebase() {
  if (Firebase.getJSON(fbdo, "/ThietBi/Cua/DanhSach_RFID")) {
    String jsonStr = fbdo.jsonString();
    if (jsonStr == "null" || jsonStr == "{}") { 
      totalRFID = 0; 
      return;
    }
    totalRFID = 0; 
    int pos = 0;
    while ((pos = jsonStr.indexOf("\"uid\":\"", pos)) != -1 && totalRFID < MAX_RFID) {
      pos += 7; 
      int endPos = jsonStr.indexOf("\"", pos);
      if (endPos != -1) {
        String extractedUID = jsonStr.substring(pos, endPos); 
        extractedUID.toUpperCase();
        bool isDuplicate = false;
        for (int i = 0; i < totalRFID; i++) { 
          if (uidList[i] == extractedUID) { 
            isDuplicate = true;
            break; 
          } 
        }
        if (!isDuplicate) { 
          uidList[totalRFID] = extractedUID;
          totalRFID++; 
        }
        pos = endPos;
      }
    }
    Serial.printf("[OK] Dong bo thanh cong %d the RFID vao local.\n", totalRFID);
  } else { 
    totalRFID = 0; 
  }
}

void handleFan() { 
  bool fanOn = false;
  if (modeFan == "AUTO") { 
    fanOn = (gasValue > GAS_THRESHOLD);
  } else if (modeFan == "MANUAL") { 
    fanOn = (stateFan == "ON");
  }
  digitalWrite(FAN_PIN, fanOn ? HIGH : LOW); 
}

void handleRFID() { 
  String uid = readUID();
  if (uid == "") return; 
  if (checkUID(uid)) { 
    String userName = "The RFID (" + uid + ")";
    if (Firebase.getString(fbdo, "/ThietBi/Cua/DanhSach_RFID/" + uid + "/name")) userName = fbdo.stringData(); 
    openDoor("Mo cua bang the RFID", userName);
  } else { 
    beepError(); 
  } 
}

void handleFinger() { 
  int id = getFingerprintID();
  if (id > 0) { 
    String firebasePath = "/ThietBi/Cua/DanhSach_Finger/" + String(id) + "/name";
    if (Firebase.getString(fbdo, firebasePath)) { 
      String userName = fbdo.stringData(); 
      openDoor("Mo cua bang Van tay", userName);
    } else { 
      beepError();
      if (finger.deleteModel(id) == FINGERPRINT_OK) {}
    } 
  } else if (id == -2) { 
    beepError();
  } 
}

void checkRemoteUnlock() { 
  if (!Firebase.getString(fbdo, "/ThietBi/Cua/Remote_Unlock")) return;
  if (fbdo.stringData() == "ON") { 
    openDoor("Mo cua tu xa", "App Dien thoai"); 
    Firebase.setString(fbdo, "/ThietBi/Cua/Remote_Unlock", "OFF");
  } 
}

void checkAdminCommand() { 
  if (!Firebase.getString(fbdo, "/ThietBi/Cua/Admin_Command/status")) return; 
  if (fbdo.stringData() != "WAITING") return; 
  if (!Firebase.getString(fbdo, "/ThietBi/Cua/Admin_Command/cmd")) return;
  String cmd = fbdo.stringData(); String tempName = ""; String target = ""; 
  if (Firebase.getString(fbdo, "/ThietBi/Cua/Admin_Command/temp_name")) tempName = fbdo.stringData();
  if (Firebase.getString(fbdo, "/ThietBi/Cua/Admin_Command/target")) target = fbdo.stringData(); 
  beepOK(); 
  if (cmd == "ADD_RFID") learnCard(tempName); 
  else if (cmd == "DEL_RFID") deleteCard(target); 
  else if (cmd == "ADD_FINGER") learnFinger(tempName); 
  else if (cmd == "DEL_FINGER") deleteFinger(target.toInt()); 
  Firebase.setString(fbdo, "/ThietBi/Cua/Admin_Command/cmd", "IDLE");
}

String readUID() { 
  if (!rfid.PICC_IsNewCardPresent()) return ""; 
  if (!rfid.PICC_ReadCardSerial()) return ""; 
  String uid = "";
  for (byte i = 0; i < rfid.uid.size; i++) { 
    if (rfid.uid.uidByte[i] < 0x10) uid += "0";
    uid += String(rfid.uid.uidByte[i], HEX); 
  } 
  uid.toUpperCase(); rfid.PICC_HaltA(); rfid.PCD_StopCrypto1(); return uid;
}

bool checkUID(String uid) { 
  for (int i = 0; i < totalRFID; i++) { 
    if (uidList[i] == uid) return true;
  } 
  return false; 
}

void learnCard(String userName) { 
  unsigned long timeout = millis(); String newUID = ""; rfid.PCD_Init(); 
  while (millis() - timeout < 15000) { newUID = readUID(); if (newUID != "") break; delay(50); } 
  if (newUID == "") { failAdmin(); return; } 
  if (totalRFID >= MAX_RFID) { failAdmin(); return; } 
  for (int i = 0; i < totalRFID; i++) { if (uidList[i] == newUID) { failAdmin(); return; } } 
  uidList[totalRFID++] = newUID;
  Firebase.setString(fbdo, "/ThietBi/Cua/DanhSach_RFID/" + newUID + "/uid",  newUID);
  Firebase.setString(fbdo, "/ThietBi/Cua/DanhSach_RFID/" + newUID + "/name", userName); 
  successAdmin(); delay(2000); lastRFID = millis();
}

void deleteCard(String uid) {
  bool found = false;
  for (int i = 0; i < totalRFID; i++) { if (uidList[i] == uid) { for (int j = i; j < totalRFID - 1; j++) uidList[j] = uidList[j + 1]; totalRFID--; found = true; break; } } 
  Firebase.deleteNode(fbdo, "/ThietBi/Cua/DanhSach_RFID/" + uid); found ? successAdmin() : failAdmin();
}

void learnFinger(String userName) {
  totalFinger++; int id = totalFinger; int p = -1; unsigned long timeout; timeout = millis();
  while (p != FINGERPRINT_OK && millis() - timeout < 15000) { p = finger.getImage(); delay(10); } 
  if (p != FINGERPRINT_OK) { failAdmin(); return; } 
  if (finger.image2Tz(1) != FINGERPRINT_OK) { failAdmin(); return; }
  Firebase.setString(fbdo, "/ThietBi/Cua/Admin_Command/status", "SCAN_1_OK");
  beepOK(); delay(2000); p = -1; timeout = millis();
  while (p != FINGERPRINT_OK && millis() - timeout < 15000) { p = finger.getImage(); delay(10); } 
  if (p != FINGERPRINT_OK) { failAdmin(); return; } 
  if (finger.image2Tz(2) != FINGERPRINT_OK) { failAdmin(); return; } 
  if (finger.createModel() != FINGERPRINT_OK)  { failAdmin(); return; }
  if (finger.storeModel(id) != FINGERPRINT_OK) { failAdmin(); return; } 
  Firebase.setInt(fbdo,    "/ThietBi/Cua/DanhSach_Finger/" + String(id) + "/id",   id);
  Firebase.setString(fbdo, "/ThietBi/Cua/DanhSach_Finger/" + String(id) + "/name", userName); 
  successAdmin();
}

void deleteFinger(int id) { 
  uint8_t p = finger.deleteModel(id);
  Firebase.deleteNode(fbdo, "/ThietBi/Cua/DanhSach_Finger/" + String(id)); 
  (p == FINGERPRINT_OK) ? successAdmin() : failAdmin(); 
}

int getFingerprintID() { 
  uint8_t p = finger.getImage();
  if (p != FINGERPRINT_OK) return -1; 
  p = finger.image2Tz(); 
  if (p != FINGERPRINT_OK) return -1; 
  p = finger.fingerSearch();
  if (p == FINGERPRINT_OK) return finger.fingerID; 
  if (p == FINGERPRINT_NOTFOUND) return -2; 
  return -1; 
}

void successAdmin() { Firebase.setString(fbdo, "/ThietBi/Cua/Admin_Command/status", "SUCCESS"); beepOK(); }
void failAdmin() { Firebase.setString(fbdo, "/ThietBi/Cua/Admin_Command/status", "FAILED"); beepError(); }
void beepOK() { digitalWrite(BUZZER_PIN, HIGH); delay(120); digitalWrite(BUZZER_PIN, LOW); }
void beepError() { for (int i = 0; i < 3; i++) { digitalWrite(BUZZER_PIN, HIGH); delay(100); digitalWrite(BUZZER_PIN, LOW);  delay(100); } }