# 卡文件架构 JSON 规范

`eCard HCE` 把 ISO 7816 智能卡的 DF/EF 结构、AID、默认 FCI 和跳过读取规则放在 JSON 文件里，读卡器（`CardReader`）、模拟器（`CardEmulator`）和 HCE 路由（`HceConfiguration`）都读这份配置。接入自己的卡时，直接改 JSON 即可。

## 1. 文件位置与加载规则

配置文件放在 `app/src/main/assets/card_profiles/` 下，仓库默认的 `profileId = "default"` 对应 [default_profile.json](../app/src/main/assets/card_profiles/default_profile.json)。

[CardProfileRepository.kt](../app/src/main/java/com/akinachan/ecard/data/CardProfileRepository.kt) 按下面顺序尝试打开 `assets/` 文件（自动去重）：

1. `card_profiles/<profileId>_profile.json`
2. `card_profiles/<profileId>.json`

通过 `CardReader(profile)` 读出的 `HceCard` 会记下 `profileId = profile.id` 并一起加密保存。之后 `CardStore` 解码卡片、`HceCardService` 创建 `CardEmulator` 时，都会按这个 `profileId` 加载并缓存对应配置；如果是非默认的 `profileId` 且文件不存在，则回退到默认配置。

解析器位于 [CardProfile.kt](../app/src/main/java/com/akinachan/ecard/model/CardProfile.kt)，内部是纯 Kotlin 实现的严格 RFC 8259 JSON 解析器，不依赖 Android `org.json`，可以直接在 JVM 单元测试里校验 JSON。因为走严格标准，文件里不能写注释或尾随逗号。

## 2. 顶层字段

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `id` | `String` | 是 | 无 | 非空唯一标识，会写入 `HceCard.profileId` |
| `name` | `String` | 否 | `id` | 可读名称，用来标识这张卡的体系 |
| `rootPath` | `String` | 否 | `"3F00"` | 主目录（MF）路径，偶数长度十六进制（自动转大写）。`CardEmulator` 用它作为根目录以及 `SELECT` 空数据或根 FID 时的复位目标 |
| `aids` | `Array<String>` | 是 | 无 | 非空数组，元素为非空偶数长度十六进制（忽略空格和冒号，转大写）。`HceConfiguration` 会动态注册全部 AID，第一项作为 `primaryAid` 用来检测状态页默认路由 |
| `files` | `Array<Object>` | 是 | 无 | 非空数组，定义要读取和模拟的 DF/EF，`CardReader` 按数组顺序依次读取 |

## 3. `files[]` 字段

| 字段 | 类型 | 必填 | 默认值 | 说明 |
| :--- | :--- | :---: | :--- | :--- |
| `path` | `String` | 是 | 无 | 冒号分隔的层级路径，每段必须是 4 位十六进制（2 字节 FID），例如 `"3F00"`、`"3F00:1001"`、`"3F00:1001:0004"`，自动转大写 |
| `kind` | `String` | 是 | 无 | 文件类型（大小写不敏感）：`DIRECTORY` 表示 DF/MF 目录；`BINARY` 表示透明二进制 EF；`RECORD` 表示记录型 EF；`UNKNOWN` 表示未指定类型，读卡时先试 `READ BINARY`，返回 `6981` 再改用 `READ RECORD` |
| `sfi` | `Int` | 否 | `null` | 短文件标识符，范围 `1..30`。用于 `READ/UPDATE BINARY`（`P1 = 0x80 \| SFI`）和 `READ/UPDATE/APPEND RECORD`（`P2 = (SFI << 3) \| 0x04`）寻址 |
| `fallbackFci` | `String` | 否 | `null` | 仅对 `DIRECTORY` 生效。偶数长度十六进制 BER-TLV FCI（忽略空格和冒号，转大写）。卡片没返回 FCI 时用它补全，解析器会从中提取 Tag `84`（DF 名称），供按名称选择（`SELECT P1=04`）使用 |
| `skipReadAsEmpty` | `Boolean` | 否 | `false` | 设为 `true` 时，读卡会跳过实体卡 `SELECT`/`READ`，读卡和模拟两处都会把它归一化为零长度可用二进制 EF（`kind=BINARY`、`bytes=[]`、`available=true`、`readStatus=9000`、`fci=[]`）。适合受保护或加密且无需读取的文件 |
| `maxRecords` | `Int` | 否 | `null`（255） | 仅对 `RECORD` 生效，范围 `1..255`。限制记录文件的最大可见/可存储条数；`READ RECORD` 和 `UPDATE RECORD` 超出此上限时返回 `6A83`，循环文件追加超出上限时淘汰最旧记录，线性文件超出时返回 `6A84` |
| `cyclic` | `Boolean` | 否 | `true` | 仅对 `RECORD` 生效。`true` 时按循环记录文件处理（`APPEND RECORD` 插入到记录号 `#1` 并淘汰超出 `maxRecords` 的最旧记录）；`false` 时按线性定长记录文件处理（尾部追加，满时返回 `6A84`） |

`CardReader` 按 `files[]` 顺序逐个从根路径按 FID 选择，编写时可以把父目录（MF、DF）排在子 EF 前面，读起来更直观。

## 4. `CardReader` 与 `CardEmulator` 的行为

### 4.1 读卡（`CardReader`）

1. 调用 `profile.createTemplateFiles()` 初始化文件模板。
2. 遍历 `files`：
   - 如果 `path` 在 `profile.emptyBinaryPaths` 里（即 `skipReadAsEmpty = true`），直接跳过，不向实体卡发命令。
   - 对其他文件逐段发送 `00 A4 00 00 02 <FID>` 选择。
   - 用 `Fci.apply()` 提取响应 FCI 中的 Tag `84`（写入 `directoryName`）和 Tag `88`（更新 `sfi`），并保留完整原始 FCI 供回放。
   - 自动处理 `6Cxx`（按正确长度重发）和 `61xx`（循环发送 `00 C0 00 00 <Le>` 拿完响应）。
   - `BINARY` 文件以 `Le=00` 分块读（上限 32768 字节，遇空数据、`6282` 或 `6B00` 停下）；`RECORD` 文件按记录号 `1` 到 `255` 执行 `READ RECORD`（`P2=04`，遇 `6A83` 停下）。
   - `UNKNOWN` 文件在 `READ BINARY` 返回 `6981` 时自动改为 `READ RECORD` 重试。
3. 遍历完成后再调用一次 `profile.applyTo(files)`，补全缺失的 `fallbackFci` 并归一化 `skipReadAsEmpty` 文件。

整个过程是只读的，不发写入命令，不带虚构认证凭证，也不解析特定业务身份字段。

### 4.2 模拟（`CardEmulator`）

初始化时会把当前目录设为 `profile.rootPath`，并对卡片文件列表执行 `profile.applyTo(card.files)`。目前支持以下 ISO 7816-4 指令（`CLA = 00` 或 `04`）：

| INS | 指令 | 行为 |
| :--- | :--- | :--- |
| `A4` | `SELECT` | `P1=00` 按 FID 选择（空数据或 `rootPath` 复位到根目录）；`P1=04` 按目录名（Tag `84`）选择当前、父、根或子目录；`P2=00` 返回 FCI（支持 `61xx` 分片），`P2=0C` 不返回 FCI |
| `C0` | `GET RESPONSE` | 取回上一条 `SELECT` 剩余的 FCI 字节 |
| `B0` | `READ BINARY` | 支持 15 位偏移或 `SFI` 寻址；空二进制文件在偏移 `0` 返回 `9000`，非零偏移返回 `6B00`；带安全消息数据返回 `6882` |
| `B2` | `READ RECORD` | `P2` 低三位必须为 `100`；支持当前 EF 或 `SFI` 寻址，支持动态记录号（循环文件 `#1` 为最新写入记录），`P1` 超过实际记录数或 `maxRecords` 时返回 `6A83`，`Le` 过短返回 `6Cxx` |
| `D0` / `D6` | `UPDATE BINARY` | 更新内存中的二进制内容并回调 `persist` 加密落盘；失败时回滚并返回 `6581`；`CLA=04` 会剥离末尾 4 字节 MAC |
| `DC` | `UPDATE RECORD` | 等长更新指定记录（受 `maxRecords` 约束）并加密落盘 |
| `E2` | `APPEND RECORD` | 支持 `P2` 低三位为 `100` 或 `000`（当前 EF 或 `SFI` 寻址）；循环文件（`cyclic=true`）将新记录插入到 `#1` 并淘汰超出 `maxRecords` 的最旧记录，成功时当前记录指针指向 `#1`；线性文件（`cyclic=false`）在尾部追加，超出 `maxRecords` 返回 `6A84`；等长校验并加密落盘 |
| `84` | `GET CHALLENGE` | `Le` 为 `4` 或 `8` 时返回对应长度安全随机数和 `9000` |
| `82` / `88` | `EXTERNAL / INTERNAL AUTH` | 宽松认证桩，直接返回 `9000` |

## 5. 接入示例

### 5.1 最小模板

下面的例子描述了一张包含根目录 `3F00`、应用 `DF01`（AID `F0010203040506`）、一个二进制文件、一个记录文件和一个跳过读取的受保护二进制文件的卡：

```json
{
  "id": "default",
  "name": "Custom Smart Card Profile",
  "rootPath": "3F00",
  "aids": [
    "F0010203040506"
  ],
  "files": [
    {
      "path": "3F00",
      "kind": "DIRECTORY"
    },
    {
      "path": "3F00:DF01",
      "kind": "DIRECTORY",
      "fallbackFci": "6F098407F0010203040506"
    },
    {
      "path": "3F00:DF01:0001",
      "kind": "BINARY",
      "sfi": 1
    },
    {
      "path": "3F00:DF01:0002",
      "kind": "RECORD",
      "sfi": 2
    },
    {
      "path": "3F00:DF01:0003",
      "kind": "BINARY",
      "sfi": 3,
      "skipReadAsEmpty": true
    }
  ]
}
```

### 5.2 内置 `default_profile.json`

仓库自带的 [default_profile.json](../app/src/main/assets/card_profiles/default_profile.json) 里，`rootPath` 是 `3F00`，`aids` 是 `["53594E4A4F4E4553"]`，`files` 一共 23 条：

- 根目录 `3F00`（带 `fallbackFci`），以及根下的二进制 EF `0001`（SFI 1）和 `0015`（SFI 21）。
- 应用目录 `3F00:1001`（带 `fallbackFci`），下面包括二进制 EF（`0001` 到 `0002`、`0009` 到 `0010`、`0015`、`001E`）、记录 EF（`0004` 到 `0008`），以及跳过读取并按空二进制模拟的 `0003`（SFI 3）和 `0022`。

## 6. 同步 HCE 静态 XML

应用不在前台时，Android 系统按静态 XML 里的 AID 做路由。改完 `aids` 记得一起更新这两个文件里的 `<aid-filter>`：

1. [app/src/main/res/xml/hce_service.xml](../app/src/main/res/xml/hce_service.xml)（允许锁屏刷卡的服务）
2. [app/src/main/res/xml/hce_service_unlock_required.xml](../app/src/main/res/xml/hce_service_unlock_required.xml)（需解锁刷卡的服务）

如果改动了 `default_profile.json` 的 `id`、`aids` 或 `files`，顺手跑一遍单元测试：

```powershell
.\gradlew.bat testDebugUnitTest
```

`ProtocolTest` 会直接解析实际的 `default_profile.json`，同时校验 `CardProfileRepository` 的查找路径。
