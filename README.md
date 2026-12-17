# A股趋势动量量化系统 Android 原生工程

## 工程说明
这是 Android Studio 原生 Kotlin + Jetpack Compose 工程。目标是生成可直接安装的APK。
本次环境没有 Android SDK/Gradle，因此交付的是完整源码工程，不是已编译APK。

## 打包APK
1. 电脑安装 Android Studio（建议较新稳定版）和 Android SDK 35。
2. Android Studio -> Open -> 选择本项目根目录。
3. 等待 Gradle Sync 完成。
4. Build -> Build Bundle(s) / APK(s) -> Build APK(s)。
5. Debug APK 通常位于 `app/build/outputs/apk/debug/app-debug.apk`。
6. 将APK传到Android手机安装。若系统提示，允许该来源安装应用。

## 远程行情配置
应用启动后，在「总览」页设置 HTTPS API 地址和可选 Token。
API格式见 `API_CONTRACT.md`。服务端可以用AKShare适配数据，也可以换成其他行情供应商。
手机端执行因子评分、回测和模拟账户逻辑；行情数据可缓存到手机本地。

## 已包含
- 五因子：趋势30%、动量25%、均线结构20%、成交量10%、低波动15%
- 远程股票列表和日线数据下载
- 本地因子评分和候选股排序
- 历史回测：净值、累计/年化收益、最大回撤、波动率、夏普
- 模拟账户和持仓
- 风险监控
- 本地缓存

## 当前版本限制（必须阅读）
- 远程行情API需要按合约部署；未绑定特定付费供应商。
- 五因子策略为研究原型；行业上限和市场指数过滤尚未在Android回测引擎中完整接入。
- 模拟账户的“按最新信号更新持仓”是收盘价估算，不是交易日真实开盘撮合；T+1约束仅在历史回测的简化逻辑中部分体现。
- 涨跌停识别使用日线近似，无法模拟封单队列、部分成交和特殊上市规则。
- 当前股票池和行业分类若缺少历史快照，会产生幸存者偏差/行业分类偏差。
- 未完整处理分红送转、配股、停牌、退市整理、历史ST和逐日涨跌幅制度变化。
- 请先用小规模样本核验数据与结果，不要把回测收益当作未来表现。
- 本工程不含券商交易接口，不执行真实买卖。

## 安全
只使用HTTPS行情API。不要关闭证书校验，不要把API密钥写死在APK。模拟交易仅用于学习研究。

## 纯手机云端编译（无需电脑）

项目已附带 GitHub Actions 工作流：`.github/workflows/android-apk.yml`。将整个项目放进 GitHub 仓库后，可在手机浏览器打开仓库的 **Actions** 页面，选择 **Build Android APK**，点击 **Run workflow**。构建完成后打开本次运行记录，在 **Artifacts** 中下载 `AShareTrendMomentum-debug-apk`，解压后安装 `app-debug.apk`。

注意：
- GitHub 账号、仓库和 Actions 的具体页面可能随界面更新而变化；仓库需要包含项目根目录下的所有文件（包括隐藏的 `.github` 文件夹）。
- 这是云端自动编译配置，不代表 APK 已经编译成功。本项目尚未在真实 Android 设备上验证；首次构建若失败，需要根据 Actions 日志修复。
- Debug APK 仅用于个人测试。安装时 Android 可能提示允许该来源安装应用，请只安装自己确认来源的 APK。
- 行情接口仍需配置可用的远程服务地址；当前模板不会自动提供行情服务器，也不应将 API Token 提交到公开仓库。
- 本应用用于学习、历史回测和模拟交易，不连接券商账户，不执行真实交易。
