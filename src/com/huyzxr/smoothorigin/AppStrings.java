package com.huyzxr.smoothorigin;

import java.util.List;
import java.util.Locale;

/** Texts of the app in Vietnamese, English, Chinese and Russian. */
final class AppStrings {
    private static final int SYSTEM = 0;
    private static final int VI = 1;
    private static final int EN = 2;
    private static final int ZH = 3;
    private static final int RU = 4;

    /** What the module improves: its name, why that makes the phone smoother, a measured value and what it stands for. */
    record Improvement(String name, String why, String value, String meaning) {
    }

    final Locale locale;
    /** In the order the system part reports them. */
    List<Improvement> improvements;

    String subtitle;

    String checking;
    String on;
    String partly;
    String running;
    String runningAndResting;
    String notNeeded;
    String resting;
    String idle;
    String notPossible;
    String noModule;
    String noModuleText;
    String noScope;
    String noScopeText;
    String noScopeButton;
    String noKiller;
    String noKillerText;
    String noKillerButton;
    String restart;
    String restartText;
    String unsupported;
    String unsupportedText;

    String update;
    String updateText;

    String why;
    String whyText;
    String frameTime;
    String comma = ", ";
    String measured;

    String sources;
    String author;
    String sourceCode;
    String thermalKiller;
    String originGenie;
    String version;

    String settings;
    String theme;
    String language;
    String system;
    String light;
    String dark;
    String launcherButton;
    String launcherDone;
    String launcherByHand;

    private AppStrings(String language) {
        locale = Locale.forLanguageTag(language);
    }

    static AppStrings of(int choice) {
        return switch (choice == SYSTEM ? systemLanguage() : choice) {
            case VI -> vi();
            case ZH -> zh();
            case RU -> ru();
            default -> en();
        };
    }

    private static int systemLanguage() {
        return switch (Locale.getDefault().getLanguage()) {
            case "vi" -> VI;
            case "zh" -> ZH;
            case "ru" -> RU;
            default -> EN;
        };
    }

    private static AppStrings vi() {
        AppStrings s = new AppStrings("vi");
        s.subtitle = "Mượt hơn, giữ hiệu ứng gốc";
        s.checking = "Đang kiểm tra…";
        s.on = "Đang hoạt động";
        s.partly = "Hoạt động một phần";
        s.running = "%d phần đang chạy";
        s.runningAndResting = "%d phần đang chạy, %d phần đang nghỉ";
        s.notNeeded = "Không cần trên máy này";
        s.resting = "Đang nghỉ, dịch vụ của vivo đã lo";
        s.idle = "Đang nghỉ, tự bật khi có app trợ năng cần đến";
        s.notPossible = "Máy không cho phép";
        s.noModule = "Chưa bật trong LSPosed";
        s.noModuleText = "Mở LSPosed, bật SmoothOrigin cho Khung hệ thống, rồi khởi động mềm.";
        s.noScope = "Thiếu phạm vi";
        s.noScopeText = "Mô-đun chỉ cần Khung hệ thống.";
        s.noScopeButton = "Thêm phạm vi";
        s.noKiller = "Cần cài Thermal Killer";
        s.noKillerText = "Bắt buộc để máy mượt nhất. Mô-đun root này dừng dịch vụ nhiệt của vivo, thứ hạ xung khi máy nóng. "
                + "Máy có thể nóng và tốn pin hơn. Đã cài rồi thì bật công tắc đầu tiên của nó.";
        s.noKillerButton = "Tải Thermal Killer";
        s.restart = "Cần khởi động mềm";
        s.restartText = "Mô-đun bắt đầu chạy sau khi hệ thống khởi động lại một lần.";
        s.unsupported = "Máy này chưa dùng được";
        s.unsupportedText = "Mô-đun chỉ dành cho OriginOS 6.";
        s.update = "Có bản mới %s";
        s.updateText = "Chạm để mở trang tải";
        s.why = "Vì sao mượt hơn";
        s.whyText = "Máy chỉ có chừng này thời gian cho mỗi khung hình: %s. Trễ hơn là bạn thấy khựng. Mô-đun "
                + "chạy ở mọi mức Hz. Chạm từng mục để xem vì sao nó giúp mượt hơn.";
        s.frameTime = "%1$d Hz là %2$.1f ms";
        s.measured = "Số đo trên iQOO Z9 Turbo (V2352A), OriginOS 6.";
        s.improvements = List.of(
                new Improvement("Ghép hình trên nhân CPU lớn",
                        "Mọi thứ trên màn hình được ghép lại thành từng khung hình. Hệ thống hay giao việc này cho nhân "
                                + "CPU nhỏ, chậm hơn, nên khung nặng bị trễ và hình khựng. Mô-đun giữ việc ghép trên nhân "
                                + "lớn, nên khung xong kịp giờ.",
                        "12,0 → 4,7 ms", "để ghép một khung nặng"),
                new Improvement("Xuất hình trên nhân CPU lớn",
                        "Ghép xong, khung hình còn phải qua dịch vụ hiển thị rồi mới hiện lên, và khung nào cũng phải "
                                + "chờ nó. Mô-đun giữ dịch vụ này trên nhân lớn, nên mỗi khung chờ ít hơn.",
                        "2,6 → 1,3 ms", "phải chờ ở mỗi khung"),
                new Improvement("Ưu tiên hiệu ứng mở, đóng app",
                        "Hiệu ứng mở và đóng app do màn hình chính vẽ. Lúc đóng app, nó phải xếp hàng sau việc khác của "
                                + "máy nên hiệu ứng khựng. Mô-đun cho nó chạy trước, cùng với phần quản lý cửa sổ mà nó "
                                + "phải chờ, từ lúc bạn chạm tới khi hiệu ứng xong.",
                        "85 ms", "phải xếp hàng mỗi lần đóng app, khi chưa có mô-đun"),
                new Improvement("Hệ thống trả lời trên nhân lớn",
                        "Khi mở và đóng app, màn hình chính phải hỏi hệ thống liên tục và đứng yên chờ từng câu trả lời. "
                                + "Hệ thống hay làm việc này trên nhân nhỏ, lâu gần gấp đôi, nên hiệu ứng khựng ngay lúc "
                                + "bắt đầu. Mô-đun giữ việc trả lời trên nhân lớn. Việc nền không bị ảnh hưởng.",
                        "55 ms", "chờ trả lời mỗi lần đóng app, khi chưa có phần này"),
                new Improvement("Không chờ dịch vụ đã tắt",
                        "Khi dịch vụ tăng tốc của vivo bị tắt, OriginOS vẫn đi tìm nó liên tục, ngay giữa lúc mở và đóng "
                                + "app. Mô-đun báo ngay là không có, nên hệ thống không mất thời gian chờ.",
                        "hơn 2000 lần", "đi tìm trong 46 giây, khi chưa có mô-đun"),
                new Improvement("Bỏ thống kê ngầm của Android",
                        "Android bấm giờ từng tin nhắn nội bộ của hệ thống để người lập trình xem. Mỗi lần ghi, các việc "
                                + "trong hệ thống phải chờ nhau. Mô-đun tắt phần ghi này, nên chúng không còn cản nhau. "
                                + "Thống kê pin vẫn như cũ.",
                        "hơn 1200 lần", "phải chờ nhau trong 46 giây, khi chưa có mô-đun"),
                new Improvement("Chỉnh sáng ngầm nhẹ hơn",
                        "Để đỡ tốn pin, OriginOS hạ sáng một chút khi bạn vào app và nâng lại ở màn hình chính. Khi bạn "
                                + "từ ngoài nắng vào chỗ tối, màn hình cũng tối dần như vậy. Mỗi lần nó chỉnh từng nấc "
                                + "rất nhỏ ở mọi khung hình trong hơn 10 giây, tốn gần một nhân CPU. Mô-đun gộp các nấc "
                                + "lại, mắt vẫn không thấy, nên máy rảnh hơn để vẽ. Thời gian và độ sáng cuối không đổi.",
                        "1200 → 101 nấc", "cho mỗi lần đổi sáng, khi chạy thử"),
                new Improvement("Vẽ app trên nhân CPU lớn",
                        "Khi chỉ có ít thứ để vẽ, hệ thống để việc vẽ cho nhân nhỏ dù nhân lớn đang rảnh. Mô-đun giữ app "
                                + "đang mở và bàn phím trên nhân lớn, nên app nhẹ vẽ xong sớm hơn. App nặng vốn đã ở đó "
                                + "nên ít thay đổi. Màn hình chính cũng ở nhân lớn, nên đáp lại sớm hơn khi bạn vuốt đóng "
                                + "app.",
                        "15,6 → 11,3 ms", "để vẽ một khung ở app nhẹ"),
                new Improvement("Chạm đi thẳng tới app",
                        "Khi một app trợ năng được phép tự chạm thay bạn, Android bắt mọi lần chạm đi vòng qua luồng "
                                + "chính của hệ thống. Luồng đó bận thì cú vuốt tới trễ và hình khựng theo. Mô-đun bỏ "
                                + "đường vòng này, và chỉ trả lại trong lúc app đó đang tự chạm.",
                        "1/30", "số lần chạm tới trễ hơn 4 ms, khi chưa có phần này"),
                new Improvement("Bớt tính vị trí cửa sổ",
                        "Khi một app trợ năng được phép đọc màn hình, Android tính lại vị trí mọi cửa sổ ở từng khung "
                                + "hình và khóa phần quản lý cửa sổ mỗi lần, dù app đó hầu như chỉ được báo khi cửa sổ "
                                + "đã đứng yên. Lúc có chuyển động, mô-đun để cách 0,1 giây giữa các lần tính, nên hệ "
                                + "thống rảnh hơn đúng lúc mở và đóng app. Cửa sổ mới và vị trí cuối vẫn được báo đủ.",
                        "khoảng 100 lần", "tính lại mỗi giây lúc có chuyển động, khi chưa có phần này"),
                new Improvement("Bỏ dòng gỡ lỗi của vivo",
                        "Phần vivo thêm vào Android ghi lại gần như mọi bước nó làm, kể cả ở luồng đang vẽ và trong lúc "
                                + "phần quản lý cửa sổ bắt việc khác phải chờ. Chỉ người lập trình của vivo cần những "
                                + "dòng này. Mô-đun bật bộ lọc có sẵn của OriginOS để bỏ chúng trước khi ghi. Lỗi của "
                                + "app và của Android vẫn được ghi.",
                        "gần 1500 dòng", "mỗi giây khi màn hình chính chuyển động, khi chưa có phần này"),
                new Improvement("Phím âm lượng đáp lại sớm hơn",
                        "Mỗi lần bạn nhấn phím âm lượng, Android cố ý chờ xem bạn có nhấn thêm phím nguồn để chụp màn "
                                + "hình không, rồi mới đổi âm lượng và hiện thanh. Mô-đun bỏ khoảng chờ này ở phím "
                                + "tăng, chỉ giữ 50 ms ở phím giảm, và cho các luồng hiện thanh âm lượng chạy trước "
                                + "ngay từ lúc bạn nhấn. Chụp màn hình bằng hai phím vẫn dùng được.",
                        "150 ms", "chờ phím nguồn ở mỗi lần nhấn, khi chưa có phần này"),
                new Improvement("Đóng app đỡ tốn CPU",
                        "Mỗi lần bạn vuốt đóng một app, Android dò lại quyền thu âm và âm thanh của mọi app trong máy, dù "
                                + "không quyền nào đổi. Đóng nhiều app liền nhau thì việc này lặp đi lặp lại, giành CPU "
                                + "đúng lúc hiệu ứng đang chạy. Mô-đun gộp lại, cách nhau ít nhất 5 giây mới dò một lần. "
                                + "Khi bạn cho phép hay chặn một quyền, Android vẫn cập nhật ngay như cũ.",
                        "50 lần", "dò lại trong 18 giây đóng hơn 20 app, khi chưa có phần này"));
        s.sources = "Nguồn";
        s.author = "Tác giả";
        s.sourceCode = "Mã nguồn của mô-đun này";
        s.thermalKiller = "Mô-đun root bắt buộc: dừng dịch vụ nhiệt của vivo";
        s.originGenie = "Hiệu ứng mở, đóng app kiểu thần đèn. Chạy cùng mô-đun này được. Bản gốc của rDev.";
        s.version = "Phiên bản %s";
        s.settings = "Cài đặt";
        s.theme = "Nền";
        s.language = "Ngôn ngữ";
        s.system = "Hệ thống";
        s.light = "Sáng";
        s.dark = "Tối";
        s.launcherButton = "Khởi động lại màn hình chính";
        s.launcherDone = "Đã khởi động lại màn hình chính";
        s.launcherByHand = "Bấm “Buộc dừng” ở trang vừa mở";
        return s;
    }

    private static AppStrings en() {
        AppStrings s = new AppStrings("en");
        s.subtitle = "Smoother, same stock look";
        s.checking = "Checking…";
        s.on = "Active";
        s.partly = "Partly active";
        s.running = "%d improvements are running";
        s.runningAndResting = "%d improvements are running, %d are resting";
        s.notNeeded = "Not needed on this phone";
        s.resting = "Resting, vivo's service takes care of it";
        s.idle = "Resting, starts by itself when an accessibility app needs it";
        s.notPossible = "Not possible on this phone";
        s.noModule = "Not enabled in LSPosed";
        s.noModuleText = "Open LSPosed, enable SmoothOrigin for System Framework, then do a soft reboot.";
        s.noScope = "Scope is incomplete";
        s.noScopeText = "The module only needs System Framework.";
        s.noScopeButton = "Add scope";
        s.noKiller = "Thermal Killer is required";
        s.noKillerText = "Needed for the smoothest result. This root module stops vivo's thermal services, which lower the clocks of a "
                + "warm phone. The phone may get hotter and use more battery. If it is installed, turn on its first switch.";
        s.noKillerButton = "Get Thermal Killer";
        s.restart = "Soft reboot needed";
        s.restartText = "The module starts after the system has restarted once.";
        s.unsupported = "Not supported on this phone";
        s.unsupportedText = "The module is made for OriginOS 6 only.";
        s.update = "Version %s is available";
        s.updateText = "Tap to open the download page";
        s.why = "Why it is smoother";
        s.whyText = "This is all the time there is for a frame: %s. When a frame is late, you see a stutter. The "
                + "module works at every refresh rate. Tap an item to see why it helps.";
        s.frameTime = "%2$.1f ms at %1$d Hz";
        s.measured = "Measured on iQOO Z9 Turbo (V2352A), OriginOS 6.";
        s.improvements = List.of(
                new Improvement("Composing on the big cores",
                        "Everything on the screen is put together into one frame after another. The system often gives "
                                + "this work to the small, slower CPU cores, so heavy frames come late and the picture "
                                + "stutters. The module keeps it on the big cores, where frames are ready in time.",
                        "12.0 → 4.7 ms", "to compose a heavy frame"),
                new Improvement("Display output on the big cores",
                        "A finished frame still has to go through the display service before you see it, and every frame "
                                + "waits for that. The module keeps the service on the big cores, so each frame waits "
                                + "less.",
                        "2.6 → 1.3 ms", "of waiting in every frame"),
                new Improvement("Open and close effects go first",
                        "The home screen draws the open and close animations. While an app closed, it had to queue behind "
                                + "other work and the animation stuttered. The module lets it go first, together with "
                                + "the window management it waits for, from your touch until the animation is over.",
                        "85 ms", "in the queue for every closed app, without the module"),
                new Improvement("Answers on the big cores",
                        "While an app opens or closes, the home screen keeps asking the system for something and stands "
                                + "still until the answer is there. The system often works on these answers on the small "
                                + "cores, where they take almost twice as long, so the animation stutters right at the "
                                + "start. The module keeps the answers on the big cores. Background work is not affected.",
                        "55 ms", "of waiting for answers for every closed app, without this part"),
                new Improvement("No wait for a stopped service",
                        "When vivo's boost service is switched off, OriginOS still keeps searching for it, right in the "
                                + "middle of opening and closing apps. The module answers at once that it is not there, "
                                + "so the system loses no time.",
                        "over 2000", "searches in 46 seconds, without the module"),
                new Improvement("No background statistics",
                        "Android times every message inside the system for developers. Each time it writes a number down, "
                                + "parts of the system wait for each other. The module switches this off, so they no "
                                + "longer get in each other's way. Battery statistics stay.",
                        "over 1200", "waits in 46 seconds, without the module"),
                new Improvement("Lighter slow dimming",
                        "To save power, OriginOS dims the screen a little inside apps and raises it again on the home "
                                + "screen. When you come in from bright sun, the screen gets darker just as slowly. Each "
                                + "time it takes a tiny step at every frame for 10 seconds or more, which costs almost "
                                + "one CPU core. The module joins the steps, still too small to see, which leaves more "
                                + "room for drawing. The time and the final brightness are the same.",
                        "1200 → 101", "steps for each change, in a test"),
                new Improvement("Apps draw on the big cores",
                        "When there is little to draw, the system leaves it to the small cores although the big ones are "
                                + "idle. The module keeps the open app and the keyboard on the big cores, so light apps "
                                + "finish their frames sooner. Heavy apps were there already and change little. The home "
                                + "screen stays there too, so it answers sooner when you swipe an app closed.",
                        "15.6 → 11.3 ms", "to draw a frame in a light app"),
                new Improvement("Touches go straight to the app",
                        "As soon as an accessibility app may touch the screen for you, Android sends every touch over "
                                + "the main thread of the system first. When that thread is busy, your swipe arrives late "
                                + "and the picture stutters with it. The module takes this detour away, and only brings "
                                + "it back while that app performs a touch.",
                        "1 in 30", "touches came more than 4 ms late, without this part"),
                new Improvement("Less work about windows",
                        "When an accessibility app may read the screen, Android works out the place of every window again "
                                + "for each frame and locks the window manager each time, although that app hears "
                                + "little before the windows stand still. While something moves, the module leaves a "
                                + "tenth of a second in between, so the system has more room just when apps open and "
                                + "close. New windows and final places are still reported.",
                        "about 100", "rounds a second while something moves, without this part"),
                new Improvement("No debug lines from vivo",
                        "vivo's additions to Android write down nearly every step they take, even on the thread that "
                                + "draws and while the window manager keeps others waiting. Only vivo's developers need "
                                + "these lines. The module turns on a filter that OriginOS already has, so they are "
                                + "dropped before they are written. Errors from apps and from Android are still logged.",
                        "almost 1500", "lines a second while the home screen moves, without this part"),
                new Improvement("Volume keys answer sooner",
                        "At every press of a volume key, Android waits on purpose, in case the power key follows for a "
                                + "screenshot. Only then does the volume change and its bar appear. The module takes this "
                                + "wait away for volume up, leaves 50 ms for volume down, and puts the threads that bring "
                                + "up the bar ahead of others from the press on. Screenshots with both keys still work.",
                        "150 ms", "waiting for the power key at every press, without this part"),
                new Improvement("Closing apps costs less",
                        "Each time you swipe an app away, Android checks again which of all the apps on the phone may "
                                + "record or change the sound, although nothing about that has changed. When you close "
                                + "many in a row, this repeats over and over and takes the CPU away from the animation "
                                + "that is running. The module leaves at least 5 seconds between two checks. When you "
                                + "allow or deny something, Android still notices at once.",
                        "50", "checks in 18 seconds of closing over 20 apps, without this part"));
        s.sources = "Sources";
        s.author = "Author";
        s.sourceCode = "Source code of this module";
        s.thermalKiller = "Required root module: stops vivo's thermal services";
        s.originGenie = "Genie style open and close animation. Runs alongside this module. Original by rDev.";
        s.version = "Version %s";
        s.settings = "Settings";
        s.theme = "Theme";
        s.language = "Language";
        s.system = "System";
        s.light = "Light";
        s.dark = "Dark";
        s.launcherButton = "Restart home screen";
        s.launcherDone = "Home screen restarted";
        s.launcherByHand = "Tap “Force stop” on the page that just opened";
        return s;
    }

    private static AppStrings zh() {
        AppStrings s = new AppStrings("zh-CN");
        s.subtitle = "更流畅，保留原生动画";
        s.checking = "正在检查…";
        s.on = "运行中";
        s.partly = "部分生效";
        s.running = "%d 项优化正在运行";
        s.runningAndResting = "%d 项优化正在运行，%d 项暂停中";
        s.notNeeded = "此手机无需处理";
        s.resting = "暂停中，由 vivo 的服务处理";
        s.idle = "暂停中，有无障碍应用需要时自动启用";
        s.notPossible = "此手机不支持";
        s.noModule = "未在 LSPosed 中启用";
        s.noModuleText = "打开 LSPosed，为“系统框架”启用 SmoothOrigin，然后软重启。";
        s.noScope = "作用域不完整";
        s.noScopeText = "模块只需要“系统框架”。";
        s.noScopeButton = "添加作用域";
        s.noKiller = "需要安装 Thermal Killer";
        s.noKillerText = "必须安装才能达到最佳流畅度。这个 root 模块会停止 vivo 的温控服务，手机发热时正是它们降低频率。"
                + "手机可能更热、更耗电。如果已经安装，请打开它的第一个开关。";
        s.noKillerButton = "下载 Thermal Killer";
        s.restart = "需要软重启";
        s.restartText = "系统重启一次后，模块才会开始工作。";
        s.unsupported = "暂不支持此手机";
        s.unsupportedText = "模块仅适用于 OriginOS 6。";
        s.update = "有新版本 %s";
        s.updateText = "点按打开下载页面";
        s.why = "为什么更流畅";
        s.whyText = "留给每一帧的时间只有这么多：%s。晚了就会卡顿。模块在任何刷新率下都有效。点按每一项，看看它为什么能让手机更流畅。";
        s.frameTime = "%1$d Hz 为 %2$.1f 毫秒";
        s.comma = "，";
        s.measured = "数据测自 iQOO Z9 Turbo（V2352A），OriginOS 6。";
        s.improvements = List.of(
                new Improvement("合成画面使用大核",
                        "屏幕上的所有内容都要合成为一帧一帧的画面。系统常把这项工作交给较慢的小核，复杂的画面就会迟到，看起来卡顿。"
                                + "模块让合成一直在大核上进行，画面就能按时完成。",
                        "12.0 → 4.7 毫秒", "合成一帧复杂画面"),
                new Improvement("画面送显使用大核",
                        "合成好的画面还要经过显示服务才会出现在屏幕上，每一帧都得等它。模块让这个服务在大核上运行，每一帧等得更短。",
                        "2.6 → 1.3 毫秒", "每一帧的等待时间"),
                new Improvement("开关应用的动画优先",
                        "打开和关闭应用的动画由桌面绘制。关闭应用时，它要排在其他任务后面，动画就会卡顿。"
                                + "从您触摸屏幕到动画结束，模块都让它先运行，也让它所等待的窗口管理先运行。",
                        "85 毫秒", "没有模块时，每次关闭应用的排队时间"),
                new Improvement("系统应答使用大核",
                        "打开和关闭应用时，桌面要不断向系统发出请求，并停下来等待每一次应答。系统常在小核上处理这些应答，"
                                + "耗时将近两倍，动画刚开始就会卡顿。模块让这些应答在大核上完成，后台任务不受影响。",
                        "55 毫秒", "没有这一项时，每次关闭应用等待应答的时间"),
                new Improvement("不再等待已关闭的服务",
                        "vivo 的加速服务被关闭后，OriginOS 仍然不停地寻找它，而且正好在开关应用的时候。"
                                + "模块会立刻回答“没有”，系统就不再浪费时间。",
                        "2000 多次", "没有模块时，46 秒内的查找次数"),
                new Improvement("关闭系统后台统计",
                        "Android 会为开发者记录系统内部每条消息的耗时。每次记录时，系统的各个部分都要互相等待。"
                                + "模块关闭这项记录，它们就不再互相妨碍。电池统计不受影响。",
                        "1200 多次", "没有模块时，46 秒内的等待次数"),
                new Improvement("缓慢调光更省力",
                        "为了省电，OriginOS 在应用里会略微调低亮度，回到桌面再调高。从阳光下走进暗处时，屏幕也会这样慢慢变暗。"
                                + "每次都要在 10 秒以上的时间里逐帧微调，几乎占用一个 CPU 核心。模块把这些小步合并，"
                                + "肉眼仍然看不出，把时间留给绘制。所需时间和最终亮度不变。",
                        "1200 → 101 级", "每次调光的级数，测试中"),
                new Improvement("应用绘制使用大核",
                        "要画的内容不多时，系统会交给小核，即使大核正空着。模块让前台应用和键盘留在大核上，轻量应用的画面更早完成。"
                                + "大型应用本来就在大核上，变化不大。桌面也留在大核上，上滑关闭应用时响应更快。",
                        "15.6 → 11.3 毫秒", "轻量应用绘制一帧"),
                new Improvement("触摸直达应用",
                        "只要有无障碍应用获准代您点按屏幕，Android 就会让每一次触摸先绕经系统主线程。主线程繁忙时，"
                                + "滑动会晚到，画面也随之卡顿。模块去掉这段绕行，仅在该应用正在代您点按时才恢复。",
                        "1/30", "没有这一项时，晚到超过 4 毫秒的触摸"),
                new Improvement("减少窗口位置计算",
                        "只要有无障碍应用获准读取屏幕，Android 就会在每一帧重新计算所有窗口的位置，每次都锁住窗口管理，"
                                + "而该应用通常要等窗口静止后才会收到通知。窗口移动时，模块让两次计算之间间隔 0.1 秒，"
                                + "系统在开关应用时就更空闲。新窗口和最终位置仍会照常通知。",
                        "约 100 次", "没有这一项时，窗口移动期间每秒的计算次数"),
                new Improvement("不再写入 vivo 调试日志",
                        "vivo 加入 Android 的部分几乎把每一步都写进日志，连负责绘制的线程也在写，窗口管理让其他任务等待时也在写。"
                                + "只有 vivo 的开发者需要这些内容。模块开启 OriginOS 自带的过滤开关，在写入之前就丢弃它们。"
                                + "应用和 Android 的错误仍会记录。",
                        "近 1500 行", "没有这一项时，桌面动画期间每秒的日志行数"),
                new Improvement("音量键响应更早",
                        "每次按下音量键，Android 都会特意等一等，看您是否接着按电源键截屏，之后才调节音量并显示音量条。"
                                + "模块取消了音量加键的等待，音量减键只保留 50 毫秒，并从按下那一刻起让显示音量条的线程优先运行。"
                                + "双键截屏仍可使用。",
                        "150 毫秒", "没有这一项时，每次按键等待电源键的时间"),
                new Improvement("关闭应用更省力",
                        "每划掉一个应用，Android 都会重新检查手机里所有应用的录音和音频权限，尽管权限并没有变化。"
                                + "连续关闭多个应用时，这项工作不断重复，正好在动画播放时抢占 CPU。模块让两次检查至少间隔 5 秒。"
                                + "您授予或撤销权限时，Android 仍会立即更新。",
                        "50 次", "没有这一项时，18 秒内关闭 20 多个应用所引起的检查"));
        s.sources = "来源";
        s.author = "作者";
        s.sourceCode = "本模块的源代码";
        s.thermalKiller = "必需的 root 模块：停止 vivo 的温控服务";
        s.originGenie = "神灯式应用开关动画，可与本模块同时使用。原作者 rDev。";
        s.version = "版本 %s";
        s.settings = "设置";
        s.theme = "主题";
        s.language = "语言";
        s.system = "跟随系统";
        s.light = "浅色";
        s.dark = "深色";
        s.launcherButton = "重启桌面";
        s.launcherDone = "桌面已重启";
        s.launcherByHand = "请在刚打开的页面点“强行停止”";
        return s;
    }

    private static AppStrings ru() {
        AppStrings s = new AppStrings("ru");
        s.subtitle = "Плавнее, анимация та же";
        s.checking = "Проверка…";
        s.on = "Работает";
        s.partly = "Работает частично";
        s.running = "Активных улучшений: %d";
        s.runningAndResting = "Активных улучшений: %d, отдыхают: %d";
        s.notNeeded = "Не требуется на этом телефоне";
        s.resting = "Отдыхает: этим занята служба vivo";
        s.idle = "Отдыхает, включится сама, когда понадобится приложению специальных возможностей";
        s.notPossible = "Недоступно на этом телефоне";
        s.noModule = "Не включён в LSPosed";
        s.noModuleText = "Откройте LSPosed, включите SmoothOrigin для System Framework и сделайте мягкую перезагрузку.";
        s.noScope = "Неполная область действия";
        s.noScopeText = "Модулю нужен только System Framework.";
        s.noScopeButton = "Добавить";
        s.noKiller = "Нужен Thermal Killer";
        s.noKillerText = "Обязателен для наибольшей плавности. Этот root-модуль останавливает термосервисы vivo, которые снижают "
                + "частоты при нагреве. Телефон может сильнее греться и быстрее разряжаться. "
                + "Если модуль уже установлен, включите его первый переключатель.";
        s.noKillerButton = "Скачать Thermal Killer";
        s.restart = "Нужна мягкая перезагрузка";
        s.restartText = "Модуль начнёт работать после одного перезапуска системы.";
        s.unsupported = "Этот телефон не поддерживается";
        s.unsupportedText = "Модуль сделан только для OriginOS 6.";
        s.update = "Доступна версия %s";
        s.updateText = "Нажмите, чтобы открыть страницу загрузки";
        s.why = "Почему стало плавнее";
        s.whyText = "Вот сколько времени есть на один кадр: %s. Если кадр опоздал, виден рывок. Модуль работает при "
                + "любой частоте экрана. Нажмите на пункт, чтобы узнать, почему с ним плавнее.";
        s.frameTime = "%2$.1f мс при %1$d Гц";
        s.comma = "; ";
        s.measured = "Измерено на iQOO Z9 Turbo (V2352A), OriginOS 6.";
        s.improvements = List.of(
                new Improvement("Сборка на больших ядрах",
                        "Всё, что видно на экране, собирается в кадры. Система часто отдаёт эту работу малым, более "
                                + "медленным ядрам: сложные кадры опаздывают, и картинка дёргается. Модуль держит сборку "
                                + "на больших ядрах, и кадры готовы вовремя.",
                        "12,0 → 4,7 мс", "на сборку сложного кадра"),
                new Improvement("Вывод на больших ядрах",
                        "Готовый кадр ещё проходит через службу дисплея, и её ждёт каждый кадр. Модуль держит эту службу "
                                + "на больших ядрах, поэтому кадр ждёт меньше.",
                        "2,6 → 1,3 мс", "ожидания в каждом кадре"),
                new Improvement("Анимации в приоритете",
                        "Анимацию открытия и закрытия рисует главный экран. При закрытии приложения он стоял в очереди за "
                                + "другими задачами, и анимация дёргалась. Модуль пропускает его вперёд вместе с "
                                + "управлением окнами, которого он ждёт: от касания до конца анимации.",
                        "85 мс", "в очереди при каждом закрытии, без модуля"),
                new Improvement("Ответы на больших ядрах",
                        "При открытии и закрытии приложений главный экран постоянно обращается к системе и стоит, пока не "
                                + "получит ответ. Система часто готовит ответы на малых ядрах, почти вдвое дольше, и "
                                + "анимация дёргается в самом начале. Модуль держит эти ответы на больших ядрах. Фоновые "
                                + "задачи не затронуты.",
                        "55 мс", "ожидания ответов при каждом закрытии, без этой части"),
                new Improvement("Без ожидания лишней службы",
                        "Если служба ускорения vivo отключена, OriginOS всё равно постоянно её ищет, прямо во время "
                                + "открытия и закрытия приложений. Модуль сразу отвечает, что её нет, и система не теряет "
                                + "время.",
                        "более 2000", "поисков за 46 секунд, без модуля"),
                new Improvement("Без фоновой статистики",
                        "Android замеряет каждое внутреннее сообщение системы для разработчиков. При каждой записи части "
                                + "системы ждут друг друга. Модуль отключает эту запись, и они больше не мешают друг "
                                + "другу. Статистика батареи остаётся.",
                        "более 1200", "ожиданий за 46 секунд, без модуля"),
                new Improvement("Лёгкая подстройка яркости",
                        "Ради экономии заряда OriginOS слегка снижает яркость в приложениях и возвращает её на рабочем "
                                + "столе. Когда вы заходите с яркого солнца в тень, экран темнеет так же медленно. Каждый "
                                + "раз система 10 секунд и дольше меняет яркость крошечным шагом в каждом кадре и "
                                + "занимает почти целое ядро процессора. Модуль объединяет шаги, глаз их по-прежнему не "
                                + "замечает, и на рисование остаётся больше времени. Длительность и итоговая яркость те же.",
                        "1200 → 101", "шагов на одно изменение, в тесте"),
                new Improvement("Отрисовка на больших ядрах",
                        "Когда рисовать нужно немного, система оставляет это малым ядрам, хотя большие свободны. Модуль "
                                + "держит открытое приложение и клавиатуру на больших ядрах, и лёгкие приложения рисуют "
                                + "кадры быстрее. Тяжёлые и так работали там, для них мало что меняется. Рабочий стол тоже "
                                + "остаётся на больших ядрах и быстрее отвечает на жест закрытия приложения.",
                        "15,6 → 11,3 мс", "на кадр в лёгком приложении"),
                new Improvement("Касания идут напрямую",
                        "Как только приложению специальных возможностей разрешено касаться экрана за вас, Android проводит "
                                + "каждое касание через главный поток системы. Когда тот занят, жест приходит поздно, и "
                                + "картинка дёргается вместе с ним. Модуль убирает этот крюк и возвращает его только на "
                                + "время, пока то приложение само касается экрана.",
                        "1 из 30", "касаний опаздывало больше чем на 4 мс, без этой части"),
                new Improvement("Меньше расчётов окон",
                        "Если приложению специальных возможностей разрешено читать экран, Android в каждом кадре заново "
                                + "вычисляет положение всех окон и каждый раз блокирует управление окнами, хотя само "
                                + "приложение обычно узнаёт о них, лишь когда окна остановятся. Во время движения модуль "
                                + "оставляет между расчётами десятую долю секунды, и у системы больше времени как раз "
                                + "при открытии и закрытии приложений. О новых окнах и конечном положении она сообщает, "
                                + "как и раньше.",
                        "около 100", "расчётов в секунду при движении, без этой части"),
                new Improvement("Без отладочных строк vivo",
                        "Дополнения vivo к Android записывают почти каждый свой шаг, даже в потоке отрисовки и тогда, когда "
                                + "управление окнами заставляет других ждать. Эти строки нужны только разработчикам vivo. "
                                + "Модуль включает фильтр, который уже есть в OriginOS, и они отбрасываются до записи. "
                                + "Ошибки приложений и Android записываются, как и раньше.",
                        "почти 1500", "строк в секунду, пока главный экран движется, без этой части"),
                new Improvement("Клавиши громкости отвечают раньше",
                        "При каждом нажатии клавиши громкости Android намеренно ждёт: вдруг вслед за ней вы нажмёте "
                                + "кнопку питания для снимка экрана. Только потом меняется громкость и появляется шкала. "
                                + "Модуль убирает это ожидание при увеличении громкости, оставляет 50 мс при уменьшении "
                                + "и с момента нажатия пускает вперёд потоки, которые выводят шкалу. Снимок экрана двумя "
                                + "кнопками по-прежнему работает.",
                        "150 мс", "ожидание кнопки питания при каждом нажатии, без этой части"),
                new Improvement("Закрывать приложения легче",
                        "Каждый раз, когда вы смахиваете приложение, Android заново проверяет, каким из всех приложений "
                                + "можно записывать звук и менять его настройки, хотя ничего не изменилось. Если закрыть "
                                + "много приложений подряд, проверка повторяется снова и снова и отнимает процессор у "
                                + "анимации. Модуль оставляет между проверками не меньше 5 секунд. Когда вы даёте или "
                                + "отзываете разрешение, Android узнаёт об этом сразу, как и раньше.",
                        "50", "проверок за 18 секунд, пока закрывали более 20 приложений, без этой части"));
        s.sources = "Источники";
        s.author = "Автор";
        s.sourceCode = "Исходный код этого модуля";
        s.thermalKiller = "Обязательный root-модуль: останавливает термосервисы vivo";
        s.originGenie = "Анимация открытия и закрытия в стиле «джинн». Работает вместе с этим модулем. "
                + "Автор оригинала: rDev.";
        s.version = "Версия %s";
        s.settings = "Настройки";
        s.theme = "Тема";
        s.language = "Язык";
        s.system = "Система";
        s.light = "Светлая";
        s.dark = "Тёмная";
        s.launcherButton = "Перезапустить главный экран";
        s.launcherDone = "Главный экран перезапущен";
        s.launcherByHand = "Нажмите «Остановить» на открывшейся странице";
        return s;
    }
}
