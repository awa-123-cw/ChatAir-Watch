# ChatAir Watch · 1.0 基线重做版

[构建与核对](#构建与核对) · [三版对照](ChatAir-Watch-remake-compare.png) · [玻璃交互](ChatAir-Watch-remake-glass.png) · [通话预览](ChatAir-Watch-remake-orbs.png) · [模拟器录屏](../dist/ChatAir-Watch-motion.mp4)

![四套主题的首页](ChatAir-Watch-remake.png)

## 画面与动效

| 主题 | 首页和对话球 |
| --- | --- |
| 曜黑 | 冷银环呼吸与局部扫光。深色玻璃按钮随触点改变高光和折射。 |
| 初雪 | 十瓣冰花依次舒展，按钮透出偏蓝的柔光，深色主按钮承载白字。 |
| 荒原电台 | 落日、卫星天线、断塔和悬线组成电台场景。闪电扫光呼应印刷网点和底部调频刻度。 |
| 熔金余烬 | 黄铜机芯和机械触须围绕太阳眼。内外日轮反向转动，瞳孔随状态变化。 |

录屏约第 8 秒开始展示按压、拖动、展开和返回，第 13 秒起展示通话动效。图片取自模拟器，三版截图的时钟和动效相位会有差别。

玻璃采样使用不含文字的背景光场。移动透镜保留三通道色散及最大 234 × 116 采样网格，复用缓冲区并只计算当前有效区域。工具箱展开时，底板先遮住上一页文字，按钮随后出现。光场、黄铜机芯和电台插画可用 [watch_materials.py](../watch/qa/watch_materials.py) 与 [radio_horizon.py](../watch/qa/radio_horizon.py) 离线重绘。

## 修复与验证

- 重新回答沿用原消息 ID。启用思考显示且接口返回摘要时，最新思考卡会保留在答案上方。思考摘要不写入历史，也不会进入后续请求。
- 重置上下文后，下一条新回答保存成功时，操作由“撤回”恢复为“重置”。
- 通话音频设备在 Android 6 至 8.1 上使用设备 ID，避免调用 Android 9 才提供的设备地址接口。
- 140 项 JVM 单元测试与 11 组模拟器流程通过。Android Lint 为 0 个错误、28 个警告。模拟器为 Android 11，378 × 496，240 dpi。对话使用本地模拟服务。未在实体手表、旧版 Android 或真实通话服务上验证。

## 构建与核对

“1.0”是项目基线名。[原包](../baseline/1.0/README.md)与重做版均为 `info.flyun.chatair.watch.codexfresh`，内部版本 `1.11.0-dev`，版本代码 `13`，签名证书相同。此交付为调试构建。使用其他电脑上的调试密钥重新构建时，签名可能不同。

```powershell
.\gradlew.bat :watch:assembleDebug :watch:assembleDebugAndroidTest :watch:testDebugUnitTest :watch:lintDebug "-PqaSuffix=.codexfresh"
```

| 文件 | SHA-256 |
| --- | --- |
| 1.0 原包 | `F716E21A8B8A7E9EC2766A8DA2D884C94B33E4E0549A3221DFC636D436A4B7B7` |
| 本次重做 APK | `ACE293E90ECC92F0991D87DB2D6DA7653C4A2C21BB9B322C762A5717310A672C` |
