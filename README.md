<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**Đóng mở app mượt trên OriginOS 6, giữ nguyên hiệu ứng gốc**

🌐 **Tiếng Việt** · [English](README.en.md) · [简体中文](README.zh.md) · [Русский](README.ru.md)

</div>

SmoothOrigin là mô-đun LSPosed (libxposed API 102) cho vivo / iQOO chạy OriginOS 6. Mô-đun giữ hình dáng, độ nảy và độ mờ gốc của hiệu ứng, chỉ bỏ những chỗ khiến hệ thống vẽ không kịp.

> **Chỉ dành cho OriginOS 6 (Android 16).** Mới chạy thử trên iQOO Z9 Turbo (V2352A). Chưa thử trên OriginOS 5 và 7.

> **Bắt buộc có [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) để mượt nhất.** Mô-đun root này dừng dịch vụ nhiệt của vivo, thứ hạ xung khi máy nóng. Máy có thể nóng và tốn pin hơn. Thiếu nó, app hiện nút tải, các phần của SmoothOrigin vẫn chạy.

## Vì sao bị khựng

Các số dưới đây đo trên iQOO Z9 Turbo (V2352A), OriginOS 6, trong một bản ghi 46,5 giây mở và đóng 6 app liên tục, khi chưa có mô-đun. Máy này đã tắt dịch vụ tăng tốc của vivo bằng một mô-đun bỏ giới hạn nhiệt.

- **Ghép hình trên nhân CPU nhỏ.** Hai luồng của SurfaceFlinger ghép mọi khung hình. Màn hình 144 Hz cần một khung mỗi 6,9 ms; trên nhân nhỏ, khung cần GPU không kịp:

  | Thời gian ghép một khung (trung vị) | Cả hai luồng trên nhân nhỏ | Cả hai luồng trên nhân lớn |
  | :-- | --: | --: |
  | Khung cần GPU ghép | 12,0 ms | 4,7 ms |
  | Khung không cần GPU | 5,2 ms | 1,9 ms |

- **Dịch vụ hiển thị cũng vậy.** SurfaceFlinger phải chờ nó ở mỗi khung: 2,6 ms trên nhân nhỏ, 1,3 ms trên nhân lớn.
- **Đóng app không được ưu tiên.** Khi mở app, OriginOS cho luồng vẽ của màn hình chính chạy trước các luồng khác. Khi đóng app, nó nhờ dịch vụ tăng tốc. Dịch vụ tắt thì luồng vẽ phải xếp hàng: trung bình 85 trong 535 ms, tệ nhất 255 trong 884 ms.
- **Chờ một dịch vụ đã tắt.** Mỗi yêu cầu tăng tốc vẫn đi tìm dịch vụ đó, hơn 2000 lần trong bản ghi, chiếm khoảng một nửa thời gian của bước khởi chạy app trong hệ thống.
- **Thống kê ngầm của Android.** Hệ thống bấm giờ mọi tin nhắn nội bộ và các luồng phải chờ chung một khóa, hơn 1200 lần.
- **Chỉnh sáng ngầm.** Sau mỗi lần chuyển giữa màn hình chính và app, OriginOS chỉnh sáng từng nấc nhỏ trong khoảng 10 giây và đánh thức phần hiển thị ở mọi khung, dù phần lớn các khung không đổi gì.

## Cách hoạt động

Mô-đun chỉ chạy trong `system_server`, không can thiệp vào màn hình chính (`com.bbk.launcher2`), nên không đụng tới các mô-đun đổi hiệu ứng ở đó. Mỗi phần chạy riêng: máy thiếu một phần thì các phần còn lại vẫn chạy, và app ghi rõ từng phần.

| Phần | Cách làm |
| :-- | :-- |
| Ghép hình trên nhân CPU lớn | Hàm `JniUtils.setThreadAffinity` có sẵn của vivo. OriginOS cũng dùng, nhưng chỉ khi chia đôi màn hình |
| Xuất hình trên nhân CPU lớn | Công tắc `/sys/rsc/rsc_boost` có sẵn trong nhân của vivo |
| Ưu tiên hiệu ứng mở, đóng app | Hàm `RTUtils.setThreadRT` với đúng các giá trị OriginOS dùng khi mở app, từ lúc chạm tới hết hiệu ứng |
| Không chờ dịch vụ đã tắt | Yêu cầu trả lời ngay, như ở các app không được dùng dịch vụ |
| Bỏ thống kê ngầm của Android | Gỡ `LooperStats`. Thống kê pin theo app không bị ảnh hưởng |
| Chỉnh sáng ngầm nhẹ hơn | Ngủ tới nấc tiếp theo. Độ sáng cuối và số nấc không đổi |
| Vẽ app trên nhân CPU lớn | Cũng hàm `JniUtils.setThreadAffinity`, cho app đang mở và bàn phím. App nặng vốn đã ở nhân lớn nên ít thay đổi |

Phần thứ ba và thứ tư chỉ làm việc khi dịch vụ `vivo-vperf-hal-1-0` đang tắt. Dịch vụ đang chạy thì app ghi "Đang nghỉ, dịch vụ của vivo đã lo".

## Kết quả

Đo trên V2352A bằng bộ đếm có sẵn của Android, lúc dùng bình thường:

| | Chưa có mô-đun | Có mô-đun |
| :-- | --: | --: |
| Khung hình bị lỡ, toàn máy | 7,25% của 358.332 khung | 2,49% của 105.846 khung |
| Khung hình bị trễ, màn hình chính | 14,3% của 14.534 khung | 8,5% của 25.161 khung |
| Thời gian vẽ một khung ở app nhẹ (trung vị) | 15,6 ms | 11,3 ms |

Hai dòng đầu đo với bản 3.2.0. Dòng cuối đo với bản 3.3.0, trong các bản ghi 60 giây. Việc làm trước và sau không giống hẳn nhau, nên các số này chỉ để tham khảo.

## Cài đặt

1. Cài [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) trong trình quản lý root, để công tắc đầu tiên của nó bật.
2. Cài APK.
3. Trong LSPosed, bật **SmoothOrigin** với phạm vi **Khung hệ thống**.
4. Khởi động mềm một lần.
5. Mở SmoothOrigin: ô trạng thái phải hiện **Đang hoạt động**.

Khi GitHub có bản phát hành mới, app hiện thẻ báo bản mới, chạm vào để mở trang tải.

App không có công tắc. Muốn tắt thì tắt mô-đun trong LSPosed rồi khởi động mềm. Riêng phần đưa hình ra màn hình chỉ trở về như cũ sau khi khởi động lại hẳn máy.

## Giới hạn

- Chỉ dành cho OriginOS 6. Máy thiếu hàm nào của vivo thì phần đó hiện "Máy không cho phép", các phần khác vẫn chạy.
- Chip không có nhân CPU nhỏ, như Snapdragon 8 Elite: phần ghép hình và phần vẽ app tự nghỉ, để không dồn việc vào 2 nhân. Chưa thử trên các chip này.
- Một lần, khi đổi app rất nhanh, hàng đợi tin nhắn của hệ thống đầy trong chốc lát và Google Play Services bị văng. Chưa rõ có liên quan tới mô-đun không.
- Chưa đo ảnh hưởng tới pin và nhiệt độ.

## Tự đóng gói

```bash
./build.sh
```

Cần Android SDK (build-tools 36.0.0, platform 28 và 36), `aapt2`, Java 17 trở lên và Python 3.

## Tác giả

[@huyzxr](https://github.com/huyzxr) · [Giấy phép MIT](LICENSE)
