# SS+ 家族站

《忍者必须死3》家族站「SS+」的开源实现 —— 一套 **Android 客户端 + PHP 后端接口站**，
用于记录和管理游戏内的「Boss 组合卡」，支持到期提醒、多端同步、导出分享、APP 内更新。

> 📖 **部署与配置看这里 → [《使用说明.md》](使用说明.md)**

---

内容由AI生成(Minimax Code)，主要就是为各个家族管理有SS+存储和安排，大家族用不上，像中等小家族应该能用上，有使用问题或用不上和使用bug反馈，可邮箱联系：2231044831@qq.com
用于场景：需一位家族管理人员部署网页端和编译APP端，成功后可将APP端分享至其他管理人员，进行统一分配管理交流，网页后台则是可以查看进行了哪些操作，以防APP端泄露出去外人修改内容(后续将添加拉黑IP，拉黑后APP端则无法访问，并将网页添加密码访问)

## 这是什么

一套自托管的「游戏数据管理」工具：

- **APP（Kotlin + Jetpack Compose）**：记录每一期抽到的 Boss 组合、星级、属性、到期时间，
  到期前按 4 个档位提醒；支持导出文本清单 / JSON / PNG 图片分享
- **网站（PHP + MySQL）**：APP 的后端接口站，同时是一个可视化管理后台
  （改配置、调数据 ID、查调用明细、上传新版本 APK）

两边分离部署：网站放虚拟主机，APP 装在手机上，通过 `https://你的域名/api/*` 通信。

## 特性

**APP**

- 卡片式首页，倒计时、属性、星级一览
- 新增 / 编辑 / 删除，字段可自定义
- **到期提醒**：4 个档位（当天 / 3 天 / 7 天 / 30 天），AlarmManager 定时 + 通知栏
- **导出**：文本清单（复制分享）/ JSON（备份）/ PNG（图片）
- 深色 / 浅色主题，默认深色
- **维护模式**：网站开了维护，APP 显示维护页并拒绝进入
- **启动公告**：网站配公告，APP 启动时弹一次（云端与本地缓存一致则不重复弹）
- **APK 更新**：网站上传新 APK + 填版本号（YYMMDD），APP 检测到更高版本就弹更新窗
  （支持强制更新；下载完自动调系统安装程序）

**网站**

- `admin.php` 就是站点首页：实况统计 + APP 控制 + 上传 APK + 管理入口
- `admin_config.php` 配置项管理（Boss 种类 / 星数 / 属性）
- `admin_ids.php` 数据 ID 管理（重置自增 / 单独改 ID）
- `admin_logs.php` API 调用明细：四类操作次数、全部明细、日期筛选、分页、导出 `.log`
- `apk_dl.php` APK 下载网关（文件名混淆 + 目录禁止直访）
- **零凭据入库**：数据库密码和接口密钥全部走环境变量，代码里没有任何默认值

## 技术栈

| | |
|---|---|
| APP | Kotlin 1.8.22 · Jetpack Compose (BOM 2023.06.01) · AGP 7.4.2 · Gradle 8.5 · JDK 17 · minSdk 24 / target 34 |
| APP 网络 | 原生 `HttpURLConnection` + `org.json`（不引 Retrofit / OkHttp） |
| 网站 | PHP 7.4+ · PDO + 预处理 · MySQL · Nginx / Apache |

## 快速开始

```bash
# 1. 网站端：配好 5 个环境变量，上传 网站源码/，访问 install.php 建表
#    详见《使用说明.md》第二节

# 2. APP 端：改 ApiClient.kt 的 API_KEY 和 DEFAULT_BASE 两行
#    详见《使用说明.md》第三节

# 3. 用 Android Studio 打开 APP源码/ → Build APK
```

**完整步骤、环境变量怎么设、Nginx 必配规则、常见问题，全在 [《使用说明.md》](使用说明.md)。**

## 目录结构

```
.
├── 使用说明.md      ← 部署配置文档（先看这个）
├── LICENSE
├── 网站源码/         PHP 后端接口站
│   ├── admin.php            站点首页（实况 + APP 控制 + 上传 APK）
│   ├── admin_config.php     配置项管理
│   ├── admin_ids.php        数据 ID 管理
│   ├── admin_logs.php       API 调用明细
│   ├── apk_dl.php           APK 下载网关
│   ├── apk/                 上传的 APK 存放目录
│   ├── install.php          数据库初始化（用完请删）
│   ├── db_config.php        数据库 / 密钥配置（读环境变量）
│   └── api/                 APP 接口
└── APP源码/          Android 客户端
    ├── app/src/main/java/com/ren3/ss/
    │   ├── MainActivity.kt   主界面 / 页面路由 / 启动检查
    │   ├── HomeScreen.kt     首页卡片列表
    │   ├── AdminScreen.kt    后台管理页
    │   ├── EditScreen.kt     新增 / 编辑 / 删除
    │   ├── ApiClient.kt      接口客户端（← 填服务器地址和密钥）
    │   ├── AppControl.kt     维护 / 公告 / 更新状态
    │   ├── AppControlUi.kt   维护页 / 公告窗 / 更新窗
    │   ├── ApkUpdater.kt     APK 下载与系统安装
    │   ├── Reminder.kt       到期提醒
    │   ├── Exporter.kt       导出（文本 / JSON / PNG）
    │   ├── Prefs.kt          本地偏好设置
    │   └── ...
    └── keystore.jks
```

## ⚠️ 开源前请注意

三件事，细节在 [《使用说明.md》第六节](使用说明.md#六安全须知开源前请读完)：

1. **接口密钥在 APP 里必然可被提取** —— 这是 Android 的机制，不是实现缺陷。
   密钥请用随机串，并理解「拿到 APK = 拿到密钥」。
2. **仓库里的 `keystore.jks` 是公开的** —— 别人能签出同包名同签名的 APK 覆盖安装你的应用。
   还在用这个 APP 的话，请把它移出仓库。
3. **游戏数据、名称、图标属于《忍者必须死3》发行商**，不属于本项目作者。
   本仓库只对**代码**开源，二次分发请保留署名并自行确认授权关系。

## 致谢

本项目是一个游戏玩家的自用工具，游戏本身归《忍者必须死3》所有。

## 许可

MIT —— 见 [LICENSE](LICENSE)。
