<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin Banner" width="100%" />

<br/>

[![Version](https://img.shields.io/badge/Version-1.2.0-0EA5E9?style=for-the-badge&logo=android&logoColor=white)](https://github.com/huyzxr/SmoothOrigin/releases/latest)
[![Target](https://img.shields.io/badge/OriginOS%206-Android%2014--16-10B981?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![Framework](https://img.shields.io/badge/LSPosed-API%2082%2B-6366F1?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![Languages](https://img.shields.io/badge/Languages-VI%20%7C%20EN%20%7C%20%E4%B8%AD%E6%96%87%20%7C%20RU-F59E0B?style=for-the-badge)](https://github.com/huyzxr/SmoothOrigin)
[![License](https://img.shields.io/badge/License-MIT-64748B?style=for-the-badge)](LICENSE)

<h3>Tối ưu hóa vật lý đóng, mở & chuyển đổi ứng dụng mượt mà 120Hz, chống khựng cho OriginOS 6</h3>

[**📥 Tải bản phát hành mới nhất (APK)**](https://github.com/huyzxr/SmoothOrigin/releases/latest) · [**✨ Tính năng**](#-tính-năng-nổi-bật) · [**⚙️ Cài đặt**](#-hướng-dẫn-cài-đặt) · [**🏗️ Kiến trúc**](#️-kiến-trúc-kỹ-thuật)

</div>

---

## ✨ Tính năng nổi bật

**SmoothOrigin** là module LSPosed siêu nhẹ (~33 KB, không quảng cáo, không chạy nền) can thiệp trực tiếp vào động cơ lò xo SurfaceFlinger 120Hz của `com.bbk.launcher2` trên **OriginOS 6** (vivo / iQOO), giúp mọi thao tác đóng mở và chuyển app nhanh trở nên trơn tru, liền mạch và phản hồi tức thì.

| Tính năng | Mô tả chi tiết |
| :--- | :--- |
| **⚡ Lò xo 120Hz cận tới hạn** | Tinh chỉnh damping (`0.90–0.95`) và stiffness (`360–460`) giúp cửa sổ app lướt mượt không rung lắc, không overshoot |
| **🚀 Fast-Settle chống khựng** | Cắt gọn đuôi trễ vô hình dưới 1px (`minVisibleChange`), loại bỏ hoàn toàn cảm giác khựng khi mở App A → vuốt Home → mở App B liên tục |
| **🔄 Đồng bộ Quick Switch & Đa nhiệm** | Tối ưu đồng thời cả SurfaceFlinger native (`_V_NRTransition`) lẫn Java `RectFSpringAnim` và `AnimationArgProvider` |
| **🛡️ Vá lỗi kẹt 2000ms & Alpha** | Chặn lỗi treo watchdog `dyBlur` 2000ms và khóa damping `alpha >= 1.00` ngăn spam lỗi `invalid alpha` |
| **🎛️ Tinh chỉnh tức thì (Live Reload)** | Thay đổi tốc độ, độ êm lò xo, thu phóng hình nền, độ mờ cửa sổ và áp dụng ngay không cần khởi động lại Launcher |
| **🌍 Đa ngôn ngữ & Sáng/Tối** | Giao diện tối giản gọn nhẹ, hỗ trợ **Tiếng Việt · English · 中文 · Русский**, chuyển **Sáng / Tối / Hệ thống** tức thì và đồng bộ avatar GitHub thời gian thực |
| **🪶 Siêu nhẹ · Zero Disk I/O** | Không đọc ổ đĩa trên luồng vẽ 120Hz — toàn bộ cấu hình nằm sẵn trên RAM và cập nhật qua Broadcast |

---

## 🏗️ Kiến trúc kỹ thuật

```mermaid
flowchart LR
    UI["SmoothOrigin App<br/>(Live Settings UI)"] -->|ACTION_RELOAD Broadcast| RAM["SmoothOriginConfig<br/>(In-Memory · Zero Disk I/O)"]
    RAM --> H1["Hook 1 · l.a<br/>AnimParamProvider"]
    RAM --> H2["Hook 2 · SF Native<br/>WindowTransition / LauncherAppTransition2 / n.l"]
    RAM --> H3["Hook 3 · RectFSpringAnim.D0<br/>QuickSwitch / Recents / Interrupt"]
    RAM --> H4["Hook 4 · AnimationArgProvider<br/>Gesture Fling & Alpha Curve"]
    RAM --> H5["Hook 5 · k.a.h & t0.f.a<br/>DragLayer Home Scale"]
    H1 & H2 & H3 & H4 & H5 --> SF["OriginOS 6 SurfaceFlinger<br/>Silky 120Hz Output"]
```

### Thông số vật lý mặc định (120Hz Smooth Profile)

| Thành phần | Damping Ratio (`d`) | Stiffness (`k`) | Ghi chú |
| :--- | :---: | :---: | :--- |
| **Mở ứng dụng (Open)** | `0.93 – 0.95` | `420 – 460` | Trơn mượt, phản hồi chạm tức thì (`delay = 0ms`) |
| **Đóng ứng dụng (Close)** | `0.90 – 0.93` | `345 – 420` | Thu về icon êm ái, kết thúc dứt khoát (`~260–340ms`) |
| **Chuyển app nhanh (Quick Switch)** | `>= 0.93` | `>= 460` | Không khựng khi vuốt ngang qua lại liên tục |
| **Độ mờ Alpha** | `1.00` (khóa cứng) | `520 – 950` | Không overshoot ngoài `[0, 1]` |
| **Hình nền & Màn hình chính** | `0.96 – 0.98` | `295 – 350` | Zoom nền nhẹ `1.05x`, thu phóng Home `94%` |

---

## ⚙️ Hướng dẫn cài đặt

> [!IMPORTANT]
> Yêu cầu máy **vivo / iQOO chạy OriginOS 6** (Android 14–16) đã root và cài **LSPosed** (Zygisk / ZygiskSU).

1. Tải tệp **`SmoothOrigin-v1.2.0.apk`** tại trang [**Releases**](https://github.com/huyzxr/SmoothOrigin/releases/latest) và cài đặt như ứng dụng bình thường.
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

Dự án không phụ thuộc Gradle nặng nề — biên dịch trực tiếp bằng `aapt2`, `javac`, `d8` và `apksigner` trong chưa đầy 5 giây:

```bash
git clone https://github.com/huyzxr/SmoothOrigin.git
cd SmoothOrigin
# Đặt xposed-api-82.jar vào thư mục lib/
mkdir -p lib
# Chạy script build
bash build.sh
```

File đầu ra đã ký v3 và căn chỉnh 4-byte (`resources.arsc` chuẩn Android 11–16) sẽ nằm tại `SmoothOrigin-v1.2.0.apk`.

---

## 📄 Giấy phép

Phát hành theo giấy phép [**MIT License**](LICENSE) © 2026 [huyzxr](https://github.com/huyzxr).
