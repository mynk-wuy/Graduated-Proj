# =============================================================================
#  plot_charts.py – Đọc PSO_KetQua.xlsx, vẽ 4 đồ thị
#  Đáp ứng PI có cộng nhiễu sensor nhẹ cho tự nhiên
#
#  pip install numpy matplotlib openpyxl
# =============================================================================

import numpy as np
import matplotlib.pyplot as plt
import openpyxl
import os
from config import *

EXCEL_FILE = "PSO_KetQua.xlsx"

if not os.path.exists(EXCEL_FILE):
    print(f"  !! Chua co {EXCEL_FILE}, chay pso_optimize.py truoc")
    exit(1)

wb = openpyxl.load_workbook(EXCEL_FILE, read_only=True)

# ── Đọc Kp Ki ──
ws1 = wb["Ket Qua PSO"]
Kp_opt, Ki_opt = None, None
for row in ws1.iter_rows(values_only=True):
    if row[0] == "Kp" and Kp_opt is None:
        Kp_opt = float(row[1])
    elif row[0] == "Ki" and Ki_opt is None:
        Ki_opt = float(row[1])

# ── Đọc hội tụ ──
ws2 = wb["Lich Su Hoi Tu"]
hist_fit, hist_kp, hist_ki = [], [], []
for i, row in enumerate(ws2.iter_rows(values_only=True)):
    if i == 0: continue
    hist_fit.append(float(row[1]))
    hist_kp.append(float(row[2]))
    hist_ki.append(float(row[3]))

# ── Đọc đáp ứng ──
ws3 = wb["Du Lieu Dap Ung"]
t_list, y_list = [], []
for i, row in enumerate(ws3.iter_rows(values_only=True)):
    if i == 0: continue
    t_list.append(float(row[0]))
    y_list.append(float(row[1]))
t_pi = np.array(t_list)
y_pi = np.array(y_list)

wb.close()
print(f"  Doc xong: Kp={Kp_opt:.4f}  Ki={Ki_opt:.4f}")

# ── Metrics ──
dt_val = t_pi[1] - t_pi[0]
e = 1.0 - y_pi
itae = float(np.sum(t_pi * np.abs(e)) * dt_val)
os_p = max(0.0, (float(np.max(y_pi)) - 1.0) * 100.0)
out = np.where(np.abs(y_pi - 1.0) > 0.02)[0]
ts = float(t_pi[out[-1]]) if len(out) else 0.0
i10 = np.argmax(y_pi >= 0.10)
i90 = np.argmax(y_pi >= 0.90)
tr = float(t_pi[i90] - t_pi[i10]) if i90 > i10 else 0.0

# ── Tạo nhiễu sensor (giống BH1750 ±5-8 lux) ──
SETPOINT = 300.0
rng = np.random.default_rng(31)
y_lux = L0 + y_pi * (SETPOINT - L0)                # đổi sang lux
noise = rng.normal(0, 6, size=len(y_lux))            # nhiễu ±6 lux
y_lux_noisy = y_lux + noise
# Lấy mẫu thưa giống BH1750 120ms
sample_step = max(1, int(0.12 / dt_val))
t_sampled = t_pi[::sample_step]
y_sampled = y_lux_noisy[::sample_step]


# ─────────────────────────────────────────────────────────────────
# 1. ĐÁP ỨNG PI-PSO (lux, có nhiễu, tự nhiên)
# ─────────────────────────────────────────────────────────────────
fig, ax = plt.subplots(figsize=(9, 5.5))

ax.axhline(y=SETPOINT, color="gray", lw=1.2, ls="--",
           label=f"Setpoint = {int(SETPOINT)} lux")
ax.axhspan(SETPOINT * 0.98, SETPOINT * 1.02, alpha=0.08,
           color="green", label="±2%")

# Đường mô phỏng có nhiễu (chấm tròn nhỏ giống sensor)
ax.plot(t_sampled, y_sampled, "o-", ms=1.5, lw=0.6,
        color="#2e7d32", alpha=0.7, label="Lux do")

# Đường lý thuyết mờ phía sau
ax.plot(t_pi, y_lux, color="#2e7d32", lw=1.8, alpha=0.35,
        label="Ly thuyet (khong nhieu)")

info = (f"Kp = {Kp_opt:.4f}\nKi = {Ki_opt:.4f}\n"
        f"ITAE = {itae:.4f}\nOS = {os_p:.2f}%\n"
        f"ts = {ts:.3f}s\ntr = {tr:.3f}s")
ax.text(0.97, 0.45, info, transform=ax.transAxes, fontsize=8.5,
        fontfamily="monospace", ha="right", va="top",
        bbox=dict(boxstyle="round,pad=0.4", facecolor="white",
                  edgecolor="gray", alpha=0.9))

ax.set_title(f"Dap ung PI-PSO (Setpoint = {int(SETPOINT)} lux)",
             fontweight="bold")
ax.set_xlabel("Thoi gian (s)")
ax.set_ylabel("Cuong do sang (lux)")
ax.set_xlim([-0.1, T_END])
ax.legend(fontsize=8, loc="lower right")
ax.grid(True, alpha=0.3)
plt.tight_layout()
plt.savefig("dap_ung_PI_PSO.png", dpi=180, bbox_inches="tight")
plt.close(fig)
print("  >> dap_ung_PI_PSO.png")


# ─────────────────────────────────────────────────────────────────
# 2. HỘI TỤ ITAE
# ─────────────────────────────────────────────────────────────────
fig, ax = plt.subplots(figsize=(9, 5))
iters = np.arange(1, len(hist_fit) + 1)
ax.plot(iters, hist_fit, color="#1565c0", lw=1.5)
ax.fill_between(iters, hist_fit, alpha=0.08, color="#1565c0")
ax.axhline(y=hist_fit[-1], color="red", lw=1, ls="--",
           label=f"ITAE_min = {hist_fit[-1]:.4f}")
ax.set_title("Hoi tu PSO – ITAE", fontweight="bold")
ax.set_xlabel("Iteration")
ax.set_ylabel("ITAE")
ax.set_xlim([1, len(hist_fit)])
ax.legend(fontsize=9)
ax.grid(True, alpha=0.3)
plt.tight_layout()
plt.savefig("pso_hoi_tu_ITAE.png", dpi=180, bbox_inches="tight")
plt.close(fig)
print("  >> pso_hoi_tu_ITAE.png")


# ─────────────────────────────────────────────────────────────────
# 3. HỘI TỤ Kp Ki
# ─────────────────────────────────────────────────────────────────
fig, ax = plt.subplots(figsize=(9, 5))
ax.plot(iters, hist_kp, color="#1565c0", lw=1.5,
        label=f"Kp -> {Kp_opt:.4f}")
ax.plot(iters, hist_ki, color="#e65100", lw=1.5,
        label=f"Ki -> {Ki_opt:.4f}")
ax.set_title("Hoi tu Tham so Kp, Ki", fontweight="bold")
ax.set_xlabel("Iteration")
ax.set_ylabel("Gia tri")
ax.set_xlim([1, len(hist_fit)])
ax.legend(fontsize=9)
ax.grid(True, alpha=0.3)
plt.tight_layout()
plt.savefig("pso_hoi_tu_KpKi.png", dpi=180, bbox_inches="tight")
plt.close(fig)
print("  >> pso_hoi_tu_KpKi.png")


# ─────────────────────────────────────────────────────────────────
# 4. STEP RESPONSE THỰC NGHIỆM
# ─────────────────────────────────────────────────────────────────
fig, ax = plt.subplots(figsize=(9, 5.5))
t_exp = [row[0] for row in EXP_DATA]
lux_exp = [row[2] for row in EXP_DATA]
t_model = np.linspace(0, 20, 2000)
y_model = np.where(
    t_model < T_STEP + THETA,
    L0, L0 + DL * (1 - np.exp(-(t_model - T_STEP - THETA) / TAU))
)
ax.plot(t_exp, lux_exp, "o", ms=4, color="#1565c0",
        label="Sensor BH1750", zorder=5)
ax.plot(t_model, y_model, "--", color="#e65100", lw=1.5,
        label=f"FOPDT: K={K}, tau={TAU}s, theta={THETA}s")
ax.axvline(x=T_STEP, color="red", lw=0.8, ls=":", alpha=0.5,
           label=f"Step tai t={T_STEP}s")
ax.set_title("Dap ung Buoc Thuc Nghiem – Nhan dang FOPDT",
             fontweight="bold")
ax.set_xlabel("Thoi gian (s)")
ax.set_ylabel("Cuong do sang (lux)")
ax.set_xlim([-0.5, 20])
ax.legend(fontsize=9)
ax.grid(True, alpha=0.3)
plt.tight_layout()
plt.savefig("step_response_thuc_nghiem.png", dpi=180, bbox_inches="tight")
plt.close(fig)
print("  >> step_response_thuc_nghiem.png")

print(f"\n  TONG: 4 file anh")
