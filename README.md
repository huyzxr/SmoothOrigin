<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**Đóng mở app mượt trên OriginOS 6, giữ nguyên hiệu ứng gốc**

🌐 **Tiếng Việt** · [English](README.en.md) · [简体中文](README.zh.md) · [Русский](README.ru.md)

</div>

SmoothOrigin là mô-đun LSPosed (libxposed API 102) cho vivo / iQOO chạy OriginOS 6. Mô-đun giữ hình dáng, độ nảy và độ mờ gốc của hiệu ứng, chỉ bỏ những chỗ khiến hệ thống vẽ không kịp. Nó cũng giúp phím âm lượng đáp lại sớm hơn.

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

Sáu nguyên nhân sau lộ ra trong các bản ghi sau đó, dài 60 đến 90 giây, khi các phần đầu đã chạy:

- **Chỉnh sáng ngầm.** Để đỡ tốn pin, OriginOS hạ sáng một chút trong app và nâng lại ở màn hình chính. Khi từ ngoài nắng vào chỗ tối, màn hình cũng tối dần như vậy. Mỗi lần như vậy là 1200 đến khoảng 1700 nấc rất nhỏ trong 10 giây trở lên, mỗi khung hình một nấc, tốn gần một nhân CPU.
- **Trả lời trên nhân nhỏ.** Khi mở và đóng app, màn hình chính phải hỏi hệ thống liên tục và đứng yên chờ, tổng cộng 55 ms cho mỗi lần đóng app. Khoảng một nửa số câu trả lời nằm ở nhân nhỏ, lâu gần gấp đôi.
- **Chạm đi vòng.** Khi một app trợ năng được phép tự chạm thay bạn, mọi lần chạm phải đi qua luồng chính của hệ thống. Có bản ghi cứ 30 lần chạm thì 1 lần tới trễ hơn 4 ms, tệ nhất 29,5 ms.
- **Tính lại vị trí cửa sổ.** Khi một app trợ năng được phép đọc màn hình, hệ thống tính lại vị trí mọi cửa sổ khoảng 100 lần mỗi giây lúc có chuyển động và khóa phần quản lý cửa sổ mỗi lần. App đó hầu như chỉ được báo khi cửa sổ đã đứng yên.
- **Dòng gỡ lỗi.** Phần vivo thêm vào Android ghi gần 1500 dòng nhật ký mỗi giây khi màn hình chính chuyển động, kể cả ở luồng đang vẽ.
- **Dò lại quyền âm thanh khi đóng app.** Mỗi lần bạn vuốt đóng một app, Android kiểm tra lại quyền thu âm và âm thanh của mọi app trong máy, dù không quyền nào đổi. Khi đóng hơn 20 app liên tục, việc này chạy 50 lần trong 18 giây, giành CPU ngay lúc hiệu ứng đang chạy.

Phím âm lượng đáp lại chậm là chuyện khác: mỗi lần nhấn, Android cố ý chờ 150 ms xem có nhấn thêm phím nguồn để chụp màn hình không, rồi mới đổi âm lượng và hiện thanh. Các luồng đưa thanh lên màn hình cũng chỉ được ưu tiên khi thanh đã hiện.

## Cách hoạt động

Mô-đun chỉ chạy trong `system_server`, không can thiệp vào màn hình chính (`com.bbk.launcher2`), nên không đụng tới các mô-đun đổi hiệu ứng ở đó. Mỗi phần chạy riêng: máy thiếu một phần thì các phần còn lại vẫn chạy, và app ghi rõ từng phần.

| Phần | Cách làm |
| :-- | :-- |
| Ghép hình trên nhân CPU lớn | Hàm `JniUtils.setThreadAffinity` có sẵn của vivo. OriginOS cũng dùng, nhưng chỉ khi chia đôi màn hình |
| Xuất hình trên nhân CPU lớn | Công tắc `/sys/rsc/rsc_boost` có sẵn trong nhân của vivo |
| Ưu tiên hiệu ứng mở, đóng app | Hàm `RTUtils.setThreadRT` với đúng các giá trị OriginOS dùng khi mở app, từ lúc chạm tới hết hiệu ứng. Các luồng quản lý cửa sổ mà nó phải chờ cũng được ưu tiên |
| Hệ thống trả lời trên nhân lớn | Cũng công tắc `/sys/rsc/rsc_boost`, cho các luồng trả lời của hệ thống. Chỉ có tác dụng khi bên hỏi đang được ưu tiên, như màn hình chính lúc vẽ hiệu ứng |
| Không chờ dịch vụ đã tắt | Yêu cầu trả lời ngay, như ở các app không được dùng dịch vụ. Tin báo app tạm dừng hay chạy tiếp cũng không gửi cho nó nữa |
| Bỏ thống kê ngầm của Android | Gỡ `LooperStats`. Thống kê pin theo app không bị ảnh hưởng |
| Chỉnh sáng ngầm nhẹ hơn | Gộp các nấc trong tối đa 0,1 giây thành một, cả khi giảm sáng tiết kiệm pin lẫn khi từ chỗ sáng vào chỗ tối. Thời gian và độ sáng cuối không đổi. Thanh chỉnh sáng và lúc tăng sáng vẫn như cũ |
| Vẽ app trên nhân CPU lớn | Cũng hàm `JniUtils.setThreadAffinity`, cho app đang mở và bàn phím. App nặng vốn đã ở nhân lớn nên ít thay đổi. Màn hình chính được giữ ở đó cả khi nằm sau app |
| Chạm đi thẳng tới app | Gỡ bộ lọc cảm ứng mà `AccessibilityManagerService` đặt khi một app trợ năng được phép tự chạm. Bộ lọc trở lại khi app đó chạm và ở thêm 10 giây. TalkBack và phóng to màn hình vẫn như cũ |
| Bớt tính vị trí cửa sổ | Cho `AccessibilityWindowsPopulator` nghỉ 0,1 giây giữa các lần tính khi cửa sổ đang di chuyển. Ai chủ động hỏi thì vẫn có ngay vị trí mới nhất. Không nghỉ khi đang phóng to màn hình |
| Bỏ dòng gỡ lỗi của vivo | Bật `persist.log.vlog.filter`, bộ lọc có sẵn trong thư viện nhật ký của OriginOS, đặt `log.tag.HWUI` thành `I` và `log.tag.HWComposer` thành `W`. Lỗi của app và của Android vẫn được ghi |
| Phím âm lượng đáp lại sớm hơn | Rút ngắn khoảng chờ trong `KeyCombinationManager`: phím tăng không chờ, phím giảm chờ 50 ms. Từ lúc nhấn, các luồng đưa thanh âm lượng lên màn hình được ưu tiên bằng chính hàm mà OriginOS dùng khi thanh đã hiện |
| Đóng app đỡ tốn CPU | Bọc bộ theo dõi `AudioService.mCacheWatcher` để các thay đổi khác cách nhau ít nhất 5 giây mới dò lại quyền âm thanh. Khi bạn đổi quyền hoặc cài app mới, Android vẫn cập nhật ngay |

Phần thứ ba và thứ năm chỉ làm việc khi dịch vụ `vivo-vperf-hal-1-0` đang tắt. Dịch vụ đang chạy thì app ghi "Đang nghỉ, dịch vụ của vivo đã lo". Phần thứ chín và thứ mười chỉ làm việc khi có app trợ năng cần đến. Không có thì app ghi "Đang nghỉ, tự bật khi có app trợ năng cần đến".

Khi mở app từ đầu có một đoạn intro khoảng 4 giây: icon tự vẽ ra rồi thu lại thành ô trạng thái. Chạm màn hình để bỏ qua.

## Kết quả

Đo trên V2352A bằng bộ đếm có sẵn của Android, lúc dùng bình thường:

| | Chưa có mô-đun | Có mô-đun |
| :-- | --: | --: |
| Khung hình bị lỡ, toàn máy | 7,25% của 358.332 khung | 2,49% của 105.846 khung |
| Khung hình bị trễ, màn hình chính | 14,3% của 14.534 khung | 8,5% của 25.161 khung |
| Thời gian vẽ một khung ở app nhẹ (trung vị) | 15,6 ms | 11,3 ms |

Hai dòng đầu đo với bản 3.2.0. Dòng cuối đo với bản 3.3.0, trong các bản ghi 60 giây. Việc làm trước và sau không giống hẳn nhau, nên các số này chỉ để tham khảo.

Từ bản 3.5.1 lên 3.6.1, thời gian từ lúc vuốt đóng app tới khung hình đầu tiên giảm từ 41 xuống 33 ms (trung vị của 5 và 15 lần đóng app). Chưa đo đủ với các bản sau đó.

Từ lúc nhấn phím tăng âm lượng tới khi thanh bắt đầu hiện mất trung bình 276 ms với bản 3.6.3 (5 lần nhấn) và 92 ms với bản 3.6.4 (8 lần nhấn). Với phím giảm là 250 và 145 ms (mỗi bản 2 lần nhấn). Lúc đo bản 3.6.4, máy rảnh hơn, nên một phần chênh lệch có thể nhờ vậy.

Ở bản 3.6.5, hai thay đổi mới đã qua bài thử: hạ sáng từ 700 xuống 602 nit giảm từ 1728 xuống 125 nấc, và đóng 22 app giảm từ 73 xuống 5 lần dò quyền. Mức cải thiện khung hình thực tế trên máy của bản 3.6.5 chưa được đo.

## Cài đặt

1. Cài [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) trong trình quản lý root, để công tắc đầu tiên của nó bật.
2. Cài APK.
3. Trong LSPosed, bật **SmoothOrigin** với phạm vi **Khung hệ thống**.
4. Khởi động mềm một lần.
5. Mở SmoothOrigin: ô trạng thái phải hiện **Đang hoạt động**.

Khi GitHub có bản phát hành mới, app hiện thẻ báo bản mới, chạm vào để mở trang tải.

App không có công tắc. Muốn tắt thì tắt mô-đun trong LSPosed rồi khởi động mềm. Riêng phần đưa hình ra màn hình chỉ trở về như cũ sau khi khởi động lại hẳn máy. Bộ lọc nhật ký của vivo vẫn bật, không gây hại. Muốn ghi lại như cũ thì chạy `setprop persist.log.vlog.filter 0` bằng quyền root.

## Giới hạn

- Chỉ dành cho OriginOS 6. Máy thiếu hàm nào của vivo thì phần đó hiện "Máy không cho phép", các phần khác vẫn chạy.
- Chip không có nhân CPU nhỏ, như Snapdragon 8 Elite: phần ghép hình và phần vẽ app tự nghỉ, để không dồn việc vào 2 nhân. Chưa thử trên các chip này.
- App trợ năng biết có cửa sổ mới trễ hơn tối đa khoảng 0,1 giây. Lần chạm đầu của app tự động chạm, sau một lúc nghỉ, cũng có thể trễ một chút.
- Khi chụp màn hình, nếu nhấn phím giảm âm lượng trước và phím nguồn sau đó hơn 50 ms thì ảnh vẫn được chụp, nhưng âm lượng giảm một nấc và thanh âm lượng có thể dính vào ảnh. Nhấn phím nguồn cùng phím tăng cũng có thể làm âm lượng tăng một nấc.
- Một lần, khi đổi app rất nhanh, hàng đợi tin nhắn của hệ thống đầy trong chốc lát và Google Play Services bị văng. Chưa rõ có liên quan tới mô-đun không.
- Chưa đo ảnh hưởng tới pin và nhiệt độ.

## Tự đóng gói

```bash
./build.sh
```

Cần Android SDK (build-tools 36.0.0, platform 28 và 36), `aapt2`, Java 17 trở lên và Python 3.

## Tác giả

[@huyzxr](https://github.com/huyzxr) · [Giấy phép MIT](LICENSE)
