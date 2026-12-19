# 优惠券管家 v1.8.0 UI 改版说明

## 本次改动
- 保留原有桌面启动图标资源、applicationId（com.discount.coupon）和数据库结构。
- 版本号升级为 versionCode 9 / versionName 1.8.0。
- 全局浅色主题调整为青绿色主色、冷白背景和更清晰的文字对比。
- 首页累计省钱主卡片调整为青绿渐变。
- 首页新增近 7 天省钱趋势迷你折线图，统计来源为已使用优惠券和手动补录，点击进入原有省钱曲线页面。
- OCR、DeepSeek、优惠券状态、基金记录、提醒及备份业务代码未主动改动。

## 构建说明
本次工作环境没有安装 Android SDK / Android Build Tools / Gradle，因此没有在此环境完成 APK 编译或设备运行测试。
请使用 Android Studio 打开本项目，配置 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0 后构建。

项目原始 ZIP 中的 keystore.properties、keystore/discount.jks 和 local.properties 含签名凭据或本机路径，本次分享包未复制这些文件。
如果需要生成可覆盖安装在现有正式版之上的 APK，请在本机保留原始签名文件，并将原始 keystore.properties 与 keystore/discount.jks 放回项目；不要把签名文件分享给他人。
