<div align="center">
  <img src="docs/screenshots/icon.png" width="108" height="108" alt="开疆 App Icon" />
  <h1>开疆 · WalkOnline</h1>
  <p><b>7×24 后台静默记录你的日常行为轨迹，用脚步点亮迷雾世界 —— Android 原生离线版「一生足迹」</b></p>
  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-1.9%20%2B%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin Compose" />
    <img src="https://img.shields.io/badge/Map-osmdroid%20(Zero%20API%20Key)-0E7490" alt="Zero API Key" />
    <img src="https://img.shields.io/badge/Privacy-100%25%20Local%20SQLite-10B981" alt="100% Local" />
    <img src="https://img.shields.io/badge/Version-v2.4.0-0284C7" alt="v2.4.0" />
  </p>
</div>

---

## 软件简介

**「开疆」** 是一款专为 Android 打造的**个人日常行为轨迹记录与版图探索 App**（对标 iOS 端「一生足迹 / Fog of World」体验）：

- **完全免费、零地图 API Key、不依赖 Google Play 服务（GMS）**：国产手机（小米 / 华为 / 荣耀 / OPPO / vivo / 一加等）直接安装即可使用。
- **100% 本地隐私存储**：所有 GPS 坐标、行程记录与打卡地点全部保存在手机本地 SQLite 数据库中，绝不上传任何第三方服务器。
- **后台全天候静默记录**：一次开启、长期挂后台，支持锁屏持续记录、跨午夜 00:00 自动分天、开机自启动与防划掉自恢复。

---

## 界面预览

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/fog-map.png" width="240" alt="迷雾点亮模式" /><br />
      <b>迷雾点亮世界（Fog of World）</b><br />
      <sub>走过的每一条路自动拨开迷雾、点亮真实地图</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/life-stats.png" width="240" alt="个人开疆版图统计" /><br />
      <b>我的开疆版图 & 成就统计</b><br />
      <sub>里程、点亮面积、环绕赤道占比、速度区间分布与月度柱状图</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/live-track.png" width="240" alt="实时轨迹地图" /><br />
      <b>实时 GPS 轨迹与精准纠偏</b><br />
      <sub>内置 WGS-84 → GCJ-02 自动纠偏，精准贴合国内道路</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/history.png" width="240" alt="足迹历史" /><br />
      <b>按日汇总 / 单次行程明细</b><br />
      <sub>支持跳转地图查看、一键分享导出 GPX</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/settings.png" width="240" alt="后台保活与数据备份" /><br />
      <b>后台自启动保活 & 无损备份迁移</b><br />
      <sub>国产机型自启动一键跳转，JSON/GPX 导入导出</sub>
    </td>
    <td align="center" width="33%">
      <p align="left">
        <b>更多内置亮点：</b><br /><br />
        • <b>三种渲染模式</b>：迷雾点亮 / 多彩速度轨迹 / 经典路线<br />
        • <b>暗黑模式 & 定制视觉</b>：支持跟随系统/浅色/深色与夜幕地图底图、悬浮导航坞<br />
        • <b>每日轨迹分享图</b>：深色/浅色双主题高清海报，支持保存到相册<br />
        • <b>独立 GPX 批量导入</b>：支持码表与徒步软件轨迹、WGS-84/GCJ-02 切换<br />
        • <b>GitHub 检查更新</b>：启动自动提醒与设置页手动检查<br />
        • <b>轨迹动态回放</b>：支持 1x / 5x / 20x 倍速播放<br />
        • <b>多套底图切换</b>：高德标准 / 高德卫星 / ArcGIS / OSM
      </p>
    </td>
  </tr>
</table>

---

## 核心功能

### 1. 迷雾点亮世界 & 多彩速度轨迹
- **迷雾点亮模式（Fog of World）**：未探索区域覆盖深色半透明迷雾，凡是你走过的道路都会实时挖空点亮，随缩放自适应探索走廊宽度。
- **多彩轨迹模式**：按速度区间为路段分色（只看速度，不猜测交通方式）—— 🟢 **< 10 km/h**、🔵 **10~35 km/h**、🟠 **35~120 km/h**、🟣 **> 120 km/h**。
- **国内自动纠偏**：底层严格存储国际标准 **WGS-84** 坐标，渲染高德矢量/卫星底图时在中国境内实时执行 **WGS-84 → GCJ-02** 纠偏，轨迹零偏移贴合真实道路。
- **海量轨迹流畅渲染**：内置 Douglas-Peucker 轨迹抽稀算法，查看跨年几十万个点的「全部开疆版图」依然流畅。

### 2. 室内强力防漂移 GPS 算法（`GpsAntiDriftEngine`）
针对手机在室内 GPS 信号弱、容易原地画“毛线团”的痛点，内置四级抗漂移引擎：
1. **移动位移阈值**：默认「日常均衡」模式需真实移动 **≥ 15 米** 才落库，在房间内走动不会产生噪点（另提供 10 米高精度步行 / 25 米省电全天档位）。
2. **精度自适应门槛**：动态对比 `max(位移阈值, 当前 GPS 误差 × 0.85)`，自动忽略落在定位误差圈内的假位移。
3. **两步出发确认（静止防飞点）**：静止状态下拦截偶发单点飞点，需连续确认确实离开原地后才转为移动状态并记点；停止移动 45 秒后自动重新锁定防漂。
4. **室内网络定位乱跳拦截 + 卡尔曼平滑**：屏蔽室内 Wi-Fi/基站数十米乱跳，并在室外移动时平滑路径锯齿。
5. **地铁 / 高铁高速场景优化**：
   - **匀速运动模型卡尔曼**：同时估计位置与速度（融合 GPS 多普勒测速），高速下轨迹不再“拖尾”滞后；出隧道 / 长时间断联后直接以新定位重新起算，不会把出站点拉回到进站点附近。
   - **预测门限 + 二次确认**：行驶中偏离预测位置过远的单点先挂起，下一个点若回到原轨迹则丢弃飞点，若与之吻合才确认是真实变向。
   - **网络定位限速 160 km/h**：地铁里车载 Wi-Fi / 基站定位的几公里跳变直接拦截；出发确认阶段同样识别“去而复返”的飞点。
   - **车厢弱信号放宽**：多普勒速度 ≥ 29 km/h 时允许 50 米以内精度的 GPS 点，高铁车厢内也能连续记录。
   - **断联路段按平均速度着色**：隧道段按整段平均速度归入速度区间，不再沿用出站时的步行速度。

### 3. 7×24 后台常驻与自启动机制
- **前台定位服务**：`FOREGROUND_SERVICE_TYPE_LOCATION` + 通知栏实时显示今日里程、时长与点数，支持通知栏直接暂停/继续/停止。
- **跨零点自动分天**：后台连续记录跨过午夜 `00:00` 时，自动封存昨日行程并开启新的一天。
- **多重自启动与自恢复**：
  - 监听 `BOOT_COMPLETED` / `LOCKED_BOOT_COMPLETED` / `QUICKBOOT_POWERON` / `MY_PACKAGE_REPLACED`，支持手机重启或 APK 覆盖升级后自动后台拉起。
  - `START_STICKY` + `PARTIAL_WAKE_LOCK` + `onTaskRemoved` 定时拉起守护。
  - 内置国产手机（MIUI / HyperOS / HarmonyOS / EMUI / ColorOS / OriginOS / OneUI）自启动管理页一键跳转与四项权限自检。

### 4. 「版图」个人统计 & 我去过的地方
- 实时统计**累计总里程**、**已开拓版图面积（km²，按 100m×100m 空间网格去重计算）**、**环绕地球赤道百分比**、记录天数、速度区间分布条与近 6 个月里程柱状图。
- **自动停留点发现**：扫描历史轨迹，自动识别在半径 120 米内停留超过 8 分钟的常去地点并统计到访次数与累计停留时长。
- **手动打卡**：地图页一键标记当前位置，自定义名称、分类与心情备注。

### 5. 每日轨迹分享海报
- 在 **地图页** 右侧按钮或 **足迹历史 → 按日期汇总** 卡片中一键生成任意日期的高清 `1080×1440`（3:4）行动轨迹分享图。
- **双主题实时切换**：提供 **夜幕流光（深色纯轨迹）** 与 **素雅卡片（浅色卡片风）** 两套配色，并支持一键开关 **叠加真实地图底图**（离线时自动退回矢量网格，默认纯网格保护街道隐私）。
- 完整呈现当日日期、速度分色轨迹、起终点标记、动态比例尺、总里程、出行时段、记录时长、今日开拓面积、行程段数与速度区间占比条，支持直接 **保存到本地相册（图片/开疆）** 或调起系统分享。

### 6. 本地存储、GPX 导入备份与检查更新
- **轻量持久化**：本地 Room SQLite 数据库（`walk_online.db`），单点含索引约 ~200 字节；普通通勤用户连续记录 **2 年仅约 0.13 ~ 0.7 GB**。
- **独立 GPX 批量导入**：设置页内置「导入 GPX 轨迹」卡片，支持一次多选导入佳明、高驰、Strava、行者、两步路、六只脚等码表与徒步软件导出的 `.gpx` 文件；支持切换 **WGS-84 / GCJ-02** 坐标系，兼容单文件多条轨迹与扩展速度字段，自动去重。
- **多格式导出 & 导入恢复**：
  - **完整备份 `.json`**：无损导出全部行程、轨迹点与打卡地点，支持换机/重装后一键导入并自动去重。
  - **标准 `.gpx`（GPX 1.1）** / **`.geojson`**：通用轨迹格式，方便在外部地图或数据分析软件中使用。
- **GitHub 版本检查更新**：打开 App 时自动静默查询 GitHub Releases 最新正式版，有更新时弹窗展示版本说明并支持一键跳转浏览器下载覆盖安装（或选择跳过此版本）；设置页「关于与更新」也支持随时手动检查。
- **同签名覆盖升级**：使用固定签名密钥打包升级时，直接覆盖安装即可自动保留全部历史数据（Room 已内置 `MIGRATION_1_2` 无损迁移）。

---

## 快速安装与使用建议

1. 前往 **[Releases](https://github.com/ylfeng250/walk-online/releases)** 下载最新签名版 APK（当前为 [`kaijiang-v2.4.0.apk`](https://github.com/ylfeng250/walk-online/releases/download/v2.4.0/kaijiang-v2.4.0.apk)）安装到 Android 8.0+ 手机。
2. 首次打开后，点击底部 **「设置」**，完成四项后台保活配置：
   - **精确 GPS 定位权限** → 设为 **始终允许**
   - **常驻通知栏权限** → 开启
   - **忽略电池优化** → 加入白名单
   - **系统自启动白名单** → 允许自启动 / 后台高耗电运行（国产机型必开）
3. 回到 **「地图」** 页，点击 **「开启开疆 · 后台轨迹记录」**，即可放后台全天候默默记录你的版图。

---

## 技术栈与项目结构

- **语言与界面**：Kotlin + Jetpack Compose + Material 3
- **地图引擎**：[osmdroid](https://github.com/osmdroid/osmdroid)（自定义高德/ArcGIS/OSM 瓦片源 + `PorterDuff.Mode.CLEAR` 迷雾图层）
- **本地存储**：AndroidX Room (SQLite) + Coroutines / Flow
- **定位引擎**：原生 Android `LocationManager`（零 GMS 依赖）+ 自定义抗漂移卡尔曼滤波引擎

```text
app/src/main/java/com/walkonline/app/
├── WalkOnlineApp.kt                 # Application 初始化与 osmdroid 缓存配置
├── MainActivity.kt                  # 权限申请、文件选择器导入与 FileProvider 分享
├── data/
│   ├── TrackEntities.kt             # Room 实体：行程、轨迹点、打卡/停留地点
│   ├── TrackDao.kt                  # SQLite 查询与聚合 DAO
│   ├── AppDatabase.kt               # Room 数据库与无损 Migration
│   ├── TrackRepository.kt           # 业务仓库、跨零点切分、停留点同步与备份导入
│   └── SettingsStore.kt             # 采点策略、底图图层与渲染模式持久化
├── geo/
│   ├── CoordinateTransform.kt       # WGS-84 ↔ GCJ-02 实时纠偏与 Haversine 测距
│   ├── GpsFilter.kt                 # GpsAntiDriftEngine（15m 防漂 + 两步确认 + 飞点拦截）
│   ├── MotionKalmanFilter.kt        # 匀速运动模型卡尔曼（位置 + 速度，融合多普勒）
│   ├── FootprintAnalytics.kt        # 探索面积网格、速度分段、停留点检测、Douglas-Peucker 抽稀
│   ├── TrackExporter.kt             # GPX 1.1 & GeoJSON 导出器
│   ├── GpxParser.kt                 # 独立 GPX 解析器（多轨/时区/WGS-84与GCJ-02）
│   └── TrackBackupCodec.kt          # 零依赖 JSON 完整备份编解码 & 导入分发
├── map/
│   ├── MapTileSources.kt            # 高德标准 / 高德卫星 / ArcGIS / OSM 瓦片源
│   └── FogOfWorldOverlay.kt         # 迷雾点亮世界自定义 Canvas Overlay
├── share/
│   ├── DailyTrackPosterData.kt      # 每日轨迹海报数据模型、Web Mercator 投影与比例尺计算
│   ├── DailyTrackPosterRenderer.kt  # 1080×1440 深浅双主题海报 Canvas 渲染与瓦片拼接
│   └── PosterStorage.kt             # 本地相册保存（MediaStore）与系统分享文件输出
├── update/
│   └── UpdateChecker.kt             # GitHub Releases 最新版本查询与版本号比对
├── service/
│   ├── LocationTrackingService.kt   # 前台定位服务、WakeLock、通知栏控制与跨天切分
│   ├── BootReceiver.kt              # 开机 / 升级 / 划掉后台自启动广播接收器
│   └── OemAutoStartHelper.kt        # 国产主流 ROM 自启动白名单一键跳转
└── ui/
    ├── theme/Theme.kt               # 深邃夜幕 / 晨雾素雅双套语义色板与排版系统
    ├── components/DesignComponents.kt # 悬浮导航坞、细描边卡片、分段胶囊与图标徽章
    ├── MapScreen.kt                 # 地图主屏（暗色地图滤镜/竖向工具坞/底部遥测卡）
    ├── LifeScreen.kt                # 「版图」个人成就统计与常去地点管理
    ├── HistoryScreen.kt             # 「足迹」日历徽章列表、分享图与导出
    ├── DailyTrackShareDialog.kt     # 每日轨迹分享图预览、主题切换、保存相册与分享弹窗
    ├── SettingsScreen.kt            # 「设置」暗黑模式切换、保活自检、GPX 导入与检查更新
    ├── MainScreen.kt                # 悬浮底栏容器与更新提示弹窗
    └── MainViewModel.kt             # 响应式状态管理
```

---

## 从源码编译

### 环境要求
- JDK 17
- Android SDK 34（Build-Tools 34.0.0）

### 编译与测试命令

```bash
# 运行全部单元测试（坐标纠偏、抗漂移滤波、探索面积/停留点分析、备份与导出）
./gradlew testDebugUnitTest

# 编译 Debug APK
./gradlew assembleDebug

# 编译 Release APK（若需正式签名，请复制 local.properties.example 为 local.properties，填入签名密码与别名，并放置 walkonline-release.jks）
./gradlew assembleRelease
```

---

## 发版方式：本地构建后再发布

每次正式发版都在开发者电脑上完成签名构建，再把安装包上传到 GitHub Releases。签名密钥 `walkonline-release.jks` 和密码始终只留在本机，覆盖升级也能继续沿用同一把签名。

### 发版步骤

1. 把 `app/build.gradle.kts` 里的 `versionCode` 加 1，并更新 `versionName`（例如 `2.1.1`）。
2. 复制 [`local.properties.example`](local.properties.example) 为 `local.properties`，填入本机 Android SDK 路径与签名信息；把 `walkonline-release.jks` 放在项目根目录。
3. 提交全部源码改动，并确保工作区干净。
4. 先本地试打包（不上传）：

```bash
./scripts/release.sh --dry-run
```

5. 确认产物无误后正式发布：

```bash
./scripts/release.sh --notes "本次更新说明"
```

脚本会依次：跑单元测试 → 本机 `assembleRelease` 正式签名 → 校验 APK 签名 → 打 `v版本号` tag → 推送到 GitHub → 创建 Release 并上传 `kaijiang-v版本号.apk`。

本地产物在 `dist/`（已被 `.gitignore` 忽略）。已发布的安装包请只从 [Releases](https://github.com/ylfeng250/walk-online/releases) 下载。

---

## License

MIT License
