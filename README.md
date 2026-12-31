# 密邮 SecureMail — 安全电子邮件系统（Android）

**端到端加密 · 来源可验证 · 签收不可否认 · 互联网跨端收发**

密邮是一个可构建、可运行的 Android 安全邮件参考实现，使用 Kotlin + Jetpack Compose 编写，视觉和工程结构参考工作区内的 [WorldClock](../WorldClock) 模板。它把邮件的内容保密、发件方不可否认和收件方不可否认做成一套完整闭环：**身份密钥 → 自签名公钥包 → 加密签名信封 → 回执签发 → 回执验签 → 双方不可否认证据**。

> **v1.1.1**：在 v1.1.0 互联网跨端收发的基础上，补充 Android 17+ 本地网络权限请求（`ACCESS_LOCAL_NETWORK`），连接局域网自建 MQTT 中继不再被系统拦截。两台设备只需各自安装 App、添加对方邀请码，邮件即可通过互联网 MQTT 中继自动送达、自动回签、自动回传回执；中继只看到密文与路由标签，协议仍然不信任中继。原有本机投递、剪贴板信封/回执交换、邀请码、指纹核验、保险库加密等功能全部保留。详见[设计文档](docs/设计文档.md)与[使用说明](docs/使用说明.md)。

## 交付物

| 内容 | 位置 |
| --- | --- |
| 可安装 APK（v1.1.1，debug 签名，含 Android 17 本地网络权限请求） | [dist/SecureMail-v1.1.1.apk](dist/SecureMail-v1.1.1.apk) |
| Android 工程源码 | 本目录（`app/src/main`） |
| 安全设计文档 | [docs/设计文档.md](docs/设计文档.md) |
| 使用说明 | [docs/使用说明.md](docs/使用说明.md) |
| 运行截图（Pixel 9 / API 37.2 模拟器实拍，含 v1.1.0 互联网实拍） | [screenshots/](screenshots/) |

APK SHA-256：`15ef4c6493a9f2ba3a65ca1b7e90592c85480848dc01328c4e478bda6a64f8a6`

## 核心需求如何被满足

| 设计要求 | 实现机制 | 界面上的可验证证据 | 自动化验证 |
| --- | --- | --- | --- |
| **1. 邮件内容保密**：收发双方之外无人能取得真实内容 | 每封信封生成一次性 X25519 临时密钥，与收件人 X25519 公钥协商共享密钥，经 HKDF-SHA256 派生 AES-256-GCM 密钥；**主题和正文都在密文中**。传输者只能看到发件人、收件人、时间和密文长度。落盘时整个保险库再由 Android Keystore 中的 AES-256-GCM 密钥加密 | 收件箱顶部“端到端加密已开启”；详情页“AES-256-GCM”标识；技术细节中的密文长度、信封摘要 | 错误收件人解密失败、改密文后重签仍被 GCM 拒绝、每封邮件临时密钥/盐/随机数互不相同、中继分片被篡改/调包被拒绝 |
| **2. 来源证明与完整性**：发信方不可否认，收信人能确认来源且未被篡改 | 每个身份持有 Ed25519 签名密钥。收件方固定联系人公钥（指纹可带外核对），发件方用 Ed25519 私钥对**完整信封**签名（含发件人身份公钥包、临时公钥、AAD、密文）；接收端先验签再解密，任何字段或密文改动都会失败 | 详情页“签名有效 · 来源可信 / 首次信任”；技术细节中的“发件人 Ed25519 签名”“信封摘要”；联系人页的“已核验 / 首次信任 / 本机身份” | 改元数据、改密文、伪造发件人、替换公钥、重放回执均被拒绝 |
| **3. 收信方不可否认**：发信方持有可靠证据证明对方已收到 | 收件端在**验签并成功解密后**，用自己的 Ed25519 私钥签发回执。回执签名的输入绑定：回执编号、邮件 ID、**完整信封摘要 SHA-256**、发件人、收件人、签收时间、状态。发件端用已固定的收件人公钥验签，只有验证通过才保存回执作为证据 | 发件详情“对方已签收 / 回执已验签”；收件详情“不可否认回执 / 已由你签发”；技术细节中的回执编号与回执签名 | 伪造回执、改签收时间、把回执挪到另一封邮件、替换回执均失败 |
| **4. 互联网跨端收发**：两台设备经互联网真实收发 | 加密信封与回执被切成小于 8 KB 的分片，以 MQTT 3.1.1 retained 消息发布到收件身份专属邮箱；客户端每 15 秒自动同步，自动导入、验签、解密、回签并回传回执；未确认邮件自动重试 | 安全中心“互联网中继”卡片：在线状态、中继地址、上次同步时间、本次新邮件/回执；发件详情“互联网投递”状态 | `RelayProtocolTest`、`MqttWireTest`、`RelayInternetIntegrationTest`（真实公网 Broker 往返） |

## 功能一览

- **多身份本机保险库**：每个身份拥有独立的 Ed25519 签名密钥、X25519 加密密钥和收件箱，支持新建、切换身份；本机身份互为“本机身份”联系人。
- **端到端加密写信**：只能发给已固定在联系人列表里的公钥；收件人选择、主题、正文、发送前自动加密签名。
- **互联网自动收发（v1.1.0）**：非本机收件人的信封自动上传互联网中继；收件端打开 App 即自动同步、验签、解密并回签，回执自动回传；发送失败或对端离线时保留消息与自动重试保证最终送达。
- **不可否认回执**：本机投递立即自动回签；跨设备经中继自动回签；离线时仍可复制回执文本并导入验签。
- **外部信封交换（离线兜底）**：中继不可用或完全离线时，仍可通过“复制加密信封 / 导入加密信封 / 导入回执”完成跨设备交换。
- **中继可配置**：默认公共 MQTT Broker `test.mosquitto.org:1883`；可在安全中心改为自建 Broker（支持 TLS + 主机名校验）。
- **邀请码与指纹**：自签名身份公钥包编码为 `SMID1.…`；添加联系人后为“首次信任”，核对指纹后可升级为“已核验”。
- **安全中心**：当前身份指纹、邀请码复制、密码套件、不可否认统计、互联网中继状态、安全边界说明。
- **隐私优先**：内容端到端加密；`allowBackup=false`；不落盘明文邮件或私钥；中继只能看到信封头部元数据、路由标签、密文分片与长度，无法读取主题/正文或伪造签名。

## 界面截图

| 首次启动 | 收件箱 |
| --- | --- |
| ![onboarding](screenshots/01-onboarding.png) | ![inbox](screenshots/02-inbox.png) |

| 发件详情与不可否认回执 | 技术细节与证据 |
| --- | --- |
| ![sent detail](screenshots/08-sent-detail.png) | ![technical details](screenshots/07-technical-details.png) |

| 写信（加密前自动处理） | 安全中心 |
| --- | --- |
| ![compose](screenshots/04-compose.png) | ![security](screenshots/10-security.png) |

更多截图：[联系人](screenshots/09-contacts.png)、[收件详情](screenshots/06-inbox-detail.png)、[身份切换](screenshots/11-account-sheet.png)、[收件人选择](screenshots/05-recipient-picker.png)、[发件箱](screenshots/03-sent.png)。

### v1.1.0 互联网跨端实拍

| 安全中心的互联网中继 | 另一台“设备”发来的邮件 |
| --- | --- |
| ![relay](screenshots/13-internet-relay-security.png) | ![internet inbox](screenshots/14-internet-inbox.png) |

| 经互联网自动回签的发件详情 |
| --- |
| ![internet receipt](screenshots/12-internet-sent-receipt.png) |

> 以上三张为 v1.1.0 在 `Pixel_9_API_37.2` 模拟器上的实拍：模拟器（Android 端）与 JVM 侧独立身份通过公共 MQTT 中继完成双向收发，发件详情显示对方回执已验签。

## 构建与运行

环境要求（本机已配置）：Windows、JDK 17 编译工具链、Android SDK（`ANDROID_HOME=D:\Android\Sdk`，platform 37.2、build-tools 37.0.0）、Gradle 缓存（`GRADLE_USER_HOME=D:\Android\.gradle`）。Gradle 9.6.1 daemon JVM 由 `gradle/gradle-daemon-jvm.properties` 指定为 25，首次构建会自动下载。

```powershell
cd D:\DSH-Desktop\Task\SecureMail
.\scripts\build.cmd
```

脚本执行 `testDebugUnitTest` 与 `assembleDebug`，并把 APK 复制到 `dist\SecureMail-v1.1.1.apk`。可选参数：

```powershell
.\scripts\build.cmd -SkipTests          # 只构建
.\scripts\build.cmd -ConnectedTests     # 额外在已启动的模拟器/设备上运行 Android 仪器测试
```

如果工程被放在含中文的路径下，构建脚本会自动镜像到纯 ASCII 暂存目录（默认 `D:\Android\Build\SecureMail`）再构建，随后把 APK 复制回来。PowerShell 提示脚本未签名时，请直接使用 `build.cmd`，或：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\build.ps1
```

安装并启动：

```powershell
adb install -r .\dist\SecureMail-v1.1.1.apk
adb shell am start -n com.example.securemail/.MainActivity
```

> 如果模拟器/设备上已安装 v1.0.0，覆盖安装即可，原有保险库数据继续可用；想回到首次启动界面可执行 `adb shell pm clear com.example.securemail`。该命令会删除本机保险库数据，密文和消息不可恢复。

## 跨设备互联网收发（v1.1.0）

1. 两台设备都安装 v1.1.0，分别创建身份（如 `alice@example.com`、`bob@example.com`）。
2. Alice 复制自己的邀请码发给 Bob；Bob 复制自己的邀请码发给 Alice。双方在“联系人 → 添加”中粘贴对方邀请码。
3. 任一方点击“安全”页的“立即同步”，确认互联网中继状态为“在线”。默认公共中继为 `test.mosquitto.org:1883`，无需部署服务器。
4. Alice 给 Bob 写信并发送。邮件立即完成端到端加密、签名并进入发送队列；后台会自动上传加密信封。
5. Bob 打开 App 后 15 秒内自动同步：信封被验签、解密并进入收件箱，Bob 的客户端自动签发回执并回传。
6. Alice 的下一次同步自动取回并验证回执，发件详情显示“对方已签收 / 回执已验签”。

> 不需要任何账号或可信服务器。中继保持“不可信”定位：它可以看到发件/收件地址、时间、密文长度和邮箱路由标签，可以丢弃/延迟/重放分片，但无法读取主题/正文或伪造签名。公共 Broker 可能限流、清空保留消息或临时不可用；生产使用请自行部署支持 retained 消息的 MQTT 3.1.1 Broker（如 Mosquitto/EMQX）并开启 TLS，在 App 的“安全 → 互联网中继 → 修改中继”中填写地址。

> Android 17+ 真机访问局域网中继还需要“本地网络”运行时权限。v1.1.1 会自动请求；请安装 [dist/SecureMail-v1.1.1.apk](dist/SecureMail-v1.1.1.apk) 并在系统提示中选择“允许”。旧版 v1.1.0 未声明 `ACCESS_LOCAL_NETWORK`，局域网地址会被系统拦截。

## 测试与验证

- **JVM 单元测试（51 个）**：密码协议、信封/载荷解析、篡改检测、回执绑定、密钥固定、本地/外部投递、演示数据、保险库编解码、中继分片/重组/篡改检测、MQTT 报文编解码、本地网络地址识别。
- **公网中继集成测试（1 个，按需开启）**：用两套独立身份与独立 TLS/连接模拟两台设备，经真实公共 Broker 完成“加密信封上传 → 下载验签解密 → 回执签发 → 回执下载验签”全流程。设置环境变量 `SECUREMAIL_RELAY_TEST=1` 运行。
- **Android 仪器测试（4 个）**：Android Keystore AES-GCM 加密与随机 IV、保险库落盘只存密文、Compose UI “演示身份 → 写信 → 发送 → 验证回执”全流程、自定义身份创建。
- **手工验证**：在 `Pixel_9_API_37.2` 模拟器（Android 17 镜像）上安装 APK，实测首次启动、演示身份、发送、本地与互联网同步、安全中心中继状态等。

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest   # 需要已启动的模拟器/设备

# 可选：真实公网中继集成测试
$env:SECUREMAIL_RELAY_TEST='1'
.\gradlew.bat testDebugUnitTest --tests 'com.example.securemail.net.RelayInternetIntegrationTest'
```

详细测试矩阵和攻击面分析见[设计文档](docs/设计文档.md)。

## 快速体验（本机演示）

1. 首次启动后，向下滚动点击 **“先体验演示身份”**，载入「林夏」和「周远」。
2. 在 **收件箱** 打开“下周联调安排”，查看签名状态、不可否认回执，展开 **技术细节与证据** 可看到信封摘要、双方指纹与 Ed25519 签名。
3. 点击右下角 **“写邮件”**，选择“周远”，填写主题和正文后发送。本机投递会立即生成回执，跳转到发件详情，显示 **“对方已签收 / 回执已验签”**。
4. 点击右上角身份卡片切换到“周远”，可在他的收件箱看到刚发出的邮件。
5. 在 **联系人** 页复制身份邀请码，发给另一台设备/另一个身份，在对方那里“添加可信联系人”并核对指纹。发往外部联系人的邮件会自动进入互联网投递队列；中继不可用时仍可复制加密信封 → 对方导入 → 对方复制回执 → 回到发件详情导入回执。
6. 在 **安全中心** 查看当前身份公钥指纹、密码套件、互联网中继状态、安全边界。

完整步骤见[使用说明](docs/使用说明.md)。

## 工程结构

```text
SecureMail/
├─ app/src/main/kotlin/com/example/securemail/
│  ├─ core/                 密码原语与协议：Crypto.kt、Protocol.kt
│  ├─ data/                 状态机与保险库：SecureMailEngine.kt、VaultState.kt、VaultCodec.kt、VaultStore.kt、RelaySettingsStore.kt
│  ├─ net/                  互联网中继：RelayProtocol.kt（分片协议）、MqttWire.kt（报文编解码）、MqttRelayClient.kt（MQTT over TLS/TCP 客户端）
│  ├─ ui/                   Compose 界面：Onboarding、Home、Compose、MessageDetail、Contacts、Security、Sheets
│  └─ MainActivity.kt
├─ app/src/test/            JVM 单元测试（含可选的公网中继集成测试）
├─ app/src/androidTest/     Android 仪器测试
├─ app/src/main/res/        中文字符串、主题、矢量/自适应图标
├─ docs/                    安全设计文档、使用说明
├─ screenshots/             模拟器运行截图
├─ scripts/                 构建脚本 build.cmd / build.ps1
├─ dist/SecureMail-v1.1.1.apk
└─ gradle/libs.versions.toml
```

## 范围与已知局限

- **不是 SMTP/IMAP 客户端**：使用自有 SecureMail 协议和 MQTT 中继，不接入普通公网邮箱服务，不与普通电子邮件互通。
- **元数据未加密**：发件人、收件人、时间、密文长度和邮箱路由标签对传递信道可见，协议只保护邮件主题与正文的机密性。
- **默认中继为公共 Broker**：`test.mosquitto.org:1883` 仅用于演示，可能限流、清空保留消息或临时不可用，且默认链路未启用 TLS；端到端加密不依赖传输层，但元数据会暴露。正式使用请自建 MQTT 中继并开启 TLS。
- **首次信任风险**：邀请码自带自签名公钥，能证明“这个公钥属于该身份”，但不能自动证明“这个身份就是你以为的人”。需通过电话/当面等带外方式核对指纹并升级为“已核验”。
- **无完整前向保密**：每封邮件使用新的临时发件密钥，但收件人长期 X25519 静态私钥一旦泄露，历史邮件可被解密；版本不含双棘轮等密钥轮换协议。
- **无时间戳、吊销、恢复**：不提供可信时间戳、密钥吊销/透明日志、云端同步或账户恢复；设备被攻破或 Keystore 密钥失守时，本机明文与私钥可能泄露。
- **无后台推送**：互联网同步在应用位于前台时每 15 秒执行一次；应用被关闭后不会在后台接收，重新打开后会继续同步保留消息。
- **不强制收件方签字**：收件方运行本客户端时会自动验签、解密并签收回执；若对端被篡改以拒绝签发，发件方只能看到“等待签收”，无法强制其配合（不可否认只能约束已生成的签名证据）。
- **debug 签名与参考实现定位**：APK 使用 Android debug 签名，适合课程设计/技术验证；生产使用需 release 签名、独立安全审计和更强的密钥生命周期管理。

## 许可与致谢

- 视觉与工程模板参考工作区 [WorldClock](../WorldClock)（Compose + Material 3）。
- 密码学原语使用 [BouncyCastle](https://www.bouncycastle.org/) 轻量级 API（Ed25519、X25519、HKDF），AEAD 使用 Android/JCA 的 AES-GCM。
- 互联网中继使用 MQTT 3.1.1 与 Mosquitto；默认公共测试 Broker 由 [mosquitto.org](https://test.mosquitto.org/) 提供。
- 本项目用于安全设计课程与技术验证，不构成生产级安全认证。
