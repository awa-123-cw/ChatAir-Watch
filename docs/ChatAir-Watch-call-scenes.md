# ChatAir Watch · 实时通话

[构建说明](ChatAir-Watch-theme-ink.md#构建与安装) · [10 秒并排录屏](../dist/ChatAir-Watch-call-scenes.mp4) · [聆听、音量与静音](ChatAir-Watch-call-states.png) · [上一版](ChatAir-Watch-remake.md)

![实时通话，左侧为上版，右侧为本次](ChatAir-Watch-call-scenes.png)

## 两套场景

荒原电台把闪电放到落日和广播塔之间。底部双表针、电平灯、塔台信号灯与卫星天线随声音变化。熔金余烬把机械眼嵌进黄铜星盘，外圈布置齿轮、铆钉、刻度和机械触须。内环的两道高光反向移动，侧灯和上升的火星随音量明暗变化。

首页、曜黑与初雪沿用上版。插画背景位于通话光球后面，不接收触摸。打开音量面板时光球缩小，场景保持原位。通话字幕有轻微暗影，塔台灯位于最后一行下方。

## 绘制与复现

两张 756 × 992 WebP 随 APK 分发。首次通话在后台解码当前主题，378 × 496 屏幕使用半宽半高采样。同一主题重复通话复用位图。背景沿用光球的动画回调和音量数据，每次动态更新至少相隔 33 毫秒。省电或停用动效时保留静态场景。

在工程根目录运行以下命令可用 NumPy、Pillow 和 OpenCV 重新生成两张插画。脚本会写入 `watch/src/main/res/drawable-nodpi`。

```powershell
python watch/qa/radio_call.py
python watch/qa/ember_call.py
.\gradlew.bat :watch:assembleDebug :watch:assembleDebugAndroidTest :watch:testDebugUnitTest :watch:lintDebug "-PqaSuffix=.codexfresh"
```

## 验证记录

模拟器为 Android 11，378 × 496，240 dpi。测试使用隔离包和本地回环服务 [live_fixture.py](../watch/qa/live_fixture.py)。对比图保留模拟器原始像素，录屏无声。未在实体手表或远端通话服务上测试。

- 140 项 JVM 单元测试、11 组模拟器流程通过。Android Lint 为 0 个错误、28 个既有警告。
- 新增 `callScene` 检查四个主题的背景层级、动态响应、字幕范围、挂断和复用。`callLive` 在两个插画主题中检查双向音频、修订字幕、静音、打断和再次拨打。
- 另通过 `live`、`barge`、`captions`、`volume`、`orbQA`、`looks`、`wave`、`lens` 和 `motion`。外放状态允许完整的“正在回答 · 轻触打断”标题。

### 模拟器帧统计

每次接通后约 1.2 秒重置 `gfxinfo`，再采集约 6.9 秒。下表取进程汇总，采用同一段本地模拟通话，采集时未录屏。

| 场景 | 总帧数 | 帧耗时 P95 | 系统标记卡顿帧 | 错过帧截止时间 |
| --- | ---: | ---: | ---: | ---: |
| 荒原电台 · 上版 | 415 | 22 ms | 415 | 0 |
| 荒原电台 · 本次 | 414 | 18 ms | 172 | 0 |
| 熔金余烬 · 上版 | 415 | 21 ms | 415 | 0 |
| 熔金余烬 · 本次 | 415 | 21 ms | 413 | 0 |

模拟器在四段采集中均报告高输入延迟，遗漏垂直同步和慢位图上传均为零。单次采样的卡顿计数波动较大，无法据此推断真机帧率、输入延迟或续航。

## 安装包

保留项目基线名 1.0。内部版本为 `1.11.0-dev`，版本代码为 `13`。包名 `info.flyun.chatair.watch.codexfresh`，调试签名与上版一致。已在模拟器上覆盖安装并冷启动，安装后的 APK 与交付文件哈希一致。

SHA-256 为 `73a7a2c1c96181fad533a238b6ff0b4b70f4cc665e00b81e282d876a6baa949c`。
