<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**Đóng mở app mượt trên OriginOS 6, giữ nguyên hiệu ứng gốc**

</div>

SmoothOrigin là mô-đun LSPosed (libxposed API 102) cho vivo / iQOO. Mô-đun giữ hình dáng và độ nảy gốc của hiệu ứng, chỉ giúp hệ thống vẽ kịp từng khung hình.

## Vì sao bị khựng

Hai luồng của SurfaceFlinger ghép mọi khung hình: luồng chính và `RenderEngine`. Bộ lập lịch hay để chúng trên nhân CPU nhỏ, nơi một khung không kịp xong trước lần quét tiếp theo của màn hình 144 Hz (6,9 ms).

Đo trên iQOO Z9 Turbo (V2352A), OriginOS 6, lúc mở và đóng 6 app liên tục:

| Thời gian ghép một khung (trung vị) | Cả hai luồng trên nhân nhỏ | Cả hai luồng trên nhân lớn |
| :-- | --: | --: |
| Khung cần GPU ghép | 12,0 ms | 4,7 ms |
| Khung không cần GPU | 5,2 ms | 1,9 ms |

Đây là các khung trong cùng một bản ghi của hệ thống gốc, chia theo nhân mà hai luồng tình cờ nằm trên đó, không phải phép so sánh bật/tắt mô-đun.

## Cách hoạt động

**Trong hệ thống (`system_server`)**

- Giữ hai luồng đó trên các nhân lớn (3–7) bằng hàm `JniUtils.setThreadAffinity` có sẵn của vivo. OriginOS cũng gọi đúng hàm này, nhưng chỉ khi chia đôi màn hình.
- Làm tương tự với dịch vụ hiển thị (composer), vì SurfaceFlinger phải chờ nó ở mỗi khung. Trong cùng bản ghi, phần việc của nó mất 2,6 ms trên nhân nhỏ và 1,3 ms trên nhân lớn (trung vị). Nếu máy không cho phép, phần còn lại vẫn chạy và app sẽ ghi rõ.

**Trong màn hình chính (`com.bbk.launcher2`)**

- Cho cửa sổ vừa đóng nhả lớp hình sớm hơn, khi chỉ còn lệch 1,5–2,2 px.
- Bỏ lượt làm mờ từ 0 đến 0, vốn không hiện gì nhưng vẫn tốn GPU.
- Vuốt vào đa nhiệm chỉ chờ 1 khung thay vì 3 trước khi nhả cửa sổ cũ.

Độ nảy, độ mờ và tần số quét do OriginOS tự quyết định.

## Cài đặt

1. Cài APK.
2. Trong LSPosed, bật **SmoothOrigin** với phạm vi **Khung hệ thống** và **màn hình chính**.
3. Khởi động mềm một lần.
4. Mở SmoothOrigin: ô trạng thái phải hiện **Đang hoạt động**.

App không có công tắc. Muốn tắt thì tắt mô-đun trong LSPosed rồi khởi động mềm.

## Giới hạn

- Viết cho V2352A. Máy thiếu các hàm của vivo sẽ hiện "Máy này chưa dùng được".
- Chưa đo so sánh bật/tắt, chưa đo ảnh hưởng tới pin và nhiệt độ.

## Tự đóng gói

```bash
./build.sh
```

Cần Android SDK (build-tools 36.0.0, platform 28 và 36), `aapt2`, Java 17 trở lên và Python 3.

## Tác giả

[@huyzxr](https://github.com/huyzxr) · [Giấy phép MIT](LICENSE)
