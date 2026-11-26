# SS+ 家族站（后端接口站）

站点：`<你的域名>/`

> ⚠️ 本目录**不包含任何真实凭据**，数据库连接与接口密钥全部通过环境变量配置。
> 完整部署与配置步骤见仓库根目录的 **《使用说明.md》**。

本目录是《忍者必须死3》家族站「SS+」的**后端部分**，只保留 APP 真正用到的接口，
其余资料库 / 礼包码 / 公告 / 统计等页面已下线并删除。

---

## 一、目录结构

```
网站源码/
├── admin.php          站点首页：顶部「实况」（API 调用次数）+ 下方两个管理入口按钮
├── admin_config.php   配置项管理（无密码）：Boss 种类 / 星数 / 属性1 / 属性2
├── admin_ids.php      SS+ 数据 ID 管理（无密码）：查看全部数据 · 重置 ID 自增 · 单独改 ID
├── admin_logs.php     API 调用详情（无密码）：四类操作次数 + 全部调用明细（时间 / IP / 成功与否）
├── apk_dl.php         APK 下载网关（?t=混淆令牌，输出 apk/ 里的 APK）
├── apk/               上传的 APK 存放目录（.htaccess 禁止直接访问）
├── install.php        数据库初始化（建表，可重复访问）
├── db_config.php      数据库 + 接口钥匙配置（支持环境变量覆盖）
└── api/
    ├── ss_list.php    GET  列表查询
    ├── ss_save.php    POST 保存（新增 / 更新）
    ├── ss_delete.php  POST 删除
    ├── ss_stat.php    GET  调用统计（给首页实况用，自己不计数）
    ├── app_state.php  GET  APP 控制状态（维护 / 公告 / 更新；不计入统计）
    └── ss_config.json 配置文件（由 admin.php 写出，APP 拉取）
```

---

## 二、部署步骤

1. 先在服务器面板里配好环境变量 `SS_DB_HOST` / `SS_DB_USER` / `SS_DB_PASS` /
   `SS_DB_NAME` / `SS_API_KEY`（**没配网站会直接报错，不会用默认密码兜底**）。
2. 把 `网站源码/` 里的**全部文件**上传到站点根目录（即 `<你的域名>/`）。
   注意 `api/` 目录要保持原样。
3. 浏览器访问 `<你的域名>/install.php` → 自动建表。
   该脚本**可重复访问**，只建表 / 补字段，不会清空已有数据。
4. 访问 `<你的域名>/admin.php` → 就是站点首页：顶部看实况，下方两个按钮进管理：
   - `admin_config.php` → 配置 Boss 种类 / 预计星数 / 属性1 / 属性2
   - `admin_ids.php` → 管理 SS+ 数据的 ID
5. 部署完成后**删除或限制 `install.php` 的访问权限**。

---

## 三、数据库

**全部通过环境变量配置，没有默认值**（推荐在 Kangle / 宝塔面板设置）：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `SS_DB_HOST` | 无（必填） | 数据库地址，如 `localhost` |
| `SS_DB_USER` | 无（必填） | 数据库账号 |
| `SS_DB_PASS` | 无（必填） | 数据库密码 |
| `SS_DB_NAME` | 无（必填） | 数据库名 |
| `SS_API_KEY` | 无（必填） | 接口密钥，**必须与 APP 内一致** |

> ⚠️ 任一项缺失，接口会直接返回错误并提示缺哪个变量，不会用任何默认凭据兜底。
> 密钥怎么生成、面板里怎么设，见《使用说明.md》。

### 数据表 `ss_api_stat`（API 调用统计）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 主键自增 |
| `day` | varchar(10) | 日期 `YYYY-MM-DD` |
| `api` | varchar(50) | 接口名（ss_list / ss_save / ss_delete） |
| `cnt` | int | 当天该接口的调用次数 |

由 `install.php` 自动建表；每次接口调用按 `INSERT ... ON DUPLICATE KEY UPDATE cnt = cnt + 1` 累加。
统计写入失败**不影响接口本身**（静默忽略），表没建时首页显示「统计未启用」。

### 数据表 `ss_api_log`（API 调用明细）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | bigint | 主键自增 |
| `api` | varchar(50) | 接口名（ss_list / ss_save / ss_delete） |
| `op` | varchar(20) | 操作：拉取 / 修改 / 编辑 / 删除 |
| `ok` | tinyint(1) | 1 = 成功，0 = 失败 |
| `ip` | varchar(64) | 来源 IP（优先取 X-Forwarded-For 首段，其次 REMOTE_ADDR） |
| `req_time` | varchar(19) | 操作时间 `YYYY-MM-DD HH:MM:SS` |
| `detail` | varchar(500) | 附加信息（如返回条数、ID、Boss 名、失败原因） |

**只增不删**，页面不提供任何删除入口。

操作分类：

| 操作 | 对应 |
|---|---|
| 拉取 | `ss_list.php` |
| 修改 | `ss_save.php`，且 `id > 0`（改已有数据） |
| 编辑 | `ss_save.php`，且 `id = 0`（新增一条） |
| 删除 | `ss_delete.php` |

### 数据表 `ss_app_control`（APP 控制）

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 只有一行（id = 1） |
| `maintenance_enabled` | tinyint(1) | 1 = 维护中，APP 进不去只能退出 |
| `maintenance_notice` | varchar(1000) | 维护公告（选填） |
| `announce_text` | varchar(2000) | APP 启动公告（选填，留空不弹） |
| `version_name` | varchar(50) | 云端版本名，大于 APP 当前版本名（2.0）才提示更新；留空 = 不提示 |
| `apk_url` | varchar(500) | APK 下载链接 |
| `force_update` | tinyint(1) | 1 = 强制更新（不更新只能退出 APP） |
| `changelog` | varchar(2000) | 更新内容（选填，APP 更新弹窗显示） |
| `updated_at` | varchar(32) | 最后修改时间 |

由 `install.php` 自动建表；网站后台「APP 控制」里保存。

### 数据表 `ss_plus`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | int | 主键自增 |
| `boss_type` | varchar(100) | Boss 种类 |
| `expected_stars` | varchar(50) | 预计星数 |
| `leader` | varchar(100) | 车头 |
| `member1` ~ `member4` | varchar(100) | 队员，空为 NULL |
| `weight` | int | 排序权重，越大越靠前 |
| `is_visible` | tinyint(1) | 1 显示 / 0 隐藏 |
| `note` | varchar(500) | 备注（属性1 + 属性2 合并） |
| `expiration_time` | datetime | 到期时间，空 = 无限期 |
| `created_at` | timestamp | 创建时间 |

---

## 四、接口说明

公共约定：

- 鉴权：请求头 `X-API-Key`，或 query/body 里的 `key` 字段，任一正确即可
- 成功：`{"success": true, ...}`；失败：`{"success": false, "error": "原因"}`
- 时间格式：`yyyy-MM-dd HH:mm:ss`（空串 = 无限期）

### 1. 列表 `GET /api/ss_list.php?key=xxx`

返回 `{"success":true,"data":[…]}`，按 `weight DESC, created_at DESC` 排序。
每条含 `id / boss_type / expected_stars / leader / member1-4 / weight /
expiration_time / is_visible / note / created_at`。

### 2. 保存 `POST /api/ss_save.php`

```json
{"key":"xxx","id":0,"boss_type":"隼白之影","expected_stars":"6","leader":"橘子味奶茶",
 "member1":"","member2":"","member3":"","member4":"","weight":0,
 "expiration_time":"2026-11-21 21:43:02","is_visible":1,"note":"抗风 + 坚韧"}
```

- `id = 0` 新增，`id > 0` 更新
- `boss_type` / `expected_stars` / `leader` **三者不能为空**
- 到期时间接受 `yyyy-MM-dd'T'HH:mm` 或 `yyyy-MM-dd HH:mm:ss`
- 返回 `{"success":true,"id":123}`

### 3. 删除 `POST /api/ss_delete.php`

```json
{"key":"xxx","id":123}
```

返回 `{"success":true}`

### 4. APP 控制状态 `GET /api/app_state.php`

给 APP 用的只读状态接口，**不计入 API 调用统计**，不校验钥匙：

```json
{
  "success": true,
  "ready": true,
  "maintenance": { "enabled": false, "notice": "" },
  "announce": { "text": "" },
  "update": {
    "version_name": "", "apk_url": "",
    "force": false, "changelog": ""
  }
}
```

- `maintenance`：开启后 APP 显示维护页，只能退出
- `announce`：只在 APP 启动时弹；云端内容与 APP 本地缓存一致则不弹
- `update`：`version_name` 大于 APP 当前版本名（当前是 **2.0**）时弹更新窗；
  版本名按数字分段比大小（2.10 比 2.9 新）；`force` 为 true 时不更新只能退出

### 5. 配置 `GET /api/ss_config.json`

静态 JSON，由 `admin.php` 写出，**不校验钥匙**：

```json
{"boss_types":["…"],"stars":["1","2","3","4","5","6"],"attr1":["…"],"attr2":["…"]}
```

---

## 五、站点首页 `admin.php`（含 APP 控制）

### APP 控制

页面中间有一块「APP 控制」，三个子卡片，各自保存、各自弹窗提示：

| 子卡片 | 作用 | APP 端表现 |
|---|---|---|
| **维护开关** | 开启维护 + 选填维护公告 | APP 显示维护页，只有「退出 APP」，进不去主界面 |
| **启动公告** | 选填公告内容 | 只在 APP **启动时**弹窗；云端内容与 APP 本地缓存一致则不弹；留空则永不弹 |
| **APK 更新** | 版本名 / APK 链接 / 强制更新开关 / 更新内容 | APP 检测到云端版本名大于本地（当前 2.0）就弹更新窗 |

更新弹窗两种方式：

- **立即下载** —— APP 直接下载 APK，下载完自动调系统安装程序（需系统授权「安装未知应用」）
- **去浏览器更新** —— 用浏览器打开 APK 链接

强制更新勾上后，更新窗关不掉（返回键 / 点外面都不行），只能「立即更新」或「退出 APP」。

> 维护 / 公告 / 更新这三块的状态接口**不计入**首页实况里的 API 调用次数。

### 上传 APK 文件（`admin.php` → APP 控制 → 上传 APK 文件）

- 上传的 APK 存到站点根目录的 **`apk/`** 文件夹，没有会自动创建
- **文件名保持上传时的原样**，不做任何改动；同名文件会覆盖（会提示）
- 下载链接是**混淆过的**：`apk_dl.php?t=<令牌>`
  - 令牌 = 文件名逐字符 XOR 混淆 → base64url，网页和链接里都看不到真实文件名
- 折叠内可以列出 `apk/` 下所有 apk 文件（文件名 / 大小 / 上传时间），逐个点「获取链接」
- 把混淆链接贴到「APK 更新」的「APK 下载链接」那一栏，APP 就能正常更新

**安全要点**：

| 项 | 说明 |
|---|---|
| 目录直访 | `apk/.htaccess` 禁止直接访问 `apk/` 目录（**仅 Apache 生效**） |
| ⚠️ Nginx | `.htaccess` 对 Nginx **完全无效**，必须手动加规则，见下方说明 |
| 文件名 | 白名单：字母、数字、中文，以及 `. _ - + ( ) [ ]` 和空格，且必须 `.apk` 结尾 |
| 目录穿越 | 网关会二次校验文件名，并用 realpath 确认文件确实在 `apk/` 目录内 |
| 大小限制 | 受服务器 `upload_max_filesize` / `post_max_size` 限制，页面上有显示 |

**Nginx 必须手动加规则**

原理：APK 是静态文件，Nginx 直接 `sendfile`，**根本不经过 PHP**，所以任何代码都拦不住直访，
只能靠服务器配置（唯一的另一条路是把文件挪到 web 根目录之外）。

**推荐写法**（宝塔：`网站 → 设置 → 配置文件`，在 `server { }` **大括号里面**加）：

```nginx
location ^~ /apk/ {
    deny all;
}
```

- `^~` 保证前缀优先匹配，不会被其它 location 规则抢走
- 规则只挡 `/apk/` 目录，`/apk_dl.php` 不受影响，**混淆链接照常可用**
- ⚠️ **每行末尾的分号不能漏**，漏了 `nginx -t` 会报错，配置不会被保存

**也可以填进「伪静态」框**（`网站 → 伪静态`，上面的应用选 **default / 其它**）：

```nginx
location ^~ /apk/ {
    deny all;
}
```

**⚠️ 不要用 rewrite + 方括号 flag 的写法**，宝塔伪静态框会直接报错：

```
nginx: [emerg] invalid parameter "[R=403,L]" in /www/server/panel/vhost/rewrite/xxx
nginx: configuration file /www/server/nginx/conf/nginx.conf test failed
```

如果 `location` 也被拒（提示 `location directive is not allowed here`，说明伪静态被套进了
`location /` 内部），改用这个不含大括号、不含方括号的纯指令写法：

```nginx
if ($uri ~ "^/apk/") { return 403; }
```

**保存后怎么验证**：

```bash
curl -I https://你的域名/apk/文件名.apk          # 期望 403（直访被挡）
curl -I "https://你的域名/apk_dl.php?t=混淆令牌"   # 期望 200（网关不能被误伤）
```

两条都对了才算生效。改完如果网站打不开，把伪静态的应用选回 `default` 即可恢复。

**手机适配**：宽度 ≤560px 时，APK 列表自动从表格改成卡片式（文件名 / 大小 / 时间 / 链接 竖排），
上传按钮和「获取链接」按钮占满宽度，不会挤成一团。

### APK 下载网关 `apk_dl.php`

```
GET /apk_dl.php?t=<混淆令牌>
```

令牌解不开或文件不在 `apk/` 里 → 404。正常返回时 `Content-Type` 是
`application/vnd.android.package-archive`，文件名保持原样（`filename*` UTF-8 编码）。

### 调用详情 `admin_logs.php`



- 顶部四个计数：**拉取 / 修改 / 编辑 / 删除** 的具体次数（成功才计数），下方给出总记录数、成功数、失败数
- 下方是**全部调用明细**：操作时间（到秒）、操作类型、成功 / 失败、来源 IP、接口、附加信息
- 查看方式：点「**选择日期**」弹出固定尺寸的日期弹窗
  - 弹窗最顶端是「**全部记录**」，点它即查看全部
  - 下面是 **年 / 月 / 日** 三个下拉框
  - **不能选择未来的日期**（年 → 月 → 日逐级联动，越界项不出现）
  - **会记住上次查看的日期**：看完某一天后再次打开弹窗，默认就停在那一天（当前是「全部」时才默认今天）
  - 弹窗外还留着「当前查看：全部记录 / 某一天」的提示
  - 底部按钮：左「取消」右「查看」；右上角 × 和点遮罩空白处也能关闭
- 明细可翻页（每页 50 条）
  - **翻页只刷新明细区域**，不整页重载：点「上一页 / 下一页」时用 fetch 取
    `admin_logs.php?part=list&page=N` 返回的片段，替换表格和分页部分
  - 翻完页自动平滑滚回明细区顶部
  - 万一 JS 不可用或取片段失败，分页链接仍保留完整 `href`，会退回整页跳转
- **导出日志**：筛选区右侧有「导出日志」按钮，下载 `.log` 文本文件
  - 范围 = **当前筛选条件下的全部记录**（不受分页影响），单次上限 10 万条
  - 文件名形如 `ss_api_log_20261118_2312.log`
  - 内容 = 注释头（站点 / 导出时间 / 筛选条件 / 记录条数）+ **带表头的对齐表格**
    （列：操作时间 / 操作 / 结果 / 来源 IP / 接口 / 详情）
  - UTF-8 带 BOM，Windows 记事本直接打开不乱码
- 记录只增不删，页面没有删除入口

### 实况与两个入口

- 顶部「实况」：**API 共被调用多少次** / **今日已被调用多少次**；
  页面每 1 秒自动刷新一次（走 `api/ss_stat.php`，该接口自己不计入统计）
- 实况下方一个「**调用详情**」按钮 → 跳到 `admin_logs.php`
- 下方两个按钮，分别进入**两个独立页面**：
  - **SS+ 配置项管理** → `admin_config.php`
  - **SS+ 数据 ID 管理** → `admin_ids.php`

「更新于时间」下方一行是今日各接口的调用明细，名字对应 APP 的三个接口：

| 明细 | 接口 | 什么时候 +1 |
|---|---|---|
| 拉数据 | `ss_list.php` | APP 打开首页 / 点刷新 / 进后台，拉取全部 SS+ 数据 |
| 新增/编辑 | `ss_save.php` | APP 里新增或编辑一条 SS+ |
| 删除 | `ss_delete.php` | APP 里删掉一条 SS+ |

统计的是 **APP → 服务器** 的调用，自己刷新网页不计数。

## 六、配置项管理 `admin_config.php`

无密码（与旧 `pzxg.php` 一致）。**环境要求：PHP 7.4+（PDO + MySQL 扩展）。**

### 操作结果提示

所有增删改的结果**用浏览器弹窗（alert）提示**，不再在屏幕上方显示消息条。
提交后服务端会 **重定向到 GET**（PRG），所以刷新页面不会重复执行刚才的操作；
弹窗关掉后 URL 里的提示参数会被清掉，再刷新也不会重复弹。

### 配置项管理

> 配置文件 `api/ss_config.json` **只有在配置真的被改动时才会写入**，
> 单纯打开后台看数据不会碰文件。
> 写入采用「临时文件 + rename」原子替换；若配置文件本身不可写但目录可写，会自动删掉重建；
> 实在写不了时，页面底部会显示目录 / 文件权限与真实错误原因。

- 四类配置（Boss 种类 / 预计星数 / 属性1 / 属性2）**单条添加、单条删除**，即时生效
- 已有配置**一条一行**显示，右侧 `×` 删除
- 保存后直接写 `api/ss_config.json`，APP 下拉刷新即可拉到最新

## 七、数据 ID 管理 `admin_ids.php`

### SS+ 数据 ID 管理

- 列出当前**全部 SS+ 数据**：ID / Boss / 星数 / 车头 / 队员 / 属性 / 到期时间 / 显示状态
- **重置 ID 自增**：把所有 ID 按当前先后顺序重排成 `1、2、3…`，
  并把自增计数器同步到「最大 ID + 1」——删过数据后用来把编号排整齐
  （**不会改动任何 SS+ 内容**，只动 ID）
- **单独改 ID**：每行右侧填一个数字点「改」即可，可以填任意正整数；
  目标 ID 已经被别的数据占用时，自动把两条**互换**
- 这里**只能改 ID 数字**，其它内容请回 APP 里改

> ⚠️ 任何拿到网址的人都能改配置。如需加密码，可自行加一层 `admin_users` 表 + `session` 鉴权。
