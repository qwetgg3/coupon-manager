# 优惠券管家（discount）

Android 本地优惠券管理 App：拍照或从相册选择优惠券图片，先用 **ML Kit 中文 OCR** 在本地提取文字，再把文字发给 **DeepSeek** 结构化为金额、门槛、平台、有效期；识别结果可手动修改后保存。优惠券按「未使用 / 已使用」两库管理，已过期券归入已使用但不计入金额，并统计已使用优惠总额。

- **应用名**：优惠券管家
- **包名**：`com.discount.coupon`
- **版本**：1.7.0（versionCode 8）
- **最低系统**：Android 8.0（API 26）
- **目标系统**：Android 15（API 35），已在小米 15 / HyperOS 的 API 35 环境按 edge-to-edge 适配

## 1.11.0 更新内容\n\n- 修复主题实现未按系统深色模式切换的问题，默认跟随 Android 系统外观。\n- 统一浅色主题为森林绿与暖白色系，深色主题采用墨绿色背景和高对比文字。\n- 保留原有包名、Room 数据结构、优惠券图标及既有业务功能；本次不涉及数据库迁移。\n\n## 已实现功能

### 识别
- 相机拍照 / 相册选择（系统 Photo Picker，无需存储权限）
- 本地 OCR：ML Kit 中文识别模型**打包进 APK**，不依赖 Google Play 服务，国行小米可直接使用
- DeepSeek 提取：`deepseek-flash` + JSON Output，关闭思考模式以降低延迟与费用
- 识别结果自动填入表单，可修改平台、金额、门槛、有效期、状态、标题、备注
- 无 API Key、断网、DeepSeek 报错时：自动降级为本地规则提取，并保留手动编辑与「重试 DeepSeek 识别」
- 详情页显示原图，支持点击全屏、双指缩放、双击放大

### 两库管理（1.4.0 调整）
- 未使用 / 已使用两个 Tab，各自显示数量
- 卡片一键「标记已用」，菜单内可标记已过期、恢复未使用、编辑、删除
- 超过有效期的未使用券会在启动/回到前台时自动移入已过期状态
- **已过期与已使用合并展示**在「已使用」Tab 中，过期券保留在列表里但不计入金额
- 首页顶部固定展示**累计已省**（已使用券金额 + 手动补录总额）
- 平台筛选、按金额/创建时间/即将过期排序
- 已移除关键词搜索页面（1.4.0）

### 手动补录与基金专区（1.1.0 新增，1.3.0 / 1.4.0 调整）
- 首页「累计已省」卡片右上角「+ 补录」：输入金额与可选备注，单笔计入累计已省
- 每次补录都保留一条记录，可在「补录明细」页删除；删除后累计已省同步减少
- 累计已省 = 已使用券金额 + 手动补录总额
- 首页「基金专区」入口：展示**优惠再投资金额**，自动同步累计已省的**新增部分**，默认 0
- 升级时以当时的累计已省为基线，此前金额不追溯；之后每新增一元，再投资金额同步增加一元
- 基金专区内置 `020602` 易方达中证红利低波动ETF联接发起式A、`008163` 南方标普中国A股大盘红利低波50ETF联接A
- 再投资金额由两只基金各占一半自动计算
- 基金二级页（1.5.0 调整）：显示「应投资金额」（自动 = 再投资金额的一半）与「实际投资金额」，两者并列；旁边「投资」按钮支持**逐笔投入**，每次输入金额后实际投资额累加，并保留每笔投资记录（基金专区卡片上也可直接点「投资」）
- 1.6.0：基金专区卡片与基金二级页用**进度条展示差额**（差额 = 应投 − 实投，实投达到应投时满格）；每笔投资记录支持**修改金额和删除**，实际投资额始终按所有记录重新求和，不会漂移；**不允许超投**：单笔新增、修改某笔金额后总额都不得超过该基金应投金额，只剩可用额度时才允许继续投入
- 1.7.0：每天曲线移除「近一年」子视图，仅保留上半月 / 下半月 / 最近一周；应用图标更换为用户提供的图片

### 1.8.0 UI 预览改造
- 保留原有桌面启动图标、包名和 Room 数据库结构。
- 首页调整为清爽的浅色科技风，采用青绿色主色与更清晰的卡片层级。
- 首页新增近 7 天省钱趋势可视化，数据直接来自已使用优惠券与手动补录；点击可进入原有完整省钱曲线。
- 版本号升级至 1.8.0。

### 省钱曲线（1.5.0 重构）
- 首页「省钱曲线」入口，支持 **每天 / 每月 / 每年** 三个粒度切换
- 每天视图分 3 个子视图：**最近一个月上半月**（15 天）、**下半月**（15 天）、**最近一周**（7 天）
- 每月视图以 **7 天** 为一个数据点，每 12 个点一页，标注时间区间；点击某个点展示这 7 天的**每日曲线**（7 天每天一个点），可返回月曲线
- 每年视图以 **15 天** 为一个数据点，每 24 个点一页，不显示数据点
- 统计范围：已使用优惠券 + 手动补录；已过期优惠券不计入
- 点击每日数据点弹出明细：当天使用过的优惠券或补录记录及合计金额

### 设置、备份与隐私
- API Key 使用 Android Keystore 的 AES-GCM 加密后存储在本地
- 测试连接、模型名可配置、一键恢复默认模型
- 费用说明、隐私说明、数据统计（券数量 / 图片占用）
- **U 盘备份（1.4.0 新增）**：在设置 → 数据管理中点「导出到 U 盘」或「从 U 盘导入」，通过系统文件选择器选择 U 盘位置；备份文件为 JSON，包含优惠券及图片、补录明细、基金实投记录与再投资基线；导入会覆盖当前全部数据（有二次确认）
- 清空全部数据（二次确认）
- 只上传 OCR 文字，原图不出手机；所有数据保存在 Room + 应用私有目录

## 安装（小米 15）

1. 将 `优惠券管家-v1.7.0.apk` 传到手机并点击安装（可直接覆盖 1.0.0 – 1.6.0，数据保留）。
2. 首次安装需允许「安装未知应用」；如提示风险，选择「继续安装」。
3. 首次拍照会请求相机权限；相册使用系统选择器，不需要额外授权。
4. 如果之前装过其他签名/包名的旧版本，请先卸载旧版再安装，避免签名冲突。

## 配置 DeepSeek（可选，但推荐）

1. 打开 [DeepSeek 开放平台](https://platform.deepseek.com/api_keys) 注册并创建 API Key（`sk-...`）。
2. App 首页右上角 → 设置 → 粘贴 API Key → 保存 → 测试连接。
3. 模型默认 `deepseek-flash`，一般无需修改。
4. 费用由你的 DeepSeek 账户按 token 用量直接扣取，单次识别通常约 ¥0.01–0.05；App 本身不收费、不代收。
5. 不填 Key 也能用：会使用本地 OCR + 本地规则提取，准确率略低，但不产生任何费用。

## 构建

依赖：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0、Gradle 8.9。

```bash
# Windows
set JAVA_HOME=<jdk17>
set ANDROID_HOME=<android-sdk>
gradle :app:assembleDebug
gradle :app:assembleRelease
```

`keystore.properties` 指向 `keystore/discount.jks`，release 包使用该密钥签名。若要自己发布，请替换为自己的 keystore。

> 注意：项目路径包含中文时 Kotlin/KSP 会因 `\uXXXX` 转义路径出错，请在纯英文路径下构建（例如复制到 `%TEMP%` 下的英文目录）。

## 技术栈

| 模块 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin 2.0.21、Jetpack Compose（BOM 2024.10.01）、Material 3 |
| 架构 | 单 Activity + Navigation Compose + AndroidViewModel + Repository |
| 数据库 | Room 2.6.1（KSP） |
| OCR | Google ML Kit `text-recognition-chinese` 16.0.1（bundled，离线可用） |
| 图片 | Coil 2.7.0；导入时按最长边 2400px 压缩并修正 EXIF 方向 |
| 大模型 | DeepSeek `POST https://api.deepseek.com/chat/completions`，JSON Output，可关闭 thinking |
| 密钥 | Android Keystore AES-256-GCM |
| 最低版本 | minSdk 26 / targetSdk 35 |

## 项目结构

```
app/src/main/java/com/discount/coupon/
├── MainActivity.kt              # 入口，edge-to-edge
├── DiscountApp.kt               # Application + AppContainer
├── data/                        # Coupon 实体、Room DAO/DB、Repository、设置存储
├── ocr/                         # ML Kit OCR、本地规则提取
├── ai/                          # DeepSeek 客户端、提取结果模型
├── util/                        # 图片、日期、Keystore 加密、SavingStats 曲线统计
└── ui/
    ├── AppNav.kt                # 路由
    ├── AppViewModel.kt          # 列表/筛选/统计/状态变更
    ├── AddViewModel.kt          # 识别流程与表单
    ├── SettingsViewModel.kt     # 设置、统计、清空、U 盘备份导入导出
    ├── FundCatalog.kt           # 内置基金目录
    ├── theme/
    ├── components/
    └── screens/                 # 首页、添加/编辑、详情、设置、补录明细、基金专区/详情、省钱曲线
```

## 数据模型

`coupons` 表：`id, platform, title, amount, threshold, expireAt, status, imagePath, note, ocrText, createdAt, updatedAt, usedAt`。

`manual_savings` 表（v2 新增）：`id, amount, note, createdAt`。

`fund_settings` 表（v4 新增）：`id, baseline`，保存启用基金同步时的累计已省基线；再投资金额 = 当前累计已省 − 基线（不小于 0）。

`fund_actuals` 表（v5 新增）：`code, amount, updatedAt`，保存每只基金累计的实际投资金额。

`fund_investments` 表（v6 新增）：`id, code, amount, createdAt`，保存每次基金投资的金额与时间；升级时会把 v5 的累计实投金额转为一条历史记录，之后每次「投资」累加实际投资额并新增一条记录。1.6.0 起每笔记录可修改/删除，实际投资额按该基金全部记录重新求和。

数据库版本 6，通过 `MIGRATION_1_2`、`MIGRATION_2_3`、`MIGRATION_3_4`、`MIGRATION_4_5`、`MIGRATION_5_6` 原地升级（1.6.0 / 1.7.0 未改动表结构）。

图片保存在 `filesDir/coupons/IMG_*.jpg`；删除优惠券或清空数据时同步删除。

## 测试

- `LocalExtractorTest`：满减、立减、门槛、日期、金额格式等 7 个单元测试。
- `CouponRepositoryTest`：Room 金额汇总、状态流转、过期自动归档、手动补录、再投资基线同步、基金逐笔投资累加与记录、修改/删除重算与禁止超投、导入导出往返 8 个 Robolectric 测试。
- `SavingStatsTest`：曲线日曲线、7 天/15 天分桶对齐与过期券排除 4 个单元测试。
- `HomeUiTest`：Compose 首页、基金专区/基金详情、省钱曲线、添加页冒烟测试 4 个（Robolectric + native graphics）。
- 共 23 个测试，运行 `gradle :app:testReleaseUnitTest` 验证。

## 说明

- 深色模式跟随系统（未单独做开关）。
- 无账号与云同步；卸载 App 会删除全部本地数据。
- 导入备份会覆盖当前全部数据，请先导出留存。

## 基金净值自动同步（新增）

本次新增天天基金历史净值数据接入：`TiantianFundClient` 请求东方财富/天天基金历史净值网页接口，`FundNav` 与 `FundNavDao` 将每日净值写入 Room（数据库 v7），`FundNavSyncWorker` 通过 WorkManager 约每 24 小时在有网络时同步，并支持基金专区手动刷新。基金专区展示最新单位净值、日涨跌幅、净值日期及近 30 条折线；基金详情展示近 60 条走势和最近 5 条历史记录。现有基金清单加入场内 ETF 示例 510300。

注意：该数据源为天天基金网页数据接口，并非承诺稳定的第三方开放 API；可能限流或调整。当前获取的是历史/已披露净值，不是盘中实时估算，也不是 ETF 实时成交价。WorkManager 受 Android 省电和网络调度影响，不保证固定时间执行。首次打开后可在基金专区手动刷新。请查看 `基金净值自动同步与数据可视化说明.md`。
