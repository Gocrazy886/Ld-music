# LDmusic

一款 Android 本地 / 在线音乐播放器。页面主体仍是 Java + XML，底栏用 Jetpack Compose 重写，并接入 [Kyant0 backdrop](https://github.com/Kyant0/AndroidLiquidGlass) 实现酷安同款的真·液态玻璃效果。

## 功能

- **本地播放**：扫描本地音频，ExoPlayer 播放，MediaSession 前台服务，支持通知栏与锁屏控制
- **在线音乐**：多音源搜索、榜单、在线播放
- **歌词**：自动匹配歌词并逐行高亮同步
- **收藏与歌单**：本地收藏、歌单的增删管理
- **音频可视化**：柱状 / 波浪 / 脉冲三种模式，极光、深海、落日、翡翠、樱花五套配色
- **听歌识曲**：录音后调用 AudD 完成音频识别，识别结果可直接播放
- **图片文字识别**：基于 ML Kit 中文 OCR 从图片中提取文字
- **主题**：深色 / 浅色切换，带圆形扩散过渡动画
- **液态玻璃底栏**：Compose + backdrop，真实采样下层内容做折射、模糊与色彩增强

## 技术栈

| 模块 | 方案 |
| --- | --- |
| 语言 | Java + Kotlin |
| UI | XML 布局 + Jetpack Compose（底栏） |
| 播放 | AndroidX Media3 (ExoPlayer) + MediaSessionService |
| 网络 | Retrofit + OkHttp + Gson |
| 图片 | Glide |
| OCR | ML Kit Text Recognition (中文) |
| 构建 | AGP 9.1.0 / Gradle 9.3.1 / Kotlin 2.x |

## 构建

环境要求：Android Studio、JDK 17+、Android SDK Platform 37。

1. 在项目根目录的 `local.properties` 中填入 SDK 路径与私有密钥：

```properties
sdk.dir=/path/to/Android/Sdk

# 在线音乐 / AI 客服接口密钥（留空则相关功能不可用）
ai.api.key=
# 听歌识曲 AudD 令牌（留空则识曲功能不可用）
audd.token=

# 可选：release 签名配置（本机自用，不入库）
RELEASE_STORE_FILE=release.jks
RELEASE_STORE_PASSWORD=
RELEASE_KEY_ALIAS=
RELEASE_KEY_PASSWORD=
```

2. 编译：

```bash
./gradlew assembleDebug
```

APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。

> 仓库中不包含任何密钥与签名文件。未配置 `ai.api.key` / `audd.token` 时只是对应在线功能不可用，本地播放、歌单、可视化等功能完全正常。

### 让别人用自己的额度

发布的安装包**不内置密钥**。使用者可以在 App 内 **设置 → 接口密钥** 填入自己的：

- **妖狐 AI 密钥**（`api.yaohud.cn`）：解锁 AI 客服、截图识歌
- **AudD 令牌**（`audd.io`）：解锁听歌识曲

填入后优先使用用户自己的 key，额度消耗记在用户自己的账号上，与开发者无关；留空则对应功能不可用。

## 项目结构

```
app/src/main/java/com/example/ldmusic/
├── MainActivity.java          主界面、Fragment 切换、识曲与 OCR
├── SplashActivity.java        开屏动画
├── FullPlayerActivity.java    全屏播放器
├── SettingsActivity.java      设置（主题、材质、OCR）
├── LoginActivity.java         登录 / 注册
├── OnlineMusicListActivity.java 在线歌单列表
├── CustomerServiceActivity.java AI 客服
├── compose/                   Compose 液态玻璃底栏与 Java 桥接
├── network/                   Retrofit 接口与多音源
├── player/                    播放管理与前台服务
├── ui/fragment/               首页、歌单、音效、我的
├── utils/                     偏好、收藏、歌词、主题
└── view/                      频谱可视化、主题过渡遮罩
```

## 更新日志

### v1.1.3

- **更新下载加速**：内置 `ghproxy.net` / `ghfast.top` / `gh-proxy.com` / `ghp.ci` 四个 GitHub 加速镜像，按序尝试；某个源跑满 10 秒平均速度低于 150KB/s 会自动换下一个，直连 GitHub 作最后兜底。
- **进度可见**：下载进度条下方新增实时文字，显示已下载 / 总大小、百分比和当前速度（MB/s）。
- **安装包瘦身**：OCR 原生库原本打包了 x86、x86_64、arm64、armv7 四套（每套约 10MB），手机只用得到 arm 两套，砍掉 x86 后 APK 从 54.1MB 降到 32.9MB。
- 下载全程校验文件大小，安装时系统再验签名，镜像即使返回错误内容也装不上。

### v1.1.1

- **更新源改回纯 GitHub Release**：下线腾讯云 COS（COS 会按外网下行流量计费，且默认域名禁止分发 .apk），检查更新时直接读 GitHub Release，零成本、不再依赖第三方账号。
- 已装有旧版的用户不受影响：旧版读不到 COS 清单会自动回退 GitHub，一样能更新。

### v1.1.0

- **开屏重做**：白底，音符图标切 4×5 共 20 块大碎片，各自向外飞散并轻微旋转，短暂停顿后顺滑飞回拼合成完整图标（2.2s），首末帧整图上屏，拼合不留缝。
- **图标重抠**：去掉球体右侧被误框进来的深色底板碎块，边缘用内部颜色外推取代高斯模糊，颜色加深、提饱和但保留球体高光，整体更清晰。
- **修复「检查更新」一直卡在"正在检查更新…"且无法返回**：原来是回退 GitHub 时叠了第二个加载框，前一个没关；现在全程单框 + 可取消 + 终态统一关闭。
- Android 12+ 系统开屏图标改为全透明占位，避免系统圆形遮罩把音符裁掉。

### v1.0.3

- 全新开屏：白底，音符图标先浮现，随即碎成不规则碎片飞散，再带轻微回弹飞回原位重新拼合；Android 12 的系统开屏也改为白底 + 抠好的音符，不再出现微紫色底。
- 图标已从原启动图里抠出透明版（`res/drawable-nodpi/logo_note.png`），不带深色底板。

### v1.0.2

- 新增应用内更新：启动时自动检查 GitHub Release，发现新版本弹窗提示；「设置 → 软件更新」可手动检查、下载并直接调起系统安装器（带下载进度与大小校验）。

### v1.0.1

- 修复在线歌曲歌词全部显示"暂无歌词"：歌词改为优先按网易云歌曲 ID 取词（与搜索、播放同源，走 https），酷狗搜索作为兜底，并在只搜歌名无结果时自动带上歌手名重试。

### v1.0.0

- 首个开源版本：液态玻璃底栏、在线搜索与播放、歌词同步、识曲、AI 客服、设置页可填自己的接口密钥。

## 开源协议

[MIT](LICENSE)

## 免责声明

本项目仅用于学习与技术交流。项目的在线音乐与歌词数据来自第三方公开接口，仓库不包含任何音乐内容，也不对第三方服务的可用性与合法性负责。请勿将本项目用于任何商业用途。
