# =============================================================================
#  pso_optimize.py – PSO tìm [Kp, Ki], xuất Excel
#
#  pip install numpy openpyxl
# =============================================================================

import numpy as np
import openpyxl
from datetime import datetime
from config import *


def simulate_pi(Kp, Ki, t_end=T_END, dt=DT):
    delay = max(1, int(THETA / dt))
    buf = np.zeros(delay + 1)
    t = np.arange(0, t_end, dt)
    y = 0.0
    integral = 0.0
    y_arr = []

    for ti in t:
        e = 1.0 - y
        integral = np.clip(integral + e * dt, -ANTI_WINDUP, ANTI_WINDUP)
        u = np.clip(Kp * e + Ki * integral, 0, 1)
        buf[1:] = buf[:-1]
        buf[0] = u
        ud = buf[-1]
        y += (-y + K * ud) / TAU * dt
        y_arr.append(max(0.0, y))

    return t, np.array(y_arr)


def calc_metrics(t, y):
    dt_val = t[1] - t[0]
    e = 1.0 - y
    itae = float(np.sum(t * np.abs(e)) * dt_val)
    os_p = max(0.0, (float(np.max(y)) - 1.0) * 100.0)

    out = np.where(np.abs(y - 1.0) > 0.02)[0]
    ts = float(t[out[-1]]) if len(out) else 0.0

    i10 = np.argmax(y >= 0.10)
    i90 = np.argmax(y >= 0.90)
    tr = float(t[i90] - t[i10]) if i90 > i10 else 0.0

    return {"itae": itae, "os_p": os_p, "ts": ts, "tr": tr}


def fitness_PI(Kp, Ki):
    if Kp <= 0 or Ki <= 0:
        return 1e9
    t, y = simulate_pi(Kp, Ki)
    dt_val = t[1] - t[0]
    e = 1.0 - y

    if not np.all(np.isfinite(y)):
        return 1e9

    itae = float(np.sum(t * np.abs(e)) * dt_val)
    os_val = max(0.0, float(np.max(y)) - 1.0)
    if os_val > 0.10:
        itae += 10.0 * (os_val - 0.10)
    return itae


def run_pso(seed=17):
    np.random.seed(seed)

    lb = np.array([KP_BOUNDS[0], KI_BOUNDS[0]])
    ub = np.array([KP_BOUNDS[1], KI_BOUNDS[1]])

    pos = lb + np.random.rand(N_PARTICLES, 2) * (ub - lb)
    vel = np.zeros_like(pos)
    vmax = 0.2 * (ub - lb)

    pbest = pos.copy()
    pbest_val = np.array([fitness_PI(p[0], p[1]) for p in pos])

    g_idx = np.argmin(pbest_val)
    gbest = pbest[g_idx].copy()
    gbest_val = pbest_val[g_idx]

    hist_fit, hist_kp, hist_ki = [], [], []

    print("=" * 55)
    print("  PSO TIM [Kp, Ki] CHO BO PI  (Kd = 0)")
    print(f"  Hat={N_PARTICLES}  |  Iter={N_ITERATIONS}")
    print("=" * 55)

    for it in range(N_ITERATIONS):
        w = W_START - 0.5 * it / N_ITERATIONS
        r1 = np.random.rand(N_PARTICLES, 2)
        r2 = np.random.rand(N_PARTICLES, 2)

        vel = np.clip(
            w * vel + C1 * r1 * (pbest - pos) + C2 * r2 * (gbest - pos),
            -vmax, vmax
        )
        pos = np.clip(pos + vel, lb, ub)

        for j in range(N_PARTICLES):
            val = fitness_PI(pos[j, 0], pos[j, 1])
            if val < pbest_val[j]:
                pbest[j] = pos[j].copy()
                pbest_val[j] = val
            if val < gbest_val:
                gbest = pos[j].copy()
                gbest_val = val

        hist_fit.append(gbest_val)
        hist_kp.append(gbest[0])
        hist_ki.append(gbest[1])

        if (it + 1) % 25 == 0 or it == 0:
            print(f"  Iter {it+1:>3d}/{N_ITERATIONS}  |  "
                  f"ITAE={gbest_val:.6f}  |  "
                  f"Kp={gbest[0]:.4f}  Ki={gbest[1]:.4f}")

    Kp_opt = float(gbest[0])
    Ki_opt = float(gbest[1])
    print(f"\n  >> KET QUA: Kp={Kp_opt:.4f}  Ki={Ki_opt:.4f}  Kd=0")

    return Kp_opt, Ki_opt, gbest_val, hist_fit, hist_kp, hist_ki


if __name__ == "__main__":
    Kp_opt, Ki_opt, itae_opt, hist_fit, hist_kp, hist_ki = run_pso()

    t_pi, y_pi = simulate_pi(Kp_opt, Ki_opt)
    m = calc_metrics(t_pi, y_pi)

    print(f"\n  ITAE={m['itae']:.4f}  OS={m['os_p']:.2f}%  "
          f"ts={m['ts']:.3f}s  tr={m['tr']:.3f}s")

    # ── EXCEL ──
    wb = openpyxl.Workbook()

    ws1 = wb.active
    ws1.title = "Ket Qua PSO"
    ws1.append(["KET QUA TOI UU HOA PSO - BO DIEU KHIEN PI"])
    ws1.append([f"Ngo Minh Quy - DATN 2026 | "
                f"{datetime.now().strftime('%d/%m/%Y %H:%M:%S')}"])
    ws1.append([f"G(s) = {K}*exp(-{THETA}s) / ({TAU}s+1)"])
    ws1.append([])
    ws1.append(["Tham so PSO", "Gia tri"])
    ws1.append(["So hat", N_PARTICLES])
    ws1.append(["So vong lap", N_ITERATIONS])
    ws1.append(["w", f"{W_START} -> 0.4"])
    ws1.append(["c1", C1])
    ws1.append(["c2", C2])
    ws1.append(["Kp trong", f"[{KP_BOUNDS[0]}, {KP_BOUNDS[1]}]"])
    ws1.append(["Ki trong", f"[{KI_BOUNDS[0]}, {KI_BOUNDS[1]}]"])
    ws1.append([])
    ws1.append(["KET QUA"])
    ws1.append(["Kp", round(Kp_opt, 4)])
    ws1.append(["Ki", round(Ki_opt, 4)])
    ws1.append(["Kd", "0"])
    ws1.append(["ITAE", round(itae_opt, 6)])
    ws1.append(["OS (%)", round(m["os_p"], 2)])
    ws1.append(["ts (s)", round(m["ts"], 3)])
    ws1.append(["tr (s)", round(m["tr"], 3)])

    ws2 = wb.create_sheet("Lich Su Hoi Tu")
    ws2.append(["Iteration", "ITAE", "Kp", "Ki"])
    for i in range(N_ITERATIONS):
        ws2.append([i + 1, round(hist_fit[i], 6),
                    round(hist_kp[i], 4), round(hist_ki[i], 4)])

    ws3 = wb.create_sheet("Du Lieu Dap Ung")
    ws3.append(["t (s)", "y_PI"])
    step = max(1, len(t_pi) // 300)
    for i in range(0, len(t_pi), step):
        ws3.append([round(float(t_pi[i]), 4), round(float(y_pi[i]), 6)])

    ws4 = wb.create_sheet("Thuc Nghiem Step")
    ws4.append(["STT", "t (s)", "PWM", "Lux do", "Lux ly tuong",
                "Sai so", "Ghi chu"])
    for i, row in enumerate(EXP_DATA):
        ws4.append([i + 1] + list(row))

    fname = "PSO_KetQua.xlsx"
    wb.save(fname)
    print(f"\n  >> Da luu: {fname}")
