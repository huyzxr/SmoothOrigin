package com.huyzxr.smoothorigin;

import java.util.Locale;

/** Texts of the settings screen in Vietnamese, English, Chinese and Russian. */
final class AppStrings {
    private static final int SYSTEM = 0;
    private static final int VI = 1;
    private static final int EN = 2;
    private static final int ZH = 3;
    private static final int RU = 4;

    String subtitle;

    String checking;
    String on;
    String partly;
    /** What the module improves, in the order the system part reports it. */
    String[] parts;
    String notNeeded;
    String notPossible;
    String noModule;
    String noModuleText;
    String noScope;
    String noScopeText;
    String noScopeButton;
    String restart;
    String restartText;
    String unsupported;

    String theme;
    String language;
    String system;
    String light;
    String dark;

    String launcherButton;
    String launcherDone;
    String launcherByHand;

    private AppStrings() {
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
        AppStrings s = new AppStrings();
        s.subtitle = "Đóng mở app mượt, giữ hiệu ứng gốc";
        s.checking = "Đang kiểm tra…";
        s.on = "Đang hoạt động";
        s.partly = "Hoạt động một phần";
        s.parts = new String[]{
                "Ghép hình trên nhân CPU lớn",
                "Đưa hình ra màn hình trên nhân CPU lớn",
                "Ưu tiên màn hình chính khi mở, đóng app",
                "Không chờ dịch vụ tăng tốc đã tắt",
                "Bỏ thống kê ngầm của Android",
                "Chỉnh sáng ngầm nhẹ hơn",
        };
        s.notNeeded = "không cần";
        s.notPossible = "máy không cho phép";
        s.noModule = "Chưa bật trong LSPosed";
        s.noModuleText = "Mở LSPosed, bật SmoothOrigin cho Khung hệ thống, rồi khởi động mềm.";
        s.noScope = "Thiếu phạm vi";
        s.noScopeText = "Mô-đun chỉ cần Khung hệ thống.";
        s.noScopeButton = "Thêm phạm vi";
        s.restart = "Cần khởi động mềm";
        s.restartText = "Mô-đun bắt đầu chạy sau khi hệ thống khởi động lại một lần.";
        s.unsupported = "Máy này chưa dùng được";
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
        AppStrings s = new AppStrings();
        s.subtitle = "Smooth app open and close, stock animations";
        s.checking = "Checking…";
        s.on = "Active";
        s.partly = "Partly active";
        s.parts = new String[]{
                "Frames are composed on the big cores",
                "Frames reach the display from the big cores",
                "Home screen goes first while apps open and close",
                "No waiting for the boost service that is off",
                "Android's background statistics are off",
                "Slow dimming takes less work",
        };
        s.notNeeded = "not needed";
        s.notPossible = "not possible on this phone";
        s.noModule = "Not enabled in LSPosed";
        s.noModuleText = "Open LSPosed, enable SmoothOrigin for System Framework, then do a soft reboot.";
        s.noScope = "Scope is incomplete";
        s.noScopeText = "The module only needs System Framework.";
        s.noScopeButton = "Add scope";
        s.restart = "Soft reboot needed";
        s.restartText = "The module starts after the system has restarted once.";
        s.unsupported = "Not supported on this phone";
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
        AppStrings s = new AppStrings();
        s.subtitle = "应用开关更流畅，保留原生动画";
        s.checking = "正在检查…";
        s.on = "运行中";
        s.partly = "部分生效";
        s.parts = new String[]{
                "合成画面使用大核",
                "画面送显使用大核",
                "开关应用时优先桌面",
                "不再等待已关闭的加速服务",
                "关闭系统后台统计",
                "缓慢调光更省力",
        };
        s.notNeeded = "无需处理";
        s.notPossible = "此手机不支持";
        s.noModule = "未在 LSPosed 中启用";
        s.noModuleText = "打开 LSPosed，为“系统框架”启用 SmoothOrigin，然后软重启。";
        s.noScope = "作用域不完整";
        s.noScopeText = "模块只需要“系统框架”。";
        s.noScopeButton = "添加作用域";
        s.restart = "需要软重启";
        s.restartText = "系统重启一次后，模块才会开始工作。";
        s.unsupported = "暂不支持此手机";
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
        AppStrings s = new AppStrings();
        s.subtitle = "Плавное открытие и закрытие, анимация как в системе";
        s.checking = "Проверка…";
        s.on = "Работает";
        s.partly = "Работает частично";
        s.parts = new String[]{
                "Кадры собираются на больших ядрах",
                "Кадры выводятся на экран с больших ядер",
                "Главный экран в приоритете при открытии и закрытии",
                "Без ожидания отключённой службы ускорения",
                "Фоновая статистика Android отключена",
                "Медленная подстройка яркости стала легче",
        };
        s.notNeeded = "не требуется";
        s.notPossible = "недоступно на этом телефоне";
        s.noModule = "Не включён в LSPosed";
        s.noModuleText = "Откройте LSPosed, включите SmoothOrigin для System Framework и сделайте мягкую перезагрузку.";
        s.noScope = "Неполная область действия";
        s.noScopeText = "Модулю нужен только System Framework.";
        s.noScopeButton = "Добавить";
        s.restart = "Нужна мягкая перезагрузка";
        s.restartText = "Модуль начнёт работать после одного перезапуска системы.";
        s.unsupported = "Этот телефон не поддерживается";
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
