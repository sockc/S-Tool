## V1.8.16 锁屏状态栏同步与电量数字增强

- OxygenOS 16 锁屏电池使用原生 keyguard 模型，同步桌面与控制中心的电池样式、大小、内部电量及颜色设置。双卡堆叠在 HOME 和 KEYGUARD 使用同一 80% 尺寸及原有空位处理；仅对同一位置、同一容器内的双卡生效，其他位置维持原厂。
- 0–100% 电量均采用不跨填充分色的高对比描边数字（包括 47%、51% 等接近填充中线的情况），保留电量填充、充电与低电量颜色；预览和运行使用同一绘制逻辑。
- 继续使用原配置键和原厂回退，不触碰锁屏时钟、指纹、AOD、媒体或其他业务。已用 CPH2747 ROM 的 DEX 确认 keyguard / KEYGUARD 入口；实际锁屏布局与壁纸色彩效果仍需真机验证。

## V1.8.15 电池样式扩展与双卡信号缩小

- 保留旧样式编号，新增细边框、双层胶囊、斜格能量条、圆角方形、极简数字、虚线圆环、反向填充，共 16 个选项（含原厂）。
- 紧凑 4:3 样式卡片、内部百分比开关置顶、双行时钟与双卡预览；窄屏三列、宽屏四列。
- HOME 双卡堆叠的绘图和固定尺寸缩至原来的 80%，保持等比，单卡/其他原厂图标不变；无需更改用户开关。
- 保留原厂回退、原有作用域，以及媒体、运营商、农历等现有功能。实机效果待验证。

## V1.8.14 一加状态栏与通知中心增强

- 新增电池图标独立设置，原厂默认及八种自定义样式，支持内部电量数字、实时预览、80–120% 大小以及充电、低电量、省电颜色。
- 仅适用于 OxygenOS 16 的桌面和控制中心电池视图。锁屏及其他系统版本维持原厂；默认不修改电池，保存后重启 SystemUI 生效。
- 保留运营商、农历、双卡堆叠、双行时钟和通知中心音乐卡片恢复开关。双卡间距、双行时间与媒体恢复已在用户 CPH2747 实机验证；新电池样式待真机验证。

## V1.4.5 Google 信息企业短信识别（原生列表实验支持）

- 应用增强新增“短信智能识别”开关，默认开启；Google 信息已列在 LSPosed 作用域中。
- 只分析 Google 信息**当前可见的传统 Android RecyclerView + TextView 会话行**，不读取短信数据库、不申请短信权限、不上传短信内容。
- 使用精确官方客服号码映射，或从预览文本的【企业署名】识别名称，按发件号码缓存到 Google 信息本地数据；推断署名不视为身份认证。
- S-Tool“管理号码备注”提供号码→名称手动覆盖（留空删除），仅向 Google 信息进程提供本地备注，重启 Google 信息后更新。
- 打开或滚动历史会话列表时逐屏处理；不批量访问全部历史短信。详情内原始号码不变。
- **限制：** Google 信息部分版本使用 Jetpack Compose 绘制列表，可能没有传统 TextView 行；这类版本本次不会修改页面。禁用开关后重启 Google 信息即可恢复原显示。
- 不 Hook 短信收发、通讯录、数据库或核心数据绑定，避免影响验证码模块和正常收发短信。
- ConfigProvider 协议提升至 v9。

# S Tool

S Tool 是一个基于 LSPosed / libxposed 的 Android 功能增强与隐私工具集合。

## V1.4.4 通用开屏广告跳过

V1.4.4 新增按 App 选择的 **通用开屏广告跳过**。设计原则是 UI-only：不 Hook 广告 SDK、不改 App 启动状态机、不短路广告加载/回调。

### 工作方式

- 仅在目标 App 进程冷启动后的前 **10 秒**工作。
- 扫描 Activity 已显示的 View 树，最多检查 500 个节点。
- 综合以下信号进行严格评分：
  - “跳过 / 跳过广告 / 关闭广告 / Skip / Skip Ad”等文字。
  - 倒计时形式，如“5 秒后跳过 / 跳过 5s”。
  - resource-id 中的 skip / ad_close / close_ad 等语义。
  - Activity / 父级 View 类名中的 splash / advert / adview 等广告上下文。
  - 候选控件在屏幕边缘的位置。
  - 是否存在真实 clickable View/父容器。
- 默认阈值 **85 分**；未达到阈值不点击。
- 每次进程冷启动最多成功点击 **1 次**。
- 只调用目标 View 的原生 `performClick()`，不模拟屏幕坐标。
- 登录、引导、教程、权限等上下文会降权，降低误点风险。

### App 选择与 Scope

“通用功能 → 通用开屏广告跳过”复用现有任意 App 选择器：

- 已选择 App 默认置顶。
- 支持搜索、系统 App 开关、批量选择。
- 缺少 LSPosed Scope 时直接发起原生作用域请求。
- 已在 Scope 的 App 不重复申请。

### 诊断

成功跳过只记录非敏感诊断：

- 今日成功次数
- 最近成功时间
- 最后一次候选评分

不记录广告内容、按钮文字或用户界面正文。

ConfigProvider 协议升级到 v8。

## V1.4.3.3 高德搜索白名单

V1.4.3.3 继续收紧高德首页，仅保留：

- 地图本体
- 搜索框
- 图层
- 定位
- 路线

新增处理：

- 修复 V1.4.3.2 可能把搜索框所在父容器误隐藏的问题。
- 底部导航识别增加高度与结构约束，避免把“搜索框 + 底栏”的共同父容器整块隐藏。
- 增加搜索框硬保护：任何待隐藏 View/容器只要包含搜索标记就拒绝隐藏。
- 隐藏顶部“题题有奖励 / 奖金天天见”等运营条。
- 隐藏扫街榜、更多及非白名单首页浮层。
- 隐藏下方 3D 球等非白名单小型浮层。
- 明确保留“图层 / 定位 / 路线”控件。
- 上拉首页仍保留搜索分支，其余工具宫格、频道与推荐内容继续隐藏。

高德启动链仍保持 V1.4.3.2 的 UI-only 安全策略，不恢复任何开屏状态 Hook。

## V1.4.3.2 高德极简首页

V1.4.3.2 将高德模块改成 **UI-only** 模式：不再修改高德开屏/启动状态机，优先保证正常进入 App。

### 极简首页

开启“极简首页”后，目标是只保留：

- 地图本体
- 原生搜索框及搜索能力
- 定位、图层等基础地图控件

首页净化包括：

- 隐藏右侧“扫街榜”入口。
- 隐藏右侧“更多”入口。
- 隐藏整条底部导航，包括“首页 / 对话 / 打车 / 未登录”等。
- 上拉首页面板时，以搜索框为唯一保留分支；识别到工具宫格、频道栏或推荐内容后，收起同一首页面板中的其它内容。
- 搜索结果、地点搜索、路线搜索等真正的搜索流程不作为首页推荐内容处理。

### 广告跳过安全策略

“广告跳过”改为实验性功能，并且升级到本版时会自动关闭一次。

即使手动开启，也只会在 Activity 已显示后寻找可见的“跳过/关闭广告”按钮并执行点击；不会再 Hook：

- `BootBizDataPreloaderImpl.canShowSplash()`
- `SplashScreenServiceImpl`
- `u96 / za6`
- 高德开屏 finish/callback/state 方法

因此 V1.4.3.2 不再通过 S Tool 改变高德启动状态机。

### 配置迁移

首次升级到 V1.4.3.2：

- 自动开启 `gaode.minimal_home`。
- 自动关闭 `gaode.ad_skip`。
- 删除旧的 `gaode.explore_local / gaode.bottom_tabs / gaode.float_badges` 保存值。
- ConfigProvider 协议升级到 v7。

## V1.4.3.1 高德开屏紧急修复

V1.4.3.1 修复部分高德版本在 V1.4.3 中停留开屏、进程不崩溃但无法进入首页的问题。

### 启动链修复

- 不再直接吞掉 `SplashScreenServiceImpl.fetchRealTime()`。
- 不再强改 `isSplashShowing()` / `isContinueLaunchMaskViewShowing()`。
- 不再直接吞掉 `showSplashMaskView()`。
- 不再拦截开屏 AJX linkage getter。
- 17.x 继续使用 `BootBizDataPreloaderImpl.canShowSplash() = false`，让高德自己的状态机走无广告收尾分支。
- 16.x 新增 `u96.g(int,String)` / `za6.g(int,String)` 兼容：原方法先正常执行，再仅把返回对象中的 finish-reason 字段调整为 NO_SPLASH。
- 只观察 `com.autonavi.minimap.g.e(...)` 是否真正进入开屏收尾，不修改其行为。

原则改为：**优先改变“是否展示广告”的决策，不截断启动任务、回调或状态链。**

高德 R3 的 AJX 首页精简、底栏重排与 R2 fallback 保留不变。

## V1.4.3 高德 R3

V1.4.3 重写高德处理链路，不再把 View 文本扫描当主方案。

### 三层高德架构

1. **业务语义断源**
   - `BootBizDataPreloaderImpl.canShowSplash()` 强制返回 false，走高德自己的无开屏广告分支。
   - 屏蔽 `SplashScreenServiceImpl` 的实时开屏拉取、遮罩显示与展示状态。
   - 屏蔽高德 Banner 管理/解析、后台运营消息、开屏联动数据和搜索页模板广告入口。
   - 对 `DBanner` 保留视图层兜底。

2. **AJX 列表绑定层**
   - 监听高德 AJX 文本控件的真实 setText / setAttribute。
   - 命中“探索本地”“扫街榜”“订周末”等目标后，向上定位真实 AJX 列表 item。
   - 自动挂载该列表 adapter 的 `onBindViewHolder`，以后每个 item 绑定完成即判断并隐藏。
   - 避免依赖全页持续扫描。

3. **底部导航结构识别**
   - 识别靠近屏幕底部、包含多个已知 tab 的真实导航行。
   - 隐藏“探索 / AI对话 / 路线”后重新分配剩余 tab 宽度。
   - 不再仅依赖单个 TextView 的父级猜测。

旧版 R2 的 View 指纹和文字扫描继续保留作为 fallback，避免高德版本漂移后完全失效。

### 设计参考

Gaode R3 的架构参考了开源项目 **ldxm666/MapAdKiller** 对高德 16.23 / 17.00 的公开逆向分析与验证结论。S Tool 未直接复制其 GPL-3.0-or-later 源码，而是基于公开的类/方法事实和处理思路重新实现，以保持 S Tool 自身代码结构独立。

## V1.4.2 验证码 V2 · 高德 R2 · 游戏助手 R2

V1.4.2 继续收紧 V1.4.1 modern libxposed 迁移后的稳定性，并重点修复三个已经确认的实际问题。

### 验证码自动复制 V2

验证码改为双通道：

1. **NotificationListenerService 主通道**
   - 不再依赖 Google 信息内部实现。
   - 可处理普通短信通知、RCS 通知以及其它 App 的验证码通知。
   - 第一次使用需要在系统中授予 S Tool “通知使用权”。

2. **Google 信息 Hook 备用通道**
   - 原 SMS_RECEIVED / SMS_DELIVER / ContentObserver 逻辑继续保留。
   - 即使通知监听暂不可用，仍有原链路兜底。

两条通道共用去重逻辑，2 分钟内相同验证码不会重复复制。

验证码识别新增：
- 中文：验证码、校验码、动态码、安全码等。
- 英文：verification code、security code、passcode、OTP、one-time password 等。
- 4–8 位数字。
- 形如 123-456 的分组数字。
- 在明确验证码关键词附近出现的数字字母混合码。

日志继续只记录脱敏信息，不记录验证码正文。

### 高德地图 R2

旧版单纯依赖 TextView 文字扫描的方式保留为 fallback，同时新增：

- Activity 名称
- View 真实类名
- resource-id / resourceName
- 父级 View 链
- 底部区域 / 右侧区域候选识别
- resource-id / 类名辅助匹配

命中关键 UI 时会输出 `R2 fingerprint` 日志。根据当前高德版本的真实 fingerprint，可以继续把“探索本地 / AI 对话 / 路线 / 扫街榜 / 订周末”等规则收紧到具体组件，而不是长期依赖文字猜测。

### OPPO / ColorOS 游戏助手 R2

修复一个确定存在的执行时机问题：

旧版：
```
SMainHook -> Application.attach -> OplusGameHook
                             -> 再 Hook Application.attach
```

第二层 attach Hook 很可能错过当前 attach，因此 MMKV Hook 根本没有安装。

V1.4.2 改为：
```
SMainHook -> OplusGameHook -> 直接尝试 MMKV
                         -> 未就绪时 Application.onCreate 重试
```

同时支持：
- `com.oplus.games`
- `com.coloros.gamespaceui`
- `com.coloros.gamespace`

并对包含 game / automation / assistant / black 的 MMKV key 输出诊断 key 名，不记录配置值，方便适配新版 ColorOS / OxygenOS。

### 应用增强 Scope 状态

应用增强卡片现在显示真实 LSPosed Scope 状态：

- `Scope ✓`
- `待 Scope（点此申请）`
- `Scope 服务未连接`

缺少 Scope 时可直接点击状态文字，调用 LSPosed 原生 Scope Request，不再手动进入管理器勾选。

### modern 时机清理

除游戏助手外，Airvoy 也移除了 late `Application.attach` 二次 Hook，改为直接跟踪目标 App 的 Activity.onResume / onDestroy，避免同类时机问题。

## 构建

- JDK 17
- Gradle 8.2
- Android SDK 36
- targetSdk 34
- libxposed API 101

本地调试：

```bash
gradle clean assembleDebug
```

## Release 签名

仓库不保存任何签名文件或密码。

GitHub Debug/Release 稳定签名使用：

- `SIGNING_KEY_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## 安全说明

验证码正文、短信正文、设备标识和其它敏感内容不应写入日志或提交到公开仓库。

## 版本

当前开发版本：V1.4.4


### 1.4.6 营销弹窗关闭（待实机验证）
- 应用增强 → 哈啰：独立选择首页营销、红包优惠券、顺风车、借钱推广（借钱默认关闭）。哈啰专项总开关默认关闭。
- 通用功能 → 通用营销弹窗关闭：独立于开屏广告跳过，默认关闭且需逐 App 选择。哈啰优先使用专项分类配置，避免通用规则覆盖专项关闭的类别。
- 通过原生关闭控件处理 Dialog、PopupWindow、应用内明确浮层，不修改网络、广告 SDK、支付或订单业务。图像型弹窗缺少可靠标识时不操作；普通首页推广卡片尚不隐藏。
- 授予 LSPosed 作用域后彻底结束目标 App 进程再打开。日志标签 S-Tool/MarketingPopup；不打印页面文字、账号及订单数据。
- 规则自检：`bash tools/test-marketing-popup.sh`（JDK 17，无 Android SDK 依赖）。


## V1.4.7 TikTok 推荐流过滤（实机待验）
- TikTok 独立配置：保留原 SIM、登录处理，新增赞助视频、付费推广、预加载广告列表过滤；Shop、直播、图文过滤默认关闭。
- 仅国际版主进程，按实际存在的 FeedItemList getter/setter 签名安装；保留正常视频、原始顺序、原列表和分页元数据，不更改单个视频广告标记。没有兼容入口则保留原内容。
- 参考模型分析：https://github.com/niposch/revanced-tiktok-patches/blob/main/research/NOTES.md ，独立编写 LSPosed Java 反射实现。
- 已补充可识别的 ConvertHelper 响应转换及同一字段一致性更新；其他直接字段路径、启动全屏广告尚未覆盖，动态插入广告、推荐关注卡片及 UI 自动跳过；全广告批次为空时实际翻页待验证。关闭对应开关并重启 TikTok 即恢复。
- JVM 自检：gradle :app:verifyTiktokFeedPolicy；日志 S-Tool/TikTokFeed，不打印视频、账号或请求内容。


## V1.4.8 稳定性与去广告优化

- 公共 Hook：同一 Member 一个底层 interceptor，回调按注册顺序进入、反序退出；失败回调恢复参数数组、返回值和异常状态，原目标异常保留。回调直接修改对象内部状态不可自动撤销。
- 淘宝、应用宝：冷/热启动有界扫描，原生跳过，去掉“跳转”误匹配及父子重复点击；只在明确广告上下文或已知广告资源名下操作。未匹配的广告保留原流程。
- 通用开屏、哈啰营销弹窗：共享点击去重，区分原生点击请求和控件消失；控件消失不保证服务端计时已取消。哈啰已知图片弹窗特征及延迟检测增强。
- TikTok：非空 RawAd 不再直接等于广告；确认广告 ID 或原生标记后过滤。主列表全命中时保留原批次，防止未经实机验证的空批次破坏分页。
- ConfigProvider v10：按 Binder UID 关联的包名过滤应用专属键及通用应用选择键，配置文件及已有开关不迁移、不重置。新增本地运行计数（请求、控件消失、列表移除、回退及兼容检测），不含页面文本和账号数据。
- 集中 JVM 策略测试及 Android CI。LSPosed 实机验证仍需在淘宝、TikTok、哈啰等目标版本进行。
- 未增加未知混淆类的强制调用、网络拦截、视频自动上滑、首页普通推广卡片删除；避免未经实机验证的破坏性适配。


## V1.4.9 通用通知引导屏蔽
- 通用功能 → 通用通知引导屏蔽：总开关及逐 App 选择默认关闭，原有设置不变。
- 复用营销弹窗 UI 扫描器，仅对明确通知/推送开启引导、明确开启按钮及安全拒绝控件组合执行原生点击；优先不再提醒、暂不开启，再考虑明确关闭。
- 支持 Dialog、PopupWindow、内嵌浮层和已识别的通知引导横幅，不在普通页面任意隐藏视图，不调用权限 API，不改通知权限、通知渠道及正常消息，不阻断手动打开系统设置。
- 拒绝定位、相机、通知访问、支付、订单、验证码等混合敏感提示，未知绘制/纯图片不操作。实际控件消失与点击请求分别统计。
- 修改配置后强制停止目标 App 再打开；需处于 LSPosed 作用域。具体 App 版本实机待验证。


## V1.5.0 首页与应用管理重设计
- 蓝白概览、应用、统计、设置四页；应用图标来自已安装包，启用数量从真实配置计算。已配置与 Scope 状态分开显示。
- 所有已安装且至少一项能力启用的应用优先排序；支持名称、包名搜索及系统应用筛选。保留专项设置和通用逐应用选择。
- 本地统计按今日事件计算；请求、确认控件消失、过滤列表条目、回退独立记录。不增加广告规则或改变已有配置。
- 自动化测试只验证配置计数/排序与原有策略，真实设备布局及交互仍需验收。


## V1.5.1 应用断网（Root 防火墙）
- 首页、设置及应用详情新增独立入口。不使用 VPN，不需要目标 App 的 LSPosed Scope。Root 授权仅在此页面检查/操作时请求。
- IPv4/IPv6 filter OUTPUT 按唯一应用 UID 拒绝本机出站 IP 流量；仅操作带 S_TOOL_APP_BLOCK_V1 标记的精确规则，不刷新全表、不修改代理策略路由。双栈检查、失败回滚、恢复联网、独立恢复双栈及异常状态提示。
- 默认排除系统/更新系统/共享 UID 和模块自身应用。应用卸载广播尽力清理，打开页面重新核对归属。若 S-Tool 被强制停止，卸载清理广播可能无法送达；卸载模块前请先解除全部断网，必要时重启设备。重启后不会自动应用旧 UID 规则。
- 规则确认不等于实测流量验证；独立 UID/系统代发/Unix socket 代理、第三方防火墙重排、内核不支持 owner match、Root 网络命名空间等可能影响实际效果。现有代理规则保持原样，但组合兼容性需实机验证。第一版只提供全部 IP 网络断开，不分别控制 Wi-Fi/移动数据。


## V1.5.2 APP 配置中心
- 首页应用图标与应用表直接打开单 App 详情，无功能目录二次跳转。专项、通用去广告、隐私保护、网络控制均在当前页操作；保留 Google 信息号码备注和通知监听入口。
- 共用专项写入须确认；全局门关闭时明确提示并确认恢复全局，不偷偷改变其他 App 的选择。沿用原 SharedPreferences，单 App 恢复只删除独有专项及逐 App 键；共享、全局、号码备注、Scope 和防火墙不受恢复影响。通用隐私计数对齐既有独立运行时开关（旧隐私父开关不作为运行时门）。
- 应用列表启用优先、功能名称、筛选、搜索和滚动状态；断网状态标记为上次规则核对，不保证实时网络可达。应用详情主动核对 Root 防火墙，使用已有 UID 校验和双栈回滚。重启需确认、Root、当前用户独立非系统应用和可启动 Activity。配置立即保存，Hook 仍需重启目标进程。
- Scope 自动检查与申请，不自动移除。移除应用表底部重复的专项配置卡片；批量配置和通用功能按项选择保留。


## V1.5.3 通用广告引擎实验阶段
- 三个逐 APP 默认关闭的能力：AdMob 原生横幅隐藏、激励广告真实回调后关闭、SDK 诊断。沿用原有配置和作用域隔离，Airvoy 专项不改且新引擎不在 Airvoy 启动。
- AdMob 动态观察具体 load callback、show 与真实 OnUserEarnedRewardListener；同一 SDK 广告 Activity、明确唯一关闭控件、一次原生点击及结果核对。重叠会话、重复监听器、无法匹配、过期和异常均不自动关闭。普通通用开屏/营销/通知扫描在已识别会话期间暂停；不保证未知 SDK 或旧专项 Hook 的隔离。
- AdMob / Pangle / GDT / KS / MAX / Unity / ironSource / 百度类存在性检测；仅 AdMob 有实验性运行时适配，检测不等于兼容。奖励回调不代表服务器到账。
- 未实现：其他 SDK 的实际关闭适配、推广页二次关闭、自动商店跳转/下载拦截、通用信息流/全屏插页/域名及 WebView 过滤。无可靠区分用户主动操作的证据时不拦截。所有新增能力需实机验收；不伪造奖励、改变倒计时或拦截验证。


## V1.5.4 广告生命周期优化（实验）
- 广告及回调身份表改用有上限的弱引用，避免强持有大量历史回调；不淘汰仍存活的对象。回调复用仍保守拒绝自动关闭。AdMob 支持奖励回调早于窗口绑定的情况，暂停 Activity 不再作为可点击窗口。
- 按 MAX 官方 Android 激励接口观察 onAdDisplayed / onUserRewarded / onAdHidden；只接受真实 REWARDED 格式、同一广告和已观察监听器。仅诊断与普通扫描保护，不自动关闭 MAX；检测到 MAX 时保守禁用 AdMob 自动关闭，避免聚合会话冲突。
- 原生横幅增加 MAX BANNER/MREC/LEADER 实验适配；AdMob 横幅在 attach 或有限重试时处理，防止首次未挂载漏处理。只隐藏具体 SDK View，不修改广告请求或回调。
- Airvoy 保持不变。新增能力仍默认关闭且沿用原有逐应用开关；未实机验证。商店/下载拦截、通用域名/信息流等未实现。MAX 参考：https://support.applovin.com/en/max/android/ad-formats/rewarded-ads ；Google 参考：https://developers.google.com/admob/android/banner 。


## V1.5.5 精确 WebView 过滤与穿山甲诊断（实验）
- 逐 APP 新增默认关闭 WebView 广告脚本过滤。只处理官方 Google Publisher Tag / AdSense 五个精确 HTTPS 主机与路径组合，GET 非主框架且已观察同一页面 referrer。保留 APP 原始拦截结果；不修改 DNS、代理、Cookie、主导航、下载或支付请求。检测到目录内原生广告 SDK 时停用此过滤；第三方 WebViewClient、无 referrer、未匹配生命周期均回退。仅限 WebView，不是全局域名封锁。
- 穿山甲 TTRewardVideoAd 实验观察：从 getAdManager / createAdNative / loadRewardVideoAd 获取实际对象与已注册监听器，统计 onAdShow、有效基础奖励 onRewardArrived、onAdClose；不改回调及奖励；同一对象绑定，复用冲突回退。仅诊断和普通扫描保护，不自动关闭。PAG 国际版仍仅检测。
- 检测到任一其他已知 SDK 时保守停止 AdMob 自动关闭。Airvoy 专项及原防火墙保持不变。优量汇、快手仍仅检测；自动下载、商店跳转、通用插页和信息流暂未实现。未完成真实设备兼容验证。
- 参考 Android WebViewClient 官方文档：https://developer.android.com/reference/android/webkit/WebViewClient ；Google 官方广告脚本：https://developers.google.com/publisher-ads-audits/reference/audits/loads-ad-tag-over-https ；穿山甲官方激励视频文档：https://www.csjdeveloper.com/supportcenter/5399 。


## V1.5.6 国内广告 SDK 生命周期诊断（实验）
- 优量汇 RewardVideoAD 构造参数中已注册监听器，观察 onADShow / onReward(Map) / onADClose / onADClick。快手 KsAdSDK / KsLoadManager / KsRewardVideoAd 动态观察 onVideoPlayStart / onRewardVerify / onPageDismiss / onAdClicked。只接受具体 SDK 接口和唯一监听器绑定；未知版本、重复及跨对象复用不推断奖励。回调不读取奖励 Map 内容，不修改原始结果。快手再次观看、深度奖励等分阶段回调未适配。
- 新增弱身份绑定测试及分 SDK 会话保护；诊断详情集中在 APP 激励广告配置页，不再默认展开全部八类 SDK。明确广告点击仅计数，不判定为商店跳转或下载。
- 仍为实验性：无设备验证；国内 SDK 不自动关闭；自动下载/商店跳转、通用插页/信息流、二次推广页拦截仍未完成。Airvoy 源码、原功能开关和防火墙不变。


## V1.5.7 普通广告净化（实验）
- 原有逐 APP 横幅开关扩展优量汇 UnifiedBannerView.loadAD 和 Pangle 国际 PAGBannerAd.load / getBannerView 精确控件；不移除父容器、不修改广告请求或回调。穿山甲 TT 原生信息流、快手横幅未适配。
- 新增默认关闭的 AdMob 普通插页/App Open 关闭开关，支持冷启动与热启动所展示的 App Open 广告。通过真实 SDK load/show 与 FullScreenContentCallback、独立会话、新 AdActivity、明确原生关闭按钮和原始退出回调确认；不伪造回调，不跳过倒计时，不处理激励广告。发现其他已知 SDK 则停用此自动关闭；回调复用、窗口切换和冲突保守回退。新版 SDK 接口、没有显式原生按钮的 WebView 广告尚不支持。
- 保留 Airvoy、断网及原配置。原有横幅开关已开启的 APP 会获得新增适配；关闭该开关可停用。自动商店跳转、下载保护、二次推广页和通用信息流暂未实现。全部新增适配需实机测试。
- 参考：https://developers.google.com/admob/android/interstitial ；https://developers.google.com/admob/android/app-open ；https://www.pangleglobal.com/integration/android-banner-ads-sdk 。


## V1.5.8 普通广告自动跳转保护（实验）
- 新增默认关闭的逐 APP 开关：已确认普通 AdMob 全屏会话、同一 SDK AdActivity、SDK 自己的 WebViewClient、主框架 GET 自动重定向、无手势、无已观察触摸/键盘输入、无激励会话且无启用的无障碍服务时，取消精确 Google Play 商品链接及严格 HTTPS 直接 APK 路径。只在 API 24+ 的 WebResourceRequest 回调中处理，不拦截普通 APP 页面、用户主动点击、系统安装、DownloadManager、原生外部 Intent 或未知跳转；不保证所有自动下载被阻止。独立于普通广告自动关闭开关。
- 普通广告自动关闭使用单个有界重试任务，退出、暂停、用户输入、会话结束后取消；无障碍启用时放弃自动点击。广告跳转单独统计，不计入已关闭广告数量。不读取或保存链接、包名、奖励内容。
- Airvoy 及既有配置、防火墙保持不变。二次推广页、通用信息流、更多国内横幅及原生跳转/下载仍未实现；新增能力未实机验证。
- 参考：https://developer.android.com/reference/android/webkit/WebViewClient ；https://developer.android.com/distribute/marketing-tools/linking-to-google-play 。


## V1.5.9 普通广告快捷配置与原生广告隐藏（实验）
- 单 APP 一键开启或关闭七项普通通用广告能力；一次写入，确认后才启用必要全局开关，不修改其他 APP 的选择。激励广告、SDK 诊断、通知引导、隐私、专项、断网保持独立。开启全局开关可能恢复其他已选 APP 的功能，界面有明确提示。Airvoy 不参与快捷配置。
- 新增默认关闭的原生信息流广告隐藏：仅识别 AdMob Legacy NativeAdView.setNativeAd 的实际绑定，隐藏 SDK 自有控件，不改列表数据、回调、广告加载结果或父容器。已知其他 SDK 混用时停用；新版 Next-gen 暂不适配；激励/普通全屏会话、SDK 广告窗口和无法识别的 Activity 不处理。可能留下外部列表占位；不是通用信息流数据过滤。
- 原生广告重试单任务有界，控件 detach 后取消，弱引用不保留历史 View。尚未实机验证；二次推广页、更多国内横幅、原生 Intent/系统下载拦截及其他 SDK 信息流未实现。
- 参考：https://developers.google.com/admob/android/reference/com/google/android/gms/ads/nativead/NativeAdView ；https://developers.google.com/admob/android/next-gen/reference/com/google/android/libraries/ads/mobile/sdk/nativead/NativeAdView 。


## V1.6.0 批量去广告配置及统计整理
- 首页和应用页提供批量普通去广告入口，明确选中最多 40 个已安装非系统 APP，默认不选中；一次提交七项普通通用配置。必要的全局开关须确认；Scope 另行确认申请，不主动移除。Airvoy、系统应用、激励、隐私、专项、通知及断网配置不参与批量。
- 设置页按普通功能、激励/诊断、隐私分组；首页广告快捷入口、统计页 SDK 事件单独展示。使用单次偏好快照读取 SDK 统计，避免反复读取；同一次首页刷新复用处理事件列表。SDK 事件与实际屏蔽计数独立，不能推断奖励到账。
- 保留 V1.5.9 原有广告适配，不宣称新增 SDK 实机兼容。二次推广页、国内更多横幅/信息流、原生 Intent 与系统下载拦截未实现；需要真实设备验证。


## V1.6.1 广告引擎稳定性与诊断
- 通用开屏、营销及通知扫描单独启用时也启动已知 SDK 激励生命周期保护；未知 AdMob 全屏窗口保守禁止通用自动关闭，已绑定的普通广告仍通过自己的会话处理。不能保证未知 SDK、动态加载 SDK 或旧专项 Hook 完全隔离。
- 激励关闭及原生横幅使用单一有界任务，取消暂停/移除后的待执行重试；激励窗口触摸、键盘及无障碍启用时停止自动点击。奖励回调和正常 SDK 流程不变。
- 接口状态区分当日与历史记录；应用详情明确配置、Scope、注入、接口匹配及今日处理记录。历史统计不删除，旧兼容标签不冒充今日匹配。
- 新增纯策略回归，Airvoy 与原有用户开关保持不变。动态加载兼容、二次推广、更多国内 SDK 尚未实现；未实机验证。


## V1.6.2 广告运行效率与延迟 SDK 检测
- 统计事件每批最多32项、每进程待发送最多256个事件键，批量 IPC 及单次偏好编辑；旧单事件接口保留。服务端整批验证调用 UID 所属包、事件白名单、数量和重复键；不重试不确定的 IPC，进程退出前尚未发送的统计仍可能丢失。配置及统计不增加 URL、账号或奖励内容。
- Application.attach 核对实际包名；统计队列拒绝跨包重绑定。多进程各自观察、按包汇总，仍未做实机多进程压力测试。
- 已选广告能力在原应用类加载器内最多三次间隔十秒以上的前台补充 SDK 探测；WebView 在重新设置客户端时有限补探测。发现新 SDK 后保守暂停该进程的通用广告扫描、自动全屏关闭、横幅/原生信息流隐藏及跳转保护，或 WebView 过滤，不动态重装 Hook；未覆盖其他动态类加载器，需重启重新识别。保持 Airvoy 与原开关不变。
- 新增策略测试；未实机验收，热启动通用识别、二次推广及更多国内 SDK 未新增。


## V1.6.3 热启动开屏识别（实验）
- 原有通用开屏开关增加热启动：主进程所有已观察 Activity 停止至少15秒后，前台5秒内，只在本包明确命名的开屏广告 Activity、唯一明确原生关闭控件及精确资源名匹配时尝试一次。普通页面、倒计时、激励会话、无障碍、用户操作、模糊控件均不处理。单重试任务，暂停取消。
- 淘宝及联通冷/热专项优先分别判断；应用宝原专项优先。现有通用开屏已开启的 APP 获得实验热启动适配，关闭原开关可停用。Airvoy 不启用新增热启动适配，专项代码不变。
- 新增热启动确认、会话保护、控件不明确计数。未实机验证；非独立广告Activity的热启动、动态SDK重装、国内更多SDK及二次推广页未实现。


## V1.6.4 广告扫描资源与关闭结果修正
- 通用冷启动扫描改为前台单任务，进程启动十秒及最多40次扫描，暂停/销毁/用户输入立即取消；不再安装布局监听和预排队11次扫描。模糊多个控件、扫描树截断时不点击；不确定点击结果不重试。无障碍开启时不处理。
- 营销 Dialog/PopupWindow 单个有界重试任务，同一窗口重开时替换，dismiss 取消，最多32个同时观察窗口。普通全屏会话保护。
- 通用原生点击核对主线程、附着及可见区域；热启动仅在广告 Activity 确实结束时计入确认，不再以按钮消失单独判定。此为保守统计，可能漏记合法关闭。
- 原有配置、专项源码及 Airvoy 保留。二次推广页、国内额外SDK、原生下载拦截未新增；真实设备效果及性能未测量。


## V1.6.5 普通广告跳转诊断与配置精简
- 沿用广告自动跳转保护开关，在已经确认的 AdMob 普通全屏会话中观察 Activity.startActivityForResult 的三参数公开接口。仅隐式 ACTION_VIEW、严格商店或 HTTPS APK 地址，正常原始调用返回后记录类型；未拦截原生 Intent，不保存地址、包名或下载内容，不推断实际启动、下载、安装成功。关闭尝试后的调用单列，不代表已确认二次推广页。其他调用路径、显式组件、selector、混合SDK、激励或不明确会话不处理。
- 应用配置普通广告区仅展示已选项的简要当日统计，完整统计集中到独立详情；复用单次统计快照，SDK 摘要统一。原有开关及 Airvoy 不变。
- 二次推广页自动关闭、更多国内SDK净化和系统下载拦截未实现；实机兼容与性能未验证。


## V1.6.6 国内模板广告及统计清理（实验）
- 穿山甲 TTAdNative.loadBannerExpressAd / loadNativeExpressAd 实验适配；共享 NativeExpressAdListener 及 TTNativeExpressAd 需要从真实加载入口区分格式。监听器复用或对象身份冲突保守放弃，延迟识别 SDK 后暂停；仅 Pangle 单一已识别 SDK、完整生命周期保护时启用。仅处理 getExpressAdView 返回的广告控件，不删除父容器、不改变加载或奖励回调。沿用横幅/原生信息流开关。快手横幅、其他格式、混合 SDK 不扩展。
- 统计页新增清理旧计数和清空全部统计，二次确认，仅操作独立广告统计偏好文件，不更改功能、Scope、断网。旧计数清理保留今日数据及历史接口标签；运行中的进程仍可能提交新事件。显示键数而非实际磁盘字节。
- 配置、Airvoy 专项不变。实机未验证；二次推广页、系统下载拦截、配置备份恢复尚未实现。
- 参考：https://www.csjplatform.com/supportcenter/5405 与 https://www.csjplatform.com/supportcenter/5402 。


## V1.6.7 功能配置备份与合并恢复
- 设置页通过系统文档选择器导出/导入 S-Tool-Config/1 UTF-8 文本。只包含已注册的布尔功能开关（全局、专项、逐 APP），不含短信自定义内容、统计、运行标记、Root 防火墙、Scope 或其他应用数据。文件含应用包名及功能选择，应自行保管。
- 256 KiB、4096 项上限；拒绝未知版本、未知键、重复键及无效编码，不部分导入。恢复前预览实际变更数量及前12项；确认时重新核对变更，单次提交合并，不删除未包含配置，不自动修改 Scope。当前格式无旧版备份兼容承诺；未来格式需要显式升级支持。
- 未进行系统文件选择器及真实设备验收；快手横幅、二次推广页未新增；Airvoy 专项实现及默认配置不变。


## V1.6.8 快手模板信息流及恢复 Scope 核对（实验）
- 快手联盟仅在单一已检测 SDK、Activity 生命周期保护已安装时，观察 loadConfigFeedAd / FeedAdListener.onFeedAdLoad，处理已观察的 KsFeedAd.getFeedView(Context) 返回的 View。使用有界弱身份记录、控件与广告对象唯一绑定；冲突时不再自动处理，原生列表/父容器、广告请求及回调不改。SDK 已初始化、混合SDK、自渲染、横幅与非模板渲染路径可能不支持。沿用信息流开关，非真机兼容承诺。
- 穿山甲模板控件也新增唯一广告对象绑定检查，已为 GONE 的信息流控件不再启动重试；身份冲突仅阻止后续自动处理，不回溯恢复已隐藏的控件。恢复预览和成功后提示实际有效配置变化、待 Scope、连接未知与不可见/未安装应用；比较有效功能集合，包含全局开关间接影响。不自动申请或移除 Scope。保留所有原配置与 Airvoy 实现。
- 未实现二次推广页自动关闭、快手横幅、原生下载拦截；未实机验收。
- 快手公开 Android SDK 接入文档 §4.5：https://static.yximgs.com/udata/pkg/KS-Android-KSAdSDk/doc/4701b963d40a77bc0f45fd71d30b57da394.pdf 。


## V1.6.9 广告控件可见性归属及释放
- 横幅与信息流统一使用进程内弱身份可见性归属，仅在主线程且原始控件可见时隐藏，记录 S-Tool 自己的 VISIBLE→GONE 变更。观察 View.setVisibility 的外部调用，即使再次写入 GONE 也撤销归属。模板身份冲突、已观察到的无效绑定、控件 detach 时取消任务并仅释放仍归属 S-Tool 的隐藏状态。
- 只支持继承 View 原始 setVisibility 的控件，无法安全观察的自定义 override 或 Hook 安装失败时保守不隐藏；最多512个可见性记录。不能覆盖所有 SDK 私有可见性修改、未观察到的复用或其他 Hook 的行为；进程内 setter 观察本身有开销，尚未实测。不会恢复应用主动隐藏的控件。旧版在其他进程中已隐藏的控件无归属记录，需重启目标APP。
- 原有开关、配置、Airvoy保持不变；快手横幅、二次推广页、动态SDK重装未新增。实机待验证。


## V1.7.0 阶段性稳定性修正
- 配置桥不可用或目标包不匹配时不按默认开关注入；需重启目标应用重试，隐私和专项功能也受此保护。合法配置快照沿用原有默认规则，不改变用户设置。配置提供端一次读取偏好快照，避免同一响应混合不同时刻配置。
- 哈啰专项、通用营销和通知引导共用一个弹窗引擎分发，复用同次初始化结果（包括失败），不在非主进程记录该引擎初始化。其他专项与通用引擎仍有各自路径，未宣称全部冲突解决。
- 有界弱身份注册表改用弱引用身份哈希与 ReferenceQueue 回收，避免全表遍历；保留身份比较、容量限制和不驱逐活对象规则。首页 Scope 刷新与搜索合并，复用配置快照及应用列表，图标缓存最多96项；列表读取失败保留旧列表。
- Airvoy 专项源码、用户配置、断网规则与现有广告适配不变；配置桥失败不再默认启动包括 Airvoy 在内的专项。未新增快手横幅、二次推广页、动态 Hook 安装。自动化策略测试不是实机验收，CPU/内存及实际兼容性仍需测量。


