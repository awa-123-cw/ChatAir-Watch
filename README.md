# ChatAir Watch 1.0

![ChatAir Watch 1.0，抬腕，和 AI 聊聊](docs/images/chatair-1.0.jpg)

[下载 Android APK](https://github.com/awa-123-cw/ChatAir-Watch/releases/download/v1.0/ChatAir-Watch-1.0.apk) · [26 秒宣传片](https://github.com/awa-123-cw/ChatAir-Watch/releases/download/v1.0/ChatAir-Watch-1.0.mp4) · [全部安装包与宣传素材](https://github.com/awa-123-cw/ChatAir-Watch/releases/tag/v1.0) · [使用与测试手册](README_CN.md)

面向 OPPO Watch 3 Pro 的独立 Android AI 助手。轻点首页波形就能开始语音对话，也可以用表冠翻看历史，边读边打字追问。无需安装手机端 ChatAir。

## 熔金余烬

在「设置 → 视觉主题」选择熔金余烬，再进入「通话动效」。点选「触涌」或「熔息」，搭配「熔启」，轻点上方画面即可离线重播。

| 选项 | 表盘上的变化 |
| --- | --- |
| 触涌 | 长短交错的铜爪沿关节探出，思考时向眼眶后方回卷，回答时依次伸展。 |
| 熔息 | 八块炉甲随声音强弱开合，露出转动的熔金槽。 |
| 熔启 | 接通时，八瓣铜闸收拢，沿接缝逐片引燃，再旋开露出金瞳。可搭配任意一种熔金余烬样式。 |

![四款通话主题的模拟器画面与表壳示意](docs/images/chatair-1.0-themes.jpg)

宣传素材采用原创三维表壳和 Android 模拟器画面。通话示例使用本地模拟服务，特写来自应用的离线动效预览，部分镜头放慢以展示细节。视频音效仅用于宣传片。

## 四款主题与实时通话

[字体与出字说明](docs/ChatAir-Watch-theme-ink.md) · [字体前后对照](docs/ChatAir-Watch-theme-type.png) · [11 秒动效演示](dist/ChatAir-Watch-theme-ink.mp4)

在「设置 → 视觉主题」一起预览桌面图标、标题字和正文字。切换到曜黑或初雪后，列表会在标题下方逐渐虚化。「设置 → 回答节奏」可离线查看当前主题的回复出字效果。前台实时通话从拨号开始保持亮屏，挂断后恢复原有息屏策略。

在「我的音色」里刷新或搜索当前 MOSS 账号的音色。如果列表里找不到已添加的音色，点「＋ ID」手动添加。通话时点扬声器，可以分别调节助手播报和系统媒体音量。

![模拟器演示，左侧是账号音色测试列表，右侧是外放增强和系统媒体音量](docs/images/voices-and-volume.png)

## 先在手表上试试

1. **安装 1.0。** 需要 Android 6.0（API 23）或更高版本，系统需允许安装第三方 APK。可通过设备支持的安装方式侧载，或开启并授权 ADB 调试后执行下方命令。
2. **先试离线功能。** 打开「设置 → 表冠设置 → 表冠测试」检查旋转事件。在「工具箱 → 公式样例」查看公式和化学反应式。通话光球可在「设置 → 通话动效」中离线预览。
3. **接入自己的服务。** 在「设置 → 服务与模型」填写地址和密钥，点「检测可用模型」后选择聊天模型。听写、通话和生图在「设置 → 语音与生图」中分别配置，按需开通即可。

从发布页下载后，在文件所在目录执行以下命令。将 `SERIAL` 换成第一条命令列出的设备序列号。

```sh
adb devices
adb -s SERIAL install -r ChatAir-Watch-1.0.apk
```

常规版包名为 `info.flyun.chatair.watch`，使用独立发布证书。旧版包名为 `info.flyun.chatair.watch.codexfresh` 时，请改用[同包名兼容包](https://github.com/awa-123-cw/ChatAir-Watch/releases/download/v1.0/ChatAir-Watch-1.0-codexfresh.apk)，它沿用该系列的原调试证书。两包都关闭了应用调试，版本代码均为 14。覆盖安装需要相同的包名和签名。不同包名的数据相互独立，卸载会清除原有会话和配置。

## 戴在手腕上怎么用

| 想做什么 | 操作 |
| --- | --- |
| 和助手说话 | 点首页波形进入 MOSS Live。点光球可打断回答，转表冠回看字幕。打开扬声器面板后，表冠改为调音量。 |
| 选择通话音色 | 在「设置 → 语音与生图 → 通话音色」打开「我的音色」，按名称或 ID 搜索。也能按 ID 手动添加或切到「预设音色」。通话时点底部波形键可以换声，实际可用性由 MOSS 账号及服务决定。 |
| 继续一段对话 | 在「会话」中打开历史，输入栏留在底部。用系统键盘或听写追问，向上翻阅时新回复会暂停自动跟随。 |
| 切换角色或场景 | 每段会话可单独设置角色与提示词。长按会话卡片可置顶、改名或删除，在切换页转表冠选择另一段会话。 |
| 阅读公式 | 数学、物理和化学工具提供常用符号。KaTeX 和 mhchem 在设备上排版，超宽公式可以横向滑动。没有 WebView 时显示简化文本。 |
| 生成并查看图片 | 在「工具箱 → AI 生图」选择比例和尺寸。点开图片后用双指或表冠缩放，拖动查看细节。应用只保留最近一张原图。 |

在「设置 → 通话动效」中，每个主题可以单独保存样式和接通动作。点上方画面即可离线重播，观察你开口、AI 思考和回答时对话球的变化。[对话球互动说明](docs/ChatAir-Watch-orb-response.md) · [8 秒新旧对照](dist/ChatAir-Watch-orb-response.mp4) · [查看十六种样式](docs/ChatAir-Watch-orb-looks.png) · [接通动作说明](docs/ChatAir-Watch-orb-motion.md)

![曜黑、初雪、荒原电台和熔金余烬的通话动效设置](docs/ChatAir-Watch-orb-picker.png)

通话中点扬声器，上排调助手播报，下排调系统媒体音量。表冠控制高亮的一排。内置扬声器支持 7 至 10 档增强，耳机和未知路由最多按原音播放。如需原有通话声道，在「设置 → 语音与生图 → 播放声道」切换。

## 隐私与兼容性

应用不附带服务密钥。密钥通过 Android Keystore 加密保存在本机，文字会话使用本机应用私有存储。联网功能会将相应的消息、音频或绘图提示发送给你配置的服务商，费用和数据留存规则由服务商决定。实时通话字幕在挂断后不会写入文字会话。

本版通过 153 项单元测试，并在 **Android 11 模拟器（378 × 496）** 上通过 28 组回归测试。尚未在实体 OPPO Watch 3 Pro 上验证表冠事件、外放响度、蓝牙切换、温升和续航。侧载、系统输入法和 WebView 可用性取决于固件。

## 从源码构建

准备 JDK 21、Android SDK Platform 36 和 Build Tools 35.0.0，设置 `JAVA_HOME` 和 `ANDROID_HOME`。工程包含 Gradle Wrapper 和手表模块，首次构建需要联网下载依赖。

```sh
git clone https://github.com/awa-123-cw/ChatAir-Watch.git
cd ChatAir-Watch
./gradlew :watch:assemblePreview :watch:testDebugUnitTest :watch:lintDebug
```

Windows PowerShell 下将 `./gradlew` 换为 `.\gradlew.bat`。安装包输出到 `watch/build/outputs/apk/preview/watch-preview.apk`。模拟接口和设备回归步骤见[测试手册](README_CN.md#设备回归测试)。

## 来源与许可

本项目基于 [flyun/chatAir 的 chatair 分支](https://github.com/flyun/chatAir/tree/8f192a4de4a9c0ece6cf1b0e171ddf78956610db)，将手表应用整理为可独立构建的工程。项目按 [GNU GPL v3](LICENSE) 发布。

玻璃折射实现参考 [Qyin24/qyin-liquid-glass](https://github.com/Qyin24/qyin-liquid-glass)，保留 [MIT 许可](watch/src/main/assets/Qyin24-MIT.txt)。其他依赖和资源说明见 [NOTICE](watch/src/main/assets/NOTICE.txt) 与 [KaTeX、mhchem 及字体许可](watch/src/main/assets/math/THIRD_PARTY.txt)。

主题字体基于 Noto Sans SC、Noto Serif SC 和 ZCOOL QingKe HuangYou。参见[子集生成说明及许可](docs/ChatAir-Watch-theme-ink.md#图标与字体文件)。
