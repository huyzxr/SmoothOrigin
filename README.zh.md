<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**OriginOS 6 应用开关更流畅，保留原生动画**

[Tiếng Việt](README.md) · [English](README.en.md) · 🌐 **简体中文** · [Русский](README.ru.md)

</div>

SmoothOrigin 是一个 LSPosed 模块（libxposed API 102），适用于运行 OriginOS 6 的 vivo / iQOO 手机。动画的外观、回弹和模糊都保持原样，模块只去除导致系统来不及绘制的环节。

> **仅支持 OriginOS 6（Android 16）。** 目前只在 iQOO Z9 Turbo（V2352A）上运行过，尚未在 OriginOS 5 和 7 上测试。

> **必须安装 [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) 才能达到最佳流畅度。** 这个 root 模块会停止 vivo 的温控服务，手机发热时正是它们降低频率。手机可能更热、更耗电。未安装时，应用会显示下载按钮，SmoothOrigin 的各项仍会运行。

## 为什么会卡顿

以下数据来自一段 46.5 秒的录制：iQOO Z9 Turbo（V2352A），OriginOS 6，未使用 SmoothOrigin，连续打开和关闭 6 个应用。这台手机上的另一个模块解除了温控限制，同时关闭了 vivo 的加速服务。

- **画面在小核上合成。** SurfaceFlinger 的两个线程负责合成每一帧。144 Hz 屏幕每 6.9 ms 就需要一帧；在小核上，需要 GPU 合成的帧赶不上：

  | 合成一帧的时间（中位数） | 两个线程都在小核 | 两个线程都在大核 |
  | :-- | --: | --: |
  | 需要 GPU 合成的帧 | 12.0 ms | 4.7 ms |
  | 不需要 GPU 的帧 | 5.2 ms | 1.9 ms |

- **显示服务也是如此。** SurfaceFlinger 每一帧都要等它：小核上 2.6 ms，大核上 1.3 ms。
- **关闭应用时没有优先级。** 打开应用时，OriginOS 会让桌面的绘制线程先于其他线程运行；关闭应用时则依靠加速服务。服务关闭后，绘制线程只能排队：平均 535 ms 中有 85 ms 在等待，最差时 884 ms 中有 255 ms。
- **等待一个已关闭的服务。** 每次加速请求仍会去查找这个服务，录制期间超过 2000 次，约占系统启动应用这一步耗时的一半。
- **Android 的后台统计。** 系统会为每条内部消息计时，各线程要等待同一把锁，超过 1200 次。
- **无感调光。** 每次在桌面和应用之间切换后，OriginOS 会在约 10 秒内逐级微调亮度，每一帧都唤醒显示部分，尽管大多数帧没有任何变化。

## 工作原理

模块只在 `system_server` 中运行，不干预桌面（`com.bbk.launcher2`），因此不会干扰修改桌面动画的其他模块。各项相互独立：手机缺少其中一项时，其余各项照常运行，应用内会显示每一项的状态。

| 项目 | 实现方式 |
| :-- | :-- |
| 合成画面使用大核 | vivo 自带的函数 `JniUtils.setThreadAffinity`。OriginOS 也会使用它，但只在分屏时 |
| 画面送显使用大核 | vivo 内核自带的开关 `/sys/rsc/rsc_boost` |
| 开关应用的动画优先 | 函数 `RTUtils.setThreadRT`，参数与 OriginOS 打开应用时完全相同，从触摸开始直到动画结束 |
| 不再等待已关闭的服务 | 请求立即返回，与无权使用该服务的应用相同 |
| 关闭系统后台统计 | 移除 `LooperStats`，不影响各应用的耗电统计 |
| 缓慢调光更省力 | 休眠到下一级再处理，最终亮度和级数不变 |
| 应用绘制使用大核 | 同样使用函数 `JniUtils.setThreadAffinity`，作用于前台应用和键盘。大型应用本来就在大核上，变化不大 |

第三项和第四项只在服务 `vivo-vperf-hal-1-0` 关闭时起作用。服务正在运行时，应用会显示“暂停中，由 vivo 的服务处理”。

## 效果

在 V2352A 上日常使用时，用 Android 自带的计数器测得：

| | 未使用模块 | 使用模块 |
| :-- | --: | --: |
| 整机丢帧 | 358,332 帧中的 7.25% | 105,846 帧中的 2.49% |
| 桌面延迟帧 | 14,534 帧中的 14.3% | 25,161 帧中的 8.5% |
| 轻量应用绘制一帧的时间（中位数） | 15.6 毫秒 | 11.3 毫秒 |

前两行用 3.2.0 版测得，最后一行用 3.3.0 版在 60 秒的录制中测得。前后两次的使用内容并不完全相同，数据仅供参考。

## 安装

1. 在 root 管理器中安装 [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest)，并保持它的第一个开关打开。
2. 安装 APK。
3. 在 LSPosed 中启用 **SmoothOrigin**，作用域选择**系统框架**。
4. 软重启一次。
5. 打开 SmoothOrigin，状态应显示**运行中**。

GitHub 上有新版本发布时，应用会显示提示卡片，点按即可打开下载页面。

应用内没有开关。如需关闭，请在 LSPosed 中停用模块，然后软重启。其中画面送显这一项要完全重启手机后才会恢复原状。

## 限制

- 仅支持 OriginOS 6。手机缺少 vivo 的某个函数时，对应的一项会显示“此手机不支持”，其余各项照常运行。
- 没有小核的芯片，例如骁龙 8 至尊版（Snapdragon 8 Elite）：合成画面和应用绘制这两项会自动停用，避免任务被挤到 2 个核心上。尚未在这类芯片上测试。
- 有一次在快速切换应用时，系统的消息队列短暂占满，Google Play 服务崩溃。目前还不清楚是否与模块有关。
- 尚未测量对续航和温度的影响。

## 自行构建

```bash
./build.sh
```

需要 Android SDK（build-tools 36.0.0、platform 28 和 36）、`aapt2`、Java 17 或更高版本以及 Python 3。

## 作者

[@huyzxr](https://github.com/huyzxr) · [MIT 许可证](LICENSE)
