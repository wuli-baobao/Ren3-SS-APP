<?php
/**
 * SS+ 家族站 · 首页 + 管理入口
 * 站点：<你的域名>/admin.php
 *
 * 顶部「实况」：API 共被调用多少次 / 今日已被调用多少次
 * 下方两个按钮：
 *   - admin_config.php  配置项管理（Boss 种类 / 星数 / 属性1 / 属性2）
 *   - admin_ids.php     SS+ 数据 ID 管理（查看全部数据 / 重置 ID 自增 / 单独改 ID）
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';


$stat = ssApiStat();

/**
 * 保存 APP 控制状态的其中一块（维护 / 公告 / 更新），其余字段保持原值
 * @return array [ok(bool), msg(string)]
 */
function ssSaveAppControlPart(string $part, array $post): array
{
    $cur = ssGetAppControl();
    if ($cur === null) {
        $cur = [
            'maintenance_enabled' => 0,
            'maintenance_notice'  => '',
            'announce_text'       => '',
            'version_name'        => '',
            'version_code'        => 0,
            'apk_url'             => '',
            'force_update'        => 0,
            'changelog'           => '',
            'updated_at'          => '',
        ];
    }

    if ($part === 'maintenance') {
        $cur['maintenance_enabled'] = isset($post['maintenance_enabled']) ? 1 : 0;
        $cur['maintenance_notice']  = trim((string)($post['maintenance_notice'] ?? ''));
        $okMsg = '维护设置已保存';
    } elseif ($part === 'announce') {
        $cur['announce_text'] = trim((string)($post['announce_text'] ?? ''));
        $okMsg = '公告已保存';
    } else {
        $cur['version_name'] = trim((string)($post['version_name'] ?? ''));
        $cur['version_code'] = (int)($post['version_code'] ?? 0);
        $cur['apk_url']      = trim((string)($post['apk_url'] ?? ''));
        $cur['force_update'] = isset($post['force_update']) ? 1 : 0;
        $cur['changelog']    = trim((string)($post['changelog'] ?? ''));
        $okMsg = 'APK 更新设置已保存';
    }

    $err = '';
    if (ssSaveAppControl($cur, $err)) {
        return [true, $okMsg];
    }
    return [false, '保存失败：' . $err];
}

/**
 * 拼出混淆后的下载链接
 */
function ssApkDownloadUrl(string $token): string
{
    $https = (!empty($_SERVER['HTTPS']) && strtolower((string)$_SERVER['HTTPS']) !== 'off');
    $host  = (string)($_SERVER['HTTP_HOST'] ?? '');
    $host  = (string)preg_replace('/[^A-Za-z0-9\.\-:\[\]]/', '', $host);   // 防 Host 头注入
    if ($host === '') {
        $host = '';
    }
    return ($https ? 'https://' : 'http://') . $host . '/apk_dl.php?t=' . rawurlencode($token);
}

/**
 * 处理 APK 上传
 * @return array [ok(bool), msg(string), name(string)]
 */
function ssHandleApkUpload(?array $f): array
{
    if ($f === null || !isset($f['error'])) {
        return [false, '没有收到文件', ''];
    }
    if ($f['error'] !== UPLOAD_ERR_OK) {
        $errMap = [
            UPLOAD_ERR_INI_SIZE   => '文件超过服务器的 upload_max_filesize 限制（'
                                   . ini_get('upload_max_filesize') . '）',
            UPLOAD_ERR_FORM_SIZE  => '文件超过表单允许的大小',
            UPLOAD_ERR_PARTIAL    => '文件只上传了一部分，请重试',
            UPLOAD_ERR_NO_FILE    => '没有选择文件',
            UPLOAD_ERR_NO_TMP_DIR => '服务器缺少临时目录',
            UPLOAD_ERR_CANT_WRITE => '服务器写入失败',
            UPLOAD_ERR_EXTENSION  => '被 PHP 扩展拦截',
        ];
        $why = $errMap[$f['error']] ?? ('错误码 ' . $f['error']);
        return [false, '上传失败：' . $why, ''];
    }

    $name = ssApkSafeName((string)($f['name'] ?? ''));
    if ($name === null) {
        return [false, '文件名不合法：只允许字母、数字、中文和 . _ - ( )，且必须是 .apk 结尾', ''];
    }

    $dir = ssApkDir();
    if (!is_dir($dir)) {
        @mkdir($dir, 0755, true);
    }
    if (!is_dir($dir) || !is_writable($dir)) {
        return [false, 'apk/ 目录不存在或不可写，请检查站点根目录的写入权限', ''];
    }

    $target  = $dir . '/' . $name;
    $existed = is_file($target);
    if (!ssApkMoveFile((string)$f['tmp_name'], $target)) {
        return [false, '保存文件失败，请检查 apk/ 目录权限', ''];
    }
    @chmod($target, 0644);
    $size = (int)(@filesize($target) ?: 0);

    return [
        true,
        ($existed ? '已覆盖同名文件：' : '上传成功：') . $name . '（' . ssApkSize($size) . '）',
        $name,
    ];
}

$action = isset($_POST['action']) ? (string)$_POST['action'] : '';
$message = '';
$messageType = 'ok';
$uploadedName = '';

switch ($action) {
    case 'save_maintenance':
    case 'save_announce':
    case 'save_update':
        $part = $action === 'save_maintenance' ? 'maintenance'
              : ($action === 'save_announce' ? 'announce' : 'update');
        list($ok, $message) = ssSaveAppControlPart($part, $_POST);
        if (!$ok) {
            $messageType = 'err';
        }
        break;

    case 'upload_apk':
        list($ok, $message, $uploadedName) = ssHandleApkUpload($_FILES['apk_file'] ?? null);
        if (!$ok) {
            $messageType = 'err';
        }
        break;
}

/** APP 控制当前状态 */
$appCtl = ssGetAppControl();
if ($appCtl === null) {
    $appCtl = [
        'maintenance_enabled' => 0, 'maintenance_notice' => '', 'announce_text' => '',
        'version_name' => '', 'version_code' => 0, 'apk_url' => '',
        'force_update' => 0, 'changelog' => '', 'updated_at' => '',
    ];
}

$e = static fn(string $s): string => htmlspecialchars($s, ENT_QUOTES, 'UTF-8');

/** 刚上传的文件（URL 里带的是混淆令牌，这里还原出来显示） */
$justUploaded = '';
if (isset($_GET['up'])) {
    $justUploaded = (string)(ssApkDeobfuscate((string)$_GET['up']) ?? '');
}

/** apk/ 目录里的所有 APK */
$apkFiles = ssApkList();
$apkDir   = ssApkDir();
$apkDirExists = is_dir($apkDir);
$apkDirWritable = $apkDirExists && is_writable($apkDir);
$uploadMax = (string)ini_get('upload_max_filesize');
$postMax   = (string)ini_get('post_max_size');

if ($_SERVER['REQUEST_METHOD'] === 'POST' && $message !== '') {
    // 保存后重定向，并把刚保存的那块带上，刷新页面还展开着
    $tab = '';
    if ($action === 'save_maintenance') {
        $tab = 'acc_maintenance';
    } elseif ($action === 'save_announce') {
        $tab = 'acc_announce';
    } elseif ($action === 'save_update') {
        $tab = 'acc_update';
    } elseif ($action === 'upload_apk') {
        $tab = 'acc_apk';
    }
    $up = ($uploadedName !== '') ? ('&up=' . urlencode(ssApkObfuscate($uploadedName))) : '';
    header('Location: admin.php?msg=' . urlencode($message) . '&t=' . $messageType
         . '&tab=' . $tab . $up . '#appctl');
    exit;
}
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>SS+ 家族站</title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    background:#f5f5f5; color:#111; line-height:1.6; padding:0 0 60px;
  }
  header { background:#fff; border-bottom:1px solid #ebebeb; padding:18px 0; }
  .wrap { max-width:760px; margin:0 auto; padding:0 20px; }
  header .wrap { display:flex; align-items:baseline; gap:12px; flex-wrap:wrap; }
  h1 { font-size:18px; font-weight:600; letter-spacing:.3px; }
  .card { background:#fff; border:1px solid #ebebeb; border-radius:14px; padding:22px; margin-top:16px; }
  h2 { font-size:15px; font-weight:600; margin-bottom:4px; }
  .desc { font-size:12.5px; color:#999; margin-bottom:14px; }
  .acts { display:grid; grid-template-columns:1fr 1fr; gap:14px; }
  @media (max-width:560px) { .acts { grid-template-columns:1fr; } }
  .act { display:block; text-decoration:none; border:1px solid #e2e2e2; border-radius:12px;
         padding:18px 20px; background:#fff; transition:all .15s; }
  .act:hover { border-color:#111; transform:translateY(-1px); box-shadow:0 2px 10px rgba(0,0,0,.06); }
  .act .t { font-size:15px; font-weight:600; color:#111; }
  .act .d { font-size:12.5px; color:#999; margin-top:4px; }
  .act .ic { font-size:20px; margin-bottom:8px; }
  /* ---------- APP 控制 ---------- */
  .acc { border:1px solid #eee; border-radius:12px; margin-top:10px; overflow:hidden; background:#fff; }
  .acc-head { width:100%; display:flex; align-items:center; justify-content:space-between; gap:10px;
              background:#fafafa; border:0; border-bottom:1px solid #eee; padding:13px 16px; cursor:pointer;
              font-size:13.5px; font-weight:600; color:#333; text-align:left; }
  .acc-head:hover { background:#f3f3f3; }
  .acc-head .acc-arrow { font-size:11px; color:#aaa; transition:transform .2s; }
  .acc-head.open .acc-arrow { transform:rotate(180deg); }
  .acc-body { padding:16px; }
  .toggle { position:relative; display:inline-block; width:44px; height:25px; vertical-align:middle;
            margin-right:9px; }
  .toggle input { opacity:0; width:0; height:0; }
  .toggle .track { position:absolute; left:0; right:0; top:0; bottom:0; background:#d6d6d6;
                   border-radius:25px; transition:background .2s; cursor:pointer; }
  .toggle .track::before { content:""; position:absolute; height:19px; width:19px; left:3px; bottom:3px;
                           background:#fff; border-radius:50%; transition:transform .2s;
                           box-shadow:0 1px 3px rgba(0,0,0,.28); }
  .toggle input:checked + .track { background:#111; }
  .toggle input:checked + .track::before { transform:translateX(19px); }
  .btn-save { border:0; border-radius:10px; padding:10px 22px; font-size:13.5px; font-weight:500;
              background:#111; color:#fff; cursor:pointer; transition:all .15s; }
  .btn-save:hover { opacity:.9; transform:translateY(-1px); box-shadow:0 2px 8px rgba(0,0,0,.14); }
  .sub-h { font-size:13.5px; font-weight:600; color:#333; margin:22px 0 2px; }
  .sub-h:first-of-type { margin-top:10px; }
  textarea {
    width:100%; border:1px solid #e2e2e2; border-radius:8px; padding:10px 12px; margin-top:6px;
    font-size:13.5px; font-family:inherit; background:#fcfcfc; color:#111; min-height:88px; resize:vertical;
  }
  textarea:focus { outline:none; border-color:#111; background:#fff; }
  .field { margin-top:12px; }
  .field label { display:block; font-size:12.5px; color:#666; }
  .grid2 { display:grid; grid-template-columns:1fr 1fr; gap:12px; margin-top:12px; }
  @media (max-width:560px) { .grid2 { grid-template-columns:1fr; } }
  .switch { display:flex; align-items:center; gap:8px; margin-top:12px; font-size:13.5px; color:#333; cursor:pointer; }
  .switch input { width:16px; height:16px; accent-color:#111; }

  /* ---------- 上传 APK 文件 ---------- */
  .apk-ok { margin-top:16px; padding:12px 14px; border:1px solid #bbf7d0; background:#f0fdf4; border-radius:8px; }
  .apk-ok-t { font-size:13px; color:#15803d; margin-bottom:7px; word-break:break-all; }
  .apk-url { font-family:ui-monospace,Menlo,Consolas,monospace; font-size:12px; color:#111;
             background:#fafafa; border:1px solid #e5e5e5; border-radius:6px; padding:8px 10px;
             word-break:break-all; line-height:1.6; }
  .apk-tip { font-size:11.5px; color:#888; margin-top:7px; }
  .apk-dir { font-size:12px; color:#999; margin-top:16px; }
  .apk-list { margin-top:12px; }
  .apk-empty { font-size:12.5px; color:#bbb; padding:10px 0; }
  .apk-table { width:100%; border-collapse:collapse; font-size:12.5px; }
  .apk-table th { text-align:left; font-weight:500; color:#999; padding:6px 8px; border-bottom:1px solid #eee; }
  .apk-table td { padding:8px; border-bottom:1px solid #f4f4f4; vertical-align:top; }
  .apk-name { word-break:break-all; }
  .apk-size, .apk-time { color:#888; white-space:nowrap; }
  .apk-get { border:1px solid #e0e0e0; background:#fff; color:#111; border-radius:6px;
             padding:5px 11px; font-size:12px; cursor:pointer; white-space:nowrap; }
  .apk-get:hover { border-color:#111; }
  .apk-table td .apk-url { margin-top:8px; max-width:340px; }

  /* ---------- 上传 APK 文件：手机适配 ---------- */
  @media (max-width:560px) {
    /* 表格改成卡片，一行一个文件 */
    .apk-table thead { display:none; }
    .apk-table, .apk-table tbody, .apk-table tr, .apk-table td { display:block; width:100%; }
    .apk-table tr { border:1px solid #eee; border-radius:10px; padding:10px 12px; margin-bottom:10px; }
    .apk-table td { display:flex; align-items:flex-start; gap:10px; padding:4px 0; border-bottom:0; }
    .apk-table td::before {
      content:attr(data-label); flex:0 0 52px; color:#999; font-size:12px; line-height:1.8;
    }
    .apk-table td.apk-act { display:block; }
    .apk-table td.apk-act::before { display:block; margin-bottom:6px; }
    .apk-table td .apk-url { max-width:100%; margin-top:8px; }
    .apk-get { width:100%; padding:8px 0; }
    /* 上传区：按钮和文件选择框占满宽度 */
    #acc_apk .bar button { width:100%; }
    #acc_apk input[type=file] { width:100%; }
    #acc_apk .apk-ok .apk-url { font-size:11.5px; }
  }
  .state { display:inline-block; font-size:11.5px; border-radius:999px; padding:1px 9px; margin-left:8px; }
  .state.on { background:#fef2f2; color:#991b1b; border:1px solid #fecaca; }
  .state.off { background:#f3f4f6; color:#6b7280; border:1px solid #e5e7eb; }
  .foot { text-align:center; font-size:12px; color:#aaa; margin-top:26px; }
  code { background:#f6f6f6; padding:2px 6px; border-radius:4px; font-size:12px; }

  /* ---------- 首页实况 ---------- */
  .live { display:grid; grid-template-columns:1fr 1fr; gap:14px; }
  @media (max-width:560px) { .live { grid-template-columns:1fr; } }
  .live .box { border:1px solid #eee; border-radius:12px; padding:16px 18px; background:#fcfcfc; }
  .live .box .k { font-size:12.5px; color:#999; }
  .live .box .v { font-size:34px; font-weight:600; letter-spacing:-.5px; margin-top:4px;
                  font-variant-numeric:tabular-nums; }
  .live .box .u { font-size:12px; color:#bbb; margin-left:4px; font-weight:400; }
  .live .foot { margin-top:14px; font-size:12px; color:#aaa; }
  .live .foot .chips { display:flex; flex-wrap:wrap; gap:8px; margin-top:9px; }
  .chip { display:inline-flex; align-items:center; gap:5px; background:#f6f6f6; border:1px solid #ececec;
          border-radius:999px; padding:3px 10px; font-size:12px; color:#555; }
  .chip.muted { color:#bbb; }

  /* ---------- 按钮 ---------- */
  .acts { display:grid; grid-template-columns:1fr 1fr; gap:14px; }
  @media (max-width:560px) { .acts { grid-template-columns:1fr; } }
  </style>
</head>
<body>

<header>
  <div class="wrap">
    <h1>SS+ 家族站</h1>
  </div>
</header>

<div class="wrap">

  <!-- ================= 实况 ================= -->
  <div class="card">
    <h2>实况</h2>
    <div class="desc">APP 与网站对接口的调用次数，每 1 秒自动刷新。</div>

    <?php if (!$stat['ready']): ?>
      <div class="live">
        <div class="box">
          <div class="k">API 共被调用</div>
          <div class="v">—</div>
        </div>
        <div class="box">
          <div class="k">今日已被调用</div>
          <div class="v">—</div>
        </div>
      </div>
      <div class="live-foot foot">统计未启用：请先访问一次 <code>install.php</code> 建立统计表
        <?php if (!empty($stat['error'])): ?>（<?php echo $e((string)$stat['error']); ?>）<?php endif; ?>
      </div>
    <?php else: ?>
      <div class="live">
        <div class="box">
          <div class="k">API 共被调用</div>
          <div class="v" id="st-total"><?php echo number_format($stat['total']); ?><span class="u">次</span></div>
        </div>
        <div class="box">
          <div class="k">今日已被调用</div>
          <div class="v" id="st-today"><?php echo number_format($stat['today']); ?><span class="u">次</span></div>
        </div>
      </div>
      <div class="foot">
        <div id="st-time">更新于 <?php echo $e($stat['updated_at']); ?></div>
      </div>
      <div class="acts" style="margin-top:14px;grid-template-columns:1fr">
        <a class="act" href="admin_logs.php">
          <div class="t">调用详情</div>
          <div class="d">查看全部调用记录：拉取 / 修改 / 编辑 / 删除 的次数、时间与来源 IP</div>
        </a>
      </div>
    <?php endif; ?>
  </div>

  <!-- ================= APP 控制 ================= -->
  <div class="card" id="appctl">
    <h2>APP 控制</h2>
    <div class="desc">这三项直接控制 APP 的行为，保存后 APP 立即读取生效（公告只在启动时弹一次）。</div>

    <!-- 维护开关 -->
    <div class="acc">
      <button type="button" class="acc-head" data-target="acc_maintenance">
        <span>维护开关
          <span class="state <?php echo $appCtl['maintenance_enabled'] ? 'on' : 'off'; ?>">
            <?php echo $appCtl['maintenance_enabled'] ? '维护中' : '正常'; ?>
          </span>
        </span>
        <span class="acc-arrow">▼</span>
      </button>
      <div class="acc-body" id="acc_maintenance">
        <div class="desc">开启后 APP 无法进入，只能退出 APP。维护公告为选填。</div>
        <form method="post">
          <input type="hidden" name="action" value="save_maintenance">
          <label class="switch">
            <span class="toggle"><input type="checkbox" name="maintenance_enabled" value="1"
              <?php echo $appCtl['maintenance_enabled'] ? 'checked' : ''; ?>><span class="track"></span></span>
            开启维护模式
          </label>
          <textarea name="maintenance_notice" placeholder="维护公告（选填，APP 维护页会显示）"><?php echo $e($appCtl['maintenance_notice']); ?></textarea>
          <div class="bar"><button type="submit" class="btn-save">保存维护设置</button></div>
        </form>
      </div>
    </div>

    <!-- 启动公告 -->
    <div class="acc">
      <button type="button" class="acc-head" data-target="acc_announce">
        <span>启动公告
          <span class="state <?php echo $appCtl['announce_text'] !== '' ? 'on' : 'off'; ?>">
            <?php echo $appCtl['announce_text'] !== '' ? '已设置' : '未设置'; ?>
          </span>
        </span>
        <span class="acc-arrow">▼</span>
      </button>
      <div class="acc-body" id="acc_announce">
        <div class="desc">只在 APP 启动时弹窗。留空则不弹；云端内容与 APP 本地缓存一致时也不弹。</div>
        <form method="post">
          <input type="hidden" name="action" value="save_announce">
          <textarea name="announce_text" placeholder="公告内容（选填）"><?php echo $e($appCtl['announce_text']); ?></textarea>
          <div class="bar"><button type="submit" class="btn-save">保存公告</button></div>
        </form>
      </div>
    </div>

    <!-- APK 更新 -->
    <div class="acc">
      <button type="button" class="acc-head" data-target="acc_update">
        <span>APK 更新
          <span class="state <?php echo $appCtl['version_name'] !== '' ? 'on' : 'off'; ?>">
            <?php echo $appCtl['version_name'] !== '' ? '版本名 ' . $e($appCtl['version_name']) : '未设置'; ?>
          </span>
        </span>
        <span class="acc-arrow">▼</span>
      </button>
      <div class="acc-body" id="acc_update">
        <div class="desc">
          云端版本号大于 APP 当前版本号时，APP 会弹窗提示更新。留空表示不提示更新。<br>
          版本号就是编译那天的日期（YYMMDD，比如 2026-12-22 编译 = 261222），纯数字比大小。<br>
          版本名固定 2.0.1，只作展示，不拿它比大小。<br>
          勾了「强制更新」就必须更新，不更新只能退出 APP；没勾则可以跳过。
        </div>
        <form method="post">
          <input type="hidden" name="action" value="save_update">
          <div class="field">
            <label>版本名（固定 2.0.1）</label>
            <input type="text" name="version_name" value="<?php echo $e($appCtl['version_name']); ?>">
          </div>
          <div class="field">
            <label>版本号（YYMMDD，如 261222）</label>
            <input type="text" name="version_code" value="<?php echo (int)$appCtl['version_code']; ?>">
          </div>
          <div class="field">
            <label>APK 下载链接（https://…/xxx.apk）</label>
            <input type="text" name="apk_url" value="<?php echo $e($appCtl['apk_url']); ?>">
          </div>
          <label class="switch">
            <span class="toggle"><input type="checkbox" name="force_update" value="1"
              <?php echo $appCtl['force_update'] ? 'checked' : ''; ?>><span class="track"></span></span>
            强制更新（不更新则退出 APP）
          </label>
          <div class="field">
            <label>更新内容（选填，APP 更新弹窗里显示）</label>
            <textarea name="changelog" placeholder="本次更新内容"><?php echo $e($appCtl['changelog']); ?></textarea>
          </div>
          <div class="bar"><button type="submit" class="btn-save">保存更新设置</button></div>
        </form>
      </div>
    </div>

    <!-- 上传 APK 文件 -->
    <div class="acc">
      <button type="button" class="acc-head" data-target="acc_apk">
        <span>上传 APK 文件
          <span class="state <?php echo count($apkFiles) > 0 ? 'on' : 'off'; ?>">
            <?php echo count($apkFiles) > 0 ? count($apkFiles) . ' 个文件' : '暂无文件'; ?>
          </span>
        </span>
        <span class="acc-arrow">▼</span>
      </button>
      <div class="acc-body" id="acc_apk">
        <div class="desc">
          上传的 APK 存在站点根目录的 <b>apk/</b> 文件夹里，文件名保持上传时的原样。<br>
          下载链接是<b>混淆过的</b>，页面上看不到真实文件名；把链接贴到「APK 更新」的下载链接那一栏，APP 就能正常更新。<br>
          单文件大小上限 <?php echo $e($uploadMax); ?>（服务器设置）。
        </div>

        <form method="post" enctype="multipart/form-data">
          <input type="hidden" name="action" value="upload_apk">
          <div class="field">
            <label>选择 APK 文件</label>
            <input type="file" name="apk_file" accept=".apk" required>
          </div>
          <div class="bar"><button type="submit" class="btn-save">上传</button></div>
        </form>

        <?php if ($justUploaded !== ''): ?>
          <div class="apk-ok">
            <div class="apk-ok-t">刚上传：<?php echo $e($justUploaded); ?></div>
            <div class="apk-url"><?php echo $e(ssApkDownloadUrl(ssApkObfuscate($justUploaded))); ?></div>
            <div class="apk-tip">链接已混淆，复制到「APK 更新」里的下载链接那一栏即可</div>
          </div>
        <?php endif; ?>

        <div class="apk-dir">
          apk/ 目录：<?php echo $apkDirExists ? '存在' : '不存在（上传时会自动创建）'; ?>
          · <?php echo $apkDirWritable ? '可写' : '不可写'; ?>
        </div>

        <div class="apk-list">
          <?php if (count($apkFiles) === 0): ?>
            <div class="apk-empty">apk/ 目录下还没有 APK 文件</div>
          <?php else: ?>
            <table class="apk-table">
              <thead>
                <tr><th>文件名</th><th>大小</th><th>上传时间</th><th>下载链接</th></tr>
              </thead>
              <tbody>
              <?php foreach ($apkFiles as $af): ?>
                <tr>
                  <td class="apk-name" data-label="文件名"><?php echo $e($af['name']); ?></td>
                  <td class="apk-size" data-label="大小"><?php echo $e(ssApkSize($af['size'])); ?></td>
                  <td class="apk-time" data-label="时间"><?php echo $e(ssApkTime($af['time'])); ?></td>
                  <td class="apk-act" data-label="链接">
                    <button type="button" class="apk-get" data-token="<?php echo $e(ssApkObfuscate($af['name'])); ?>">获取链接</button>
                    <div class="apk-url" style="display:none"></div>
                  </td>
                </tr>
              <?php endforeach; ?>
              </tbody>
            </table>
          <?php endif; ?>
        </div>
      </div>
    </div>
  </div>

  <!-- ================= 管理入口 ================= -->
  <div class="card">
    <h2>管理</h2>
    <div class="desc">点进去直接管理，改完立即用浏览器弹窗提示结果。</div>
    <div class="acts">
      <a class="act" href="admin_config.php">
        <div class="ic">⚙</div>
        <div class="t">SS+ 配置项管理</div>
        <div class="d">Boss 种类 / 预计星数 / 属性1 / 属性2</div>
      </a>
      <a class="act" href="admin_ids.php">
        <div class="ic">#</div>
        <div class="t">SS+ 数据 ID 管理</div>
        <div class="d">查看全部数据 · 重置 ID 自增 · 单独改 ID</div>
      </a>
    </div>
  </div>


</div>

<script>
(function () {
  var elTotal = document.getElementById('st-total');
  var elToday = document.getElementById('st-today');
  var elTime  = document.getElementById('st-time');
  if (!elTotal || !elToday) { return; }

  function refresh() {
    fetch('api/ss_stat.php?_=' + Date.now())
      .then(function (r) { return r.json(); })
      .then(function (d) {
        if (!d || !d.success || !d.ready) { return; }
        elTotal.innerHTML = Number(d.total).toLocaleString() + '<span class="u">次</span>';
        elToday.innerHTML = Number(d.today).toLocaleString() + '<span class="u">次</span>';
        elTime.textContent = '更新于 ' + d.updated_at;
      })
      .catch(function () { /* 忽略刷新失败 */ });
  }

  setInterval(refresh, 1000);
})();

// ---------- 操作结果弹窗 ----------
(function () {
  var p = new URLSearchParams(location.search);
  var m = p.get('msg');
  if (!m) { return; }
  window.alert(m);                     // 浏览器弹窗提示结果
  var u = new URL(location.href);
  u.searchParams.delete('msg');
  u.searchParams.delete('t');
  window.history.replaceState(null, '', u.toString());  // 清掉参数，刷新不再弹
})();

// ---------- APP 控制：折叠块（一次只展开一个） ----------
(function () {
  var heads = document.querySelectorAll('.acc-head');
  if (!heads.length) { return; }

  function closeAll() {
    for (var i = 0; i < heads.length; i++) {
      var b = document.getElementById(heads[i].getAttribute('data-target'));
      if (b) { b.style.display = 'none'; }
      heads[i].classList.remove('open');
    }
  }

  function openHead(h) {
    var b = document.getElementById(h.getAttribute('data-target'));
    if (b) { b.style.display = 'block'; }
    h.classList.add('open');
  }

  closeAll();

  for (var i = 0; i < heads.length; i++) {
    (function (h) {
      h.addEventListener('click', function () {
        var b = document.getElementById(h.getAttribute('data-target'));
        var wasOpen = b && b.style.display === 'block';
        closeAll();
        if (!wasOpen) { openHead(h); }
      });
    })(heads[i]);
  }

  // APK 列表：点「获取链接」显示混淆后的下载链接
  var apkBtns = document.querySelectorAll('.apk-get');
  for (var k = 0; k < apkBtns.length; k++) {
    apkBtns[k].addEventListener('click', function () {
      var box = this.parentNode.querySelector('.apk-url');
      if (!box) { return; }
      box.textContent = location.origin + '/apk_dl.php?t=' + encodeURIComponent(this.getAttribute('data-token'));
      box.style.display = 'block';
    });
  }

  // 刚保存的那块自动展开
  var tab = new URLSearchParams(location.search).get('tab');
  if (tab) {
    for (var j = 0; j < heads.length; j++) {
      if (heads[j].getAttribute('data-target') === tab) {
        openHead(heads[j]);
        break;
      }
    }
  }
})();
</script>

</body>
</html>
