package com.huyzxr.smoothorigin;

import java.util.Locale;

/**
 * Multi-language UI dictionary supporting Vietnamese, English, Simplified Chinese, and Russian.
 */
public final class AppStrings {
    public static final int LANG_AUTO = 0;
    public static final int LANG_VI = 1;
    public static final int LANG_EN = 2;
    public static final int LANG_ZH = 3;
    public static final int LANG_RU = 4;

    public final String subtitle;
    public final String statusActive;
    public final String statusInactive;

    public final String masterTitle;
    public final String masterDesc;

    public final String secAppearance;
    public final String themeLabel;
    public final String themeAuto;
    public final String themeLight;
    public final String themeDark;
    public final String langLabel;
    public final String langAuto;

    public final String secMotion;
    public final String speedTitle;
    public final String speedHint;
    public final String bounceTitle;
    public final String bounceHint;
    public final String bounceDefault;
    public final String bounceSoft;
    public final String bounceFirm;
    public final String zoomTitle;
    public final String zoomHint;
    public final String fastTitle;
    public final String fastDesc;
    public final String softOpenTitle;
    public final String softOpenDesc;

    public final String secBlur;
    public final String blurOff;
    public final String blurSubtle;
    public final String blurStock;
    public final String blurHint;

    public final String secTelemetry;
    public final String statOpen;
    public final String statClose;
    public final String statHome;
    public final String statState;
    public final String stateOnFast;
    public final String stateOnStd;
    public final String stateOff;
    public final String debugLabel;

    public final String secAuthor;
    public final String authorDefaultBio;
    public final String btnSource;
    public final String btnReleases;

    public final String btnReset;
    public final String btnApply;
    public final String btnForceStop;
    public final String toastApplied;
    public final String toastRestarting;
    public final String toastRestarted;
    public final String toastFallbackSettings;

    private AppStrings(
            String subtitle, String statusActive, String statusInactive,
            String masterTitle, String masterDesc,
            String secAppearance, String themeLabel, String themeAuto, String themeLight, String themeDark,
            String langLabel, String langAuto,
            String secMotion, String speedTitle, String speedHint,
            String bounceTitle, String bounceHint, String bounceDefault, String bounceSoft, String bounceFirm,
            String zoomTitle, String zoomHint, String fastTitle, String fastDesc,
            String softOpenTitle, String softOpenDesc,
            String secBlur, String blurOff, String blurSubtle, String blurStock, String blurHint,
            String secTelemetry, String statOpen, String statClose, String statHome, String statState,
            String stateOnFast, String stateOnStd, String stateOff, String debugLabel,
            String secAuthor, String authorDefaultBio, String btnSource, String btnReleases,
            String btnReset, String btnApply, String btnForceStop,
            String toastApplied, String toastRestarting, String toastRestarted, String toastFallbackSettings) {
        this.subtitle = subtitle;
        this.statusActive = statusActive;
        this.statusInactive = statusInactive;
        this.masterTitle = masterTitle;
        this.masterDesc = masterDesc;
        this.secAppearance = secAppearance;
        this.themeLabel = themeLabel;
        this.themeAuto = themeAuto;
        this.themeLight = themeLight;
        this.themeDark = themeDark;
        this.langLabel = langLabel;
        this.langAuto = langAuto;
        this.secMotion = secMotion;
        this.speedTitle = speedTitle;
        this.speedHint = speedHint;
        this.bounceTitle = bounceTitle;
        this.bounceHint = bounceHint;
        this.bounceDefault = bounceDefault;
        this.bounceSoft = bounceSoft;
        this.bounceFirm = bounceFirm;
        this.zoomTitle = zoomTitle;
        this.zoomHint = zoomHint;
        this.fastTitle = fastTitle;
        this.fastDesc = fastDesc;
        this.softOpenTitle = softOpenTitle;
        this.softOpenDesc = softOpenDesc;
        this.secBlur = secBlur;
        this.blurOff = blurOff;
        this.blurSubtle = blurSubtle;
        this.blurStock = blurStock;
        this.blurHint = blurHint;
        this.secTelemetry = secTelemetry;
        this.statOpen = statOpen;
        this.statClose = statClose;
        this.statHome = statHome;
        this.statState = statState;
        this.stateOnFast = stateOnFast;
        this.stateOnStd = stateOnStd;
        this.stateOff = stateOff;
        this.debugLabel = debugLabel;
        this.secAuthor = secAuthor;
        this.authorDefaultBio = authorDefaultBio;
        this.btnSource = btnSource;
        this.btnReleases = btnReleases;
        this.btnReset = btnReset;
        this.btnApply = btnApply;
        this.btnForceStop = btnForceStop;
        this.toastApplied = toastApplied;
        this.toastRestarting = toastRestarting;
        this.toastRestarted = toastRestarted;
        this.toastFallbackSettings = toastFallbackSettings;
    }

    private static final AppStrings VI = new AppStrings(
            "Tối ưu chuyển động 120Hz cho OriginOS 6",
            "● LSPosed đang hoạt động · Áp dụng tức thì",
            "○ Chưa kích hoạt · Bật SmoothOrigin & tích com.bbk.launcher2 trong LSPosed",
            "Bật tối ưu mượt 120Hz",
            "Đóng mở & chuyển app trơn tru, phản hồi chạm tức thì",
            "GIAO DIỆN & NGÔN NGỮ",
            "Chế độ màu", "Hệ thống", "Sáng", "Tối",
            "Ngôn ngữ", "Tự động",
            "TINH CHỈNH CHUYỂN ĐỘNG",
            "Tốc độ hiệu ứng", "Chậm êm ← → Nhanh nhạy",
            "Độ êm lò xo", "Đằm chắc ← → Mềm nhẹ", "Chuẩn", "Mềm +", "Chắc ",
            "Thu phóng hình nền", "1.00x (Tắt) → 1.15x",
            "Chuyển app nhanh không khựng",
            "Cắt đuôi trễ dưới 1px & đồng bộ Quick Switch / Đa nhiệm",
            "Mở app êm & Boost VPerf (Che trễ Cold Start)",
            "Kéo lướt pha mở ~320ms & kích xung CPU/GPU sớm cho app nặng",
            "HIỆU ỨNG MỜ KHI CHUYỂN APP",
            "Tắt mờ", "Nhẹ & mượt", "Gốc",
            "Khuyên dùng “Nhẹ & mượt” hoặc “Tắt mờ” để tối ưu độ mượt 120Hz",
            "THÔNG SỐ ĐANG CHẠY",
            "MỞ APP", "ĐÓNG APP", "NỀN & HOME", "TRẠNG THÁI",
            "120Hz · Fast-Settle", "120Hz · Chuẩn", "Đang tắt",
            "Ghi log debug vào LSPosed",
            "TÁC GIẢ & MÃ NGUỒN",
            "Nhà phát triển SmoothOrigin · GitHub",
            "Mã nguồn GitHub", "Bản phát hành",
            "Đặt mặc định", "Áp dụng ngay", "Buộc dừng & khởi động lại Launcher",
            "Đã áp dụng SmoothOrigin!",
            "Đang buộc dừng Launcher...",
            "Đã khởi động lại Launcher!",
            "Chưa cấp Root — Đã mở Cài đặt Launcher để buộc dừng"
    );

    private static final AppStrings EN = new AppStrings(
            "120Hz Smooth Motion Optimizer for OriginOS 6",
            "● LSPosed Active · Instant Live Apply",
            "○ Not Active · Enable SmoothOrigin & check com.bbk.launcher2 in LSPosed",
            "Enable 120Hz Optimization",
            "Silky app open, close & quick-switch without stutter",
            "APPEARANCE & LANGUAGE",
            "Theme", "System", "Light", "Dark",
            "Language", "Auto",
            "MOTION TUNING",
            "Animation Speed", "Smooth ← → Snappy",
            "Spring Softness", "Firm ← → Soft", "Standard", "Soft +", "Firm ",
            "Wallpaper Zoom", "1.00x (Off) → 1.15x",
            "Fast-Settle Quick Switch",
            "Trim sub-pixel tail & sync Quick Switch / Recents",
            "Soft-Open & Early VPerf Boost",
            "Silky open glide (~320ms) + instant CPU/GPU boost for heavy apps",
            "TRANSITION BLUR",
            "Off", "Subtle", "Stock",
            "Use “Subtle” or “Off” for maximum 120Hz smoothness",
            "LIVE TELEMETRY",
            "APP OPEN", "APP CLOSE", "WALLPAPER", "STATUS",
            "120Hz · Fast-Settle", "120Hz · Standard", "Disabled",
            "Enable LSPosed Debug Log",
            "AUTHOR & SOURCE",
            "SmoothOrigin Developer · GitHub",
            "Source Code", "Releases",
            "Reset Default", "Apply Now", "Force Stop & Restart Launcher",
            "SmoothOrigin applied!",
            "Restarting Launcher...",
            "Launcher restarted!",
            "No Root — Opened Launcher App Info"
    );

    private static final AppStrings ZH = new AppStrings(
            "OriginOS 6 · 120Hz 丝滑过渡动画优化",
            "● LSPosed 已激活 · 实时生效",
            "○ 未激活 · 请在 LSPosed 中启用 SmoothOrigin 并勾选 com.bbk.launcher2",
            "开启 120Hz 丝滑优化",
            "优化应用打开、关闭及快速切换动画，消除卡顿",
            "外观与语言",
            "主题模式", "跟随系统", "浅色", "深色",
            "语言", "自动",
            "动画物理调节",
            "动画速度", "舒缓 ← → 干脆",
            "弹簧柔和度", "紧致 ← → 柔和", "标准", "柔和 +", "紧致 ",
            "壁纸缩放", "1.00x (关闭) → 1.15x",
            "快速切换防卡顿 (Fast-Settle)",
            "消除亚像素尾帧延迟并同步手势与多任务",
            "柔和冷启动 & VPerf 提前加速",
            "丝滑打开过渡（约 320ms）并提前触发 CPU/GPU 加速，遮盖重应用加载卡顿",
            "切换模糊效果",
            "关闭模糊", "轻量柔和", "系统默认",
            "推荐选择“轻量柔和”或“关闭模糊”以获得最佳 120Hz 流畅度",
            "实时运行参数",
            "打开应用", "关闭应用", "壁纸与桌面", "运行状态",
            "120Hz · 防卡顿", "120Hz · 标准", "已关闭",
            "输出 LSPosed 调试日志",
            "作者与开源地址",
            "SmoothOrigin 开发者 · GitHub",
            "GitHub 源码", "最新版本",
            "恢复默认", "立即应用", "强行停止并重启桌面",
            "已应用 SmoothOrigin 设置！",
            "正在重启桌面...",
            "桌面已重启！",
            "未授予 Root — 已打开桌面应用信息"
    );

    private static final AppStrings RU = new AppStrings(
            "Плавные анимации 120 Гц для OriginOS 6",
            "● LSPosed активен · Применяется сразу",
            "○ Не активен · Включите SmoothOrigin и отметьте com.bbk.launcher2 в LSPosed",
            "Плавность 120 Гц",
            "Плавное открытие, закрытие и переключение приложений",
            "ОФОРМЛЕНИЕ И ЯЗЫК",
            "Тема", "Система", "Светлая", "Тёмная",
            "Язык", "Авто",
            "НАСТРОЙКА АНИМАЦИЙ",
            "Скорость анимации", "Плавнее ← → Быстрее",
            "Мягкость пружины", "Чётче ← → Мягче", "Норма", "Мягче +", "Чётче ",
            "Зум обоев", "1.00x (Выкл) → 1.15x",
            "Быстрое переключение (Fast-Settle)",
            "Убирает задержку хвоста <1px в Quick Switch и Недавних",
            "Мягкий запуск + VPerf Boost",
            "Плавное открытие (~320 мс) + ранний буст CPU/GPU для тяжёлых приложений",
            "РАЗМЫТИЕ ПРИ ПЕРЕХОДЕ",
            "Выкл", "Лёгкое", "Сток",
            "Рекомендуется «Лёгкое» или «Выкл» для максимальной плавности 120 Гц",
            "ТЕКУЩИЕ ПАРАМЕТРЫ",
            "ОТКРЫТИЕ", "ЗАКРЫТИЕ", "ОБОИ И ДОМ", "СТАТУС",
            "120 Гц · Fast-Settle", "120 Гц · Норма", "Выключено",
            "Логи отладки в LSPosed",
            "АВТОР И ИСХОДНЫЙ КОД",
            "Разработчик SmoothOrigin · GitHub",
            "Код на GitHub", "Релизы",
            "Сбросить", "Применить", "Перезапустить лаунчер",
            "Настройки SmoothOrigin применены!",
            "Перезапуск лаунчера...",
            "Лаунчер перезапущен!",
            "Нет Root — открыты настройки лаунчера"
    );

    public static AppStrings resolve(int langPref) {
        int effective = langPref;
        if (effective == LANG_AUTO) {
            String code = Locale.getDefault().getLanguage().toLowerCase(Locale.US);
            if (code.startsWith("vi")) effective = LANG_VI;
            else if (code.startsWith("zh")) effective = LANG_ZH;
            else if (code.startsWith("ru")) effective = LANG_RU;
            else effective = LANG_EN;
        }
        switch (effective) {
            case LANG_VI: return VI;
            case LANG_ZH: return ZH;
            case LANG_RU: return RU;
            case LANG_EN:
            default:      return EN;
        }
    }
}
