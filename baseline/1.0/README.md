# ChatAir Watch 1.0 基线

此目录记录从手表应用抽屉中名为 **ChatAir Watch** 的应用提取的原始 APK 信息，作为本项目 1.0 的设备基线。提取的文件只在本地保存。

- 设备应用包名：`info.flyun.chatair.watch.codexfresh`
- 应用版本：`1.11.0-dev`，版本代码 `13`
- 提取时项目 `main` 的 HEAD：`f4f9ee8`
- 说明：APK 的 `classes.dex` 与 `classes2.dex` 可由该提交重建，`classes3.dex` 含当时源码未保存的 `ThemeMotion` 和 `ChatPages.LongResult` 实现。当前源码已按 APK 的 DEX 行为恢复页面动效接口，因此不要把 `f4f9ee8` 视为 APK 的完全等价源码。
- APK 文件：`ChatAir-Watch-1.0-from-watch.apk`
- SHA-256：`F716E21A8B8A7E9EC2766A8DA2D884C94B33E4E0549A3221DFC636D436A4B7B7`

项目默认应用包名仍为 `info.flyun.chatair.watch`。手表上这份基线使用了 `.codexfresh` QA 后缀，后续回装到同一应用时需使用 `-PqaSuffix=.codexfresh` 构建。
