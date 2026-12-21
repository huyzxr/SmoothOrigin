<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin Banner" width="100%" />

<br/>

[![Version](https://img.shields.io/badge/Version-2.2.0-0EA5E9?style=for-the-badge&logo=android&logoColor=white)](https://github.com/huyzxr/SmoothOrigin/releases/latest)
[![Target](https://img.shields.io/badge/OriginOS%206-Android%2014--16-10B981?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![Framework](https://img.shields.io/badge/libxposed-API%20102-6366F1?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![Languages](https://img.shields.io/badge/Languages-VI%20%7C%20EN%20%7C%20%E4%B8%AD%E6%96%87%20%7C%20RU-F59E0B?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![License](https://img.shields.io/badge/License-MIT-64748B?style=for-the-badge)](LICENSE)

<h3>Tối ưu hóa vật lý đóng, mở & chuyển đổi ứng dụng mượt mà 120Hz, chống khựng cho OriginOS 6</h3>

[**📥 Tải bản phát hành mới nhất (APK)**](https://github.com/huyzxr/SmoothOrigin/releases/latest) · [**✨ Tính năng**](#-tính-năng-nổi-bật) · [**⚙️ Cài đặt**](#-hướng-dẫn-cài-đặt) · [**🏗️ Kiến trúc**](#️-kiến-trúc-kỹ-thuật)

</div>

---

## ✨ Tính năng nổi bật

**SmoothOrigin v2.2.0** là module **libxposed API 102** siêu nhẹ (~70 KB, không quảng cáo, không chạy nền, **không còn cảnh báo `legacy` trên LSPosed đời mới**) dành cho `com.bbk.launcher2` trên **OriginOS 6** (vivo / iQOO). Kết hợp **Giữ nguyên hoạt ảnh gốc OriginOS** khi dùng bình thường + **Chống nghẽn đa app thích ứng (Adaptive Burst Guard)** khi đóng mở liên tiếp nhiều app, giúp máy vừa giữ trọn nét đẹp hoạt ảnh gốc vừa không bao giờ bị khựng.

| Tính năng | Mô tả chi tiết |
| :--- | :--- |
| **✨ Giữ nguyên hoạt ảnh gốc (Mặc định)** | Khi dùng bình thường, bảo toàn 100% đường cong lò xo, icon morph, độ mờ nền và Motion Blur gốc OriginOS 6 |
| **⚡ Chống nghẽn mở nhiều app (Adaptive Burst)** | Khi đóng mở liên tiếp nhiều app (`< 1.4s`), tự động xả tải GPU blur chồng chéo & nhả đuôi vô hình `<2px` giúp SurfaceFlinger luôn giữ trọn 120Hz |
| **🆕 Chuẩn mới libxposed API 102** | Sử dụng `io.github.libxposed:api:102` + `RemotePreferences` + `XposedService` — hiển thị nhãn **`API 102`** và xóa sạch cảnh báo vàng `legacy` trong LSPosed |
| **🔥 Khóa mượt 120Hz & Giảm trễ 3→1 frame** | Chặn hạ tần số quét về 60/90Hz trong `QuickstepFpsManager`/`RefreshRateUtils`, giảm `DeferFrameCount` từ `3 → 1` frame giúp vuốt nhạy hơn ~16ms |
| **🚀 Boost VPerf thông minh khi mở/chuyển app** | Gọi `QuickstepVPerfProxy.boostAsync(500)` ngay lúc chạm mở hoặc chuyển app nhanh (cooldown thích ứng 380ms/800ms chống quá nhiệt) |
| **🎛️ Tùy chỉnh lò xo nâng cao (Tùy chọn)** | Tắt công tắc *Giữ nguyên hoạt ảnh gốc* để mở khóa toàn bộ thanh chỉnh tốc độ, độ êm lò xo, thu phóng hình nền, Fast-Settle và chế độ mờ |
| **🔄 Đồng bộ Quick Switch & Đa nhiệm** | Tối ưu đồng thời SurfaceFlinger native (`_V_NRTransition`), Java `RectFSpringAnim`, `AnimationArgProvider` và `multiple.open/close` |
| **🛡️ Vá lỗi kẹt 2000ms & Alpha** | Chặn lỗi treo watchdog `dyBlur` 2000ms và khóa damping `alpha >= 1.00` ngăn spam lỗi `invalid alpha` |
| **🎛️ Live Reload & Buộc dừng 1 chạm** | Thay đổi thông số áp dụng ngay lập tức không cần reboot, tích hợp sẵn nút **Buộc dừng & khởi động lại Launcher** |
| **🌍 Đa ngôn ngữ & Sáng/Tối** | Giao diện tối giản gọn nhẹ, hỗ trợ **Tiếng Việt · English · 中文 · Русский**, chuyển **Sáng / Tối / Hệ thống** tức thì và đồng bộ avatar GitHub thời gian thực |
| **🪶 Siêu nhẹ · Zero Disk I/O** | Không đọc ổ đĩa trên luồng vẽ 120Hz — toàn bộ cấu hình nằm sẵn trên RAM và cập nhật qua Broadcast |

---

## 🏗️ Kiến trúc kỹ thuật (13 Hooks hoạt động)

```mermaid
flowchart LR
    UI["SmoothOrigin App<br/>(Live Settings UI)"] -->|ACTION_RELOAD Broadcast| RAM["SmoothOriginConfig<br/>(In-Memory · Zero Disk I/O)"]
    RAM --> H1["Hooks 1–2 · l.a & SF Native<br/>WindowTransition / LauncherAppTransition2 / n.l"]
    RAM --> H2["Hooks 3–5 · Gesture & Home<br/>RectFSpringAnim / AnimationArgProvider / DragLayer"]
    RAM --> H3["Hooks 6–7 · 120Hz Lock & Low-Latency<br/>QuickstepFpsManager / RefreshRateUtils / DeferFrameUtils"]
    RAM --> H4["Hooks 8–9 · GPU Relief & Early Boost<br/>apptransition.b3 / writeToParcel / QuickstepVPerfProxy"]
    H1 & H2 & H3 & H4 --> SF["OriginOS 6 SurfaceFlinger<br/>Silky 120Hz Output"]
```

### Thông số vật lý (Chế độ Tùy chỉnh nâng cao · v2.2.0)

| Thành phần | Damping Ratio (`d`) | Stiffness (`k`) | Ghi chú |
| :--- | :---: | :---: | :--- |
| **Mở ứng dụng — Mở êm (Mặc định)** | `0.95 – 0.96` | `330 – 365` | Lướt êm ~320ms, chuyển alpha tức thì (`delay = 0ms`, `alpha k = 950`) + VPerf 550ms |
| **Mở ứng dụng — Tiêu chuẩn** | `0.93 – 0.95` | `420 – 460` | Bung nhanh dứt khoát (`delay = 0ms`) khi tắt *Mở app êm* |
| **Đóng ứng dụng (Close)** | `0.90 – 0.93` | `350 – 425` | Thu về icon êm ái, kết thúc dứt khoát (`~260–340ms`) |
| **Chuyển app nhanh (Quick Switch)** | `>= 0.93` | `>= 460` | Không khựng khi vuốt ngang qua lại liên tục |
| **Độ mờ Alpha** | `1.00` (khóa cứng) | `520 – 950` | Không overshoot ngoài `[0, 1]` |
| **Hình nền & Màn hình chính** | `0.96 – 0.98` | `285 – 350` | Zoom nền nhẹ `1.05x`, thu phóng Home `94%` |

---

## ⚙️ Hướng dẫn cài đặt

> [!IMPORTANT]
> Yêu cầu máy **vivo / iQOO chạy OriginOS 6** (Android 14–16) đã root và cài **LSPosed hỗ trợ libxposed API 101/102** (Zygisk / ZygiskSU).

1. Tải tệp **`SmoothOrigin-v2.2.0.apk`** tại trang [**Releases**](https://github.com/huyzxr/SmoothOrigin/releases/latest) và cài đặt như ứng dụng bình thường.
2. Mở **LSPosed Manager** → chọn mục **Mô-đun** → bật **SmoothOrigin**.
3. Trong danh sách phạm vi (Scope), tích chọn **Trình khởi chạy hệ thống** (`com.bbk.launcher2`).
4. Buộc dừng `com.bbk.launcher2` (hoặc khởi động lại máy).
5. Mở ứng dụng **SmoothOrigin** để kiểm tra trạng thái `● LSPosed đang hoạt động` và tinh chỉnh theo sở thích:
   - **Tốc độ chuyển động:** `0.50x – 1.80x`
   - **Độ êm lò xo:** từ Đằm chắc đến Mềm nhẹ
   - **Thu phóng hình nền:** `1.00x – 1.15x`
   - **Hiệu ứng mờ khi chuyển app:** *Nhẹ & mượt* / *Tắt mờ hoàn toàn* / *Mặc định hệ thống*
   - **Chuyển app nhanh không khựng (Fast-Settle):** Khuyên luôn bật

---

## 🛠️ Tự biên dịch từ mã nguồn (Build from Source)

Dự án không phụ thuộc Gradle nặng nề — biên dịch trực tiếp bằng `aapt2`, `javac` (Java 17), `d8` và `apksigner` trong chưa đầy 5 giây (tự động tải `libxposed:api/service/interface:102.0.0` từ Maven Central):

```bash
git clone https://github.com/huyzxr/SmoothOrigin.git
cd SmoothOrigin
bash build.sh
```

File đầu ra đã ký v3 và căn chỉnh 4-byte (`resources.arsc` chuẩn Android 11–16) sẽ nằm tại `SmoothOrigin-v2.2.0.apk`.

---

## 👤 Tác giả & Giấy phép

<table>
  <tr>
    <td align="center" width="110">
      <a href="https://github.com/huyzxr">
        <img src="https://github.com/huyzxr.png?size=160" width="84" height="84" alt="Avatar @huyzxr" />
      </a>
    </td>
    <td>
      <strong>Tác giả:</strong> <a href="https://github.com/huyzxr"><strong>@huyzxr</strong></a> <em>(avatar đồng bộ trực tiếp từ GitHub)</em><br/>
      <strong>Mã nguồn mở:</strong> <a href="https://github.com/huyzxr/SmoothOrigin">github.com/huyzxr/SmoothOrigin</a><br/>
      <strong>Giấy phép:</strong> <a href="LICENSE">MIT License</a> © 2026
    </td>
  </tr>
</table>
