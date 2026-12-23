# eCard HCE

Android 12+ 的 ISO 7816 HCE 工具，使用 Jetpack Compose 和 Material 3 编写。它可以通过外置 JSON 定义智能卡文件结构，在本地加密保存并模拟多张卡片；同时也作为 MiPayHCE 扩展协议（v2）的样板工程，演示如何让第三方 `HostApduService` 接入 MiPay 双击电源键选卡页。

## 功能

- 从 `assets/card_profiles/*.json` 读取 DF/EF 结构、AID、默认 FCI 和 `skipReadAsEmpty` 规则，读卡器与模拟器共用这份配置，字段说明见 [docs/CARD_PROFILE_SCHEMA.md](docs/CARD_PROFILE_SCHEMA.md)。
- 读卡时通过 ISO-DEP 只读采集卡片，同时读出 `IsoDep.historicalBytes` 作为默认 ATS 历史字节，不解析特定业务身份字段。模拟端支持短/扩展 APDU、`SELECT`（按 FID 或目录名）、`READ/UPDATE BINARY`、`READ/UPDATE/APPEND RECORD`、`GET RESPONSE` 和 `GET CHALLENGE`。
- 使用 Android Keystore 的 AES-256-GCM 密钥（StrongBox 优先，不可用时回退 TEE）加密保存卡片数据、FCI、UID、ATS 和卡面，经 `AtomicFile` 写入 `noBackupFilesDir/hce-cards.enc`。应用关闭了备份和设备迁移，清空全部卡片时会一起删除密钥。
- 支持多张卡片管理、自定义卡名（默认 `HCE卡 <UID后四位>`，没有 UID 时为 `HCE卡`）、自定义 ATS 和自定义卡面。设置页提供锁屏刷卡开关（在两套 `HostApduService` 之间切换）、“隐藏卡名称”界面隐私开关、后台刷卡通知和本地 APDU 交互日志导出。

## MiPayHCE 扩展能力

[AndroidManifest.xml](app/src/main/AndroidManifest.xml) 在 `HceCardService` 和 `HceCardUnlockRequiredService` 两个服务上都声明了 `com.akinachan.mipayhce.enhance_host_apdu_service`，值为 `${applicationId}.mipayhce.enhance`。同时导出 [MiPayHceEnhanceProvider.kt](app/src/main/java/com/akinachan/ecard/mipay/MiPayHceEnhanceProvider.kt)，不设 `android:readPermission`，以便 `com.akinachan.mipayhce` 和 `com.miui.tsmclient` 调用接口和读取卡面 URI。

`MiPayHceEnhanceProvider` 实现了协议 v2 的四个方法：

| method | 行为 |
| --- | --- |
| `get_protocol_version` | 返回 `protocol_version = 2` |
| `get_cards` | 调用 `CardStore.loadCardSummaries()` 轻量读取卡摘要，返回 `card_id`、`card_name`（不受“隐藏卡名称”开关影响）、合法的 4/7/10 字节 `card_uid`、可选的 `card_ats`、带哈希版本号的 `cover_uri`、`auth_requirement` 和 `accent_color` |
| `on_card_selected` | 调用 `HceTapState.selectEnhanceCard(cardId)` 记录 MiPayHCE 当前选中的卡片 |
| `on_card_deselected` | 调用 `HceTapState.deselectEnhanceCard(cardId)`，仅在卡号匹配时清除，避免旧回调误清当前选中卡 |

`card_ats` 支持两种格式：仅覆盖历史字节时写成 `00000000` 后接 1 到 15 字节非全零历史字节，完整模式则从 `T0` 开始（不含 `TL`）。留空或格式非法时省略该字段，系统会使用默认 ATS。

卡面图片通过 `openFile()` 按只读方式提供（路径 `content://${applicationId}.mipayhce.enhance/covers/<cardId>`），直接从加密的 `CardStore` 读取字节并经 `openPipeHelper()` 输出 `image/jpeg`，不把明文图片写到磁盘。

`HceTapState.effectiveEmulationCardId()` 负责选卡仲裁：应用在前台时优先使用 UI 选卡的 `overrideCardId`，在后台时优先使用 MiPayHCE 下发的 `enhanceSelectedCardId`。当调用服务是 `HceCardUnlockRequiredService` 或用户关闭了“允许不解锁刷卡”时，`auth_requirement` 返回 `1`（要求指纹验证），否则返回 `0`。

## 接入自己的卡

1. 按 [docs/CARD_PROFILE_SCHEMA.md](docs/CARD_PROFILE_SCHEMA.md) 修改 [default_profile.json](app/src/main/assets/card_profiles/default_profile.json) 中的 `rootPath`、`aids` 和 `files`。
2. 把 [hce_service.xml](app/src/main/res/xml/hce_service.xml) 和 [hce_service_unlock_required.xml](app/src/main/res/xml/hce_service_unlock_required.xml) 里的 `<aid-filter>` 改成与 `aids` 一致。
3. 运行 `.\gradlew.bat testDebugUnitTest assembleDebug`，安装后即可读取新卡并在 MiPayHCE 中作为 `扩展 · v2` 接入。

## 目录结构

```text
app/src/main/
├── assets/card_profiles/default_profile.json   # 外置 DF/EF 与 AID 配置
└── java/com/akinachan/ecard/
    ├── model/        # HceCard、CardProfile 与纯 Kotlin JSON 解析器
    ├── iso7816/      # Apdu、Fci、CardReader、CardEmulator
    ├── data/         # CardProfileRepository、CardStore、AppPreferences、ArtworkDecoder
    ├── hce/          # HceConfiguration、HceCardService、HceTapState
    ├── mipay/        # MiPayHceEnhanceProvider
    ├── diagnostics/  # ApduLogFormatter、HceDebugLogger、TapHaptics、TapWakeNotifier
    └── ui/           # Activities、Compose 组件、页面与主题
```

## 构建与调试

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

单元测试包含 `ProtocolTest`（`default_profile.json` 解析、Repository 路径查找、APDU/FCI/Reader/Emulator 状态机）和 `MiPayEnhanceTest`（选卡仲裁、UID/ATS 校验、卡面 URI 和认证策略）。

在设置页开启“动画调试模式”后，回到主页双击音量下键可以预览刷卡动画和震动。Debug 包还包含 [DebugTapReceiver.kt](app/src/debug/java/com/akinachan/ecard/DebugTapReceiver.kt)，可用广播模拟刷卡：

```powershell
adb shell am broadcast -a com.akinachan.ecard.DEBUG_TAP -n com.akinachan.ecard/.DebugTapReceiver
```
