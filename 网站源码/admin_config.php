<?php
/**
 * SS+ 配置项管理
 * 站点：<你的域名>/admin_config.php
 *
 * 功能：
 *   - 单条添加 / 删除配置项：Boss 种类 / 预计星数 / 属性1 / 属性2（即时生效）
 *   - 已有配置一行一条显示
 *   - 保存后写出 api/ss_config.json，APP 拉取即可生效
 *
 * 注：SS+ 数据 ID 管理在另一个页面 admin_ids.php
 *
 * 无密码（与旧 pzxg.php 保持一致）。
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';


$config = ssLoadConfig();

$message = '';
$messageType = 'ok';

$action = isset($_POST['action']) ? (string)$_POST['action'] : '';

/** 只有配置真的被改动了才写配置文件（纯浏览不写） */
$configChanged = false;

switch ($action) {
    case 'add_boss':
        $name = isset($_POST['name']) ? trim((string)$_POST['name']) : '';
        if ($name === '') {
            $message = 'Boss 名称不能为空';
            $messageType = 'err';
        } elseif (in_array($name, $config['boss_types'], true)) {
            $message = 'Boss【' . $name . '】已存在';
            $messageType = 'err';
        } else {
            $config['boss_types'][] = $name;
            $configChanged = true;
            $message = '已添加 Boss【' . $name . '】';
        }
        break;

    case 'del_boss':
        $name = isset($_POST['name']) ? (string)$_POST['name'] : '';
        $k = array_search($name, $config['boss_types'], true);
        if ($k === false) {
            $message = 'Boss 不存在';
            $messageType = 'err';
        } else {
            array_splice($config['boss_types'], $k, 1);
            $configChanged = true;
            $message = '已删除 Boss【' . $name . '】';
        }
        break;

    case 'add_star':
        $star = isset($_POST['star']) ? trim((string)$_POST['star']) : '';
        if ($star === '') {
            $message = '星数不能为空';
            $messageType = 'err';
        } elseif (in_array($star, $config['stars'], true)) {
            $message = '星数【' . $star . '】已存在';
            $messageType = 'err';
        } else {
            $config['stars'][] = $star;
            $configChanged = true;
            $message = '已添加星数【' . $star . '】';
        }
        break;

    case 'del_star':
        $star = isset($_POST['star']) ? (string)$_POST['star'] : '';
        $k = array_search($star, $config['stars'], true);
        if ($k === false) {
            $message = '星数不存在';
            $messageType = 'err';
        } else {
            array_splice($config['stars'], $k, 1);
            $configChanged = true;
            $message = '已删除星数【' . $star . '】';
        }
        break;

    case 'add_attr1':
        $name = isset($_POST['name']) ? trim((string)$_POST['name']) : '';
        if ($name === '') {
            $message = '属性1 不能为空';
            $messageType = 'err';
        } elseif (in_array($name, $config['attr1'], true)) {
            $message = '属性1【' . $name . '】已存在';
            $messageType = 'err';
        } else {
            $config['attr1'][] = $name;
            $configChanged = true;
            $message = '已添加属性1【' . $name . '】';
        }
        break;

    case 'del_attr1':
        $name = isset($_POST['name']) ? (string)$_POST['name'] : '';
        $k = array_search($name, $config['attr1'], true);
        if ($k === false) {
            $message = '属性1 不存在';
            $messageType = 'err';
        } else {
            array_splice($config['attr1'], $k, 1);
            $configChanged = true;
            $message = '已删除属性1【' . $name . '】';
        }
        break;

    case 'add_attr2':
        $name = isset($_POST['name']) ? trim((string)$_POST['name']) : '';
        if ($name === '') {
            $message = '属性2 不能为空';
            $messageType = 'err';
        } elseif (in_array($name, $config['attr2'], true)) {
            $message = '属性2【' . $name . '】已存在';
            $messageType = 'err';
        } else {
            $config['attr2'][] = $name;
            $configChanged = true;
            $message = '已添加属性2【' . $name . '】';
        }
        break;

    case 'del_attr2':
        $name = isset($_POST['name']) ? (string)$_POST['name'] : '';
        $k = array_search($name, $config['attr2'], true);
        if ($k === false) {
            $message = '属性2 不存在';
            $messageType = 'err';
        } else {
            array_splice($config['attr2'], $k, 1);
            $configChanged = true;
            $message = '已删除属性2【' . $name . '】';
        }
        break;

}

if ($configChanged) {
    $writeErr = '';
    if (!ssSaveConfig($config, $writeErr)) {
        $message = '写入配置文件失败：' . $writeErr;
        $messageType = 'err';
    }
}

/** 配置文件状态（诊断用） */
$cfgStatus = ssConfigFileStatus();

/**
 * 操作完成后重定向到 GET（PRG）：
 *   - 浏览器弹窗提示结果，不再在屏幕上方显示消息条
 *   - 刷新页面不会重复执行刚才的操作
 */
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $anchor = '#config';
    $tip = ($message !== '') ? $message : '操作完成';
    header('Location: admin_config.php?msg=' . urlencode($tip) . '&t=' . $messageType . $anchor);
    exit;
}

$e = static fn(string $s): string => htmlspecialchars($s, ENT_QUOTES, 'UTF-8');
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>配置项管理 · SS+ 家族站</title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    background:#f5f5f5; color:#111; line-height:1.6; padding:0 0 60px;
  }
  header { background:#fff; border-bottom:1px solid #ebebeb; padding:18px 0; position:sticky; top:0; z-index:10; }
  .wrap { max-width:960px; margin:0 auto; padding:0 20px; }
  header .wrap { display:flex; align-items:baseline; gap:12px; flex-wrap:wrap; }
  h1 { font-size:18px; font-weight:600; letter-spacing:.3px; }
  .tag { font-size:12px; color:#999; }
  .card { background:#fff; border:1px solid #ebebeb; border-radius:14px; padding:22px; margin-top:16px; }
  h2 { font-size:15px; font-weight:600; margin-bottom:4px; }
  .desc { font-size:12.5px; color:#999; margin-bottom:12px; }
  input[type=text], input[type=number] {
    border:1px solid #e2e2e2; border-radius:8px; padding:10px 12px;
    font-size:13.5px; font-family:inherit; background:#fcfcfc; color:#111;
  }
  input[type=text] { width:100%; }
  input[type=text]:focus, input[type=number]:focus { outline:none; border-color:#111; background:#fff; }
  button { border:0; border-radius:8px; padding:9px 16px; font-size:13.5px; cursor:pointer;
           background:#111; color:#fff; font-weight:500; }
  button:hover { opacity:.85; }
  button.ghost { background:#fff; color:#111; border:1px solid #e2e2e2; }
  .bar { display:flex; gap:10px; align-items:center; margin-top:14px; flex-wrap:wrap; }

  /* ---------- 配置列表：一条一行 ---------- */
  .list { border:1px solid #eee; border-radius:10px; overflow:hidden; margin-top:12px; }
  .list .row { display:flex; align-items:center; justify-content:space-between; gap:12px;
               padding:10px 14px; border-bottom:1px solid #f4f4f4; font-size:13.5px; }
  .list .row:last-child { border-bottom:0; }
  .list .row:nth-child(even) { background:#fafafa; }
  .list .row .nm { flex:1; word-break:break-all; }
  .list .row .tagx { font-size:12px; color:#aaa; margin-right:8px; }
  .list .empty { padding:14px; color:#bbb; font-size:13px; text-align:center; }
  .list .x { border:0; background:transparent; color:#bbb; cursor:pointer;
             font-size:17px; line-height:1; padding:0 4px; }
  .list .x:hover { color:#dc2626; }

  .msg { border-radius:10px; padding:11px 14px; font-size:13.5px; margin-top:16px; }
  .msg.ok { background:#f0fdf4; color:#166534; border:1px solid #bbf7d0; }
  .msg.err { background:#fef2f2; color:#991b1b; border:1px solid #fecaca; }

  /* ---------- ID 管理 ---------- */
  .table-wrap { border:1px solid #eee; border-radius:10px; overflow:auto; max-height:520px; margin-top:12px; }
  table.tbl { width:100%; border-collapse:collapse; font-size:13px; }
  table.tbl th { position:sticky; top:0; background:#fafafa; text-align:left; font-weight:600;
                 color:#666; padding:9px 10px; border-bottom:1px solid #eee; white-space:nowrap; }
  table.tbl td { padding:8px 10px; border-bottom:1px solid #f4f4f4; vertical-align:middle; }
  table.tbl tr:last-child td { border-bottom:0; }
  table.tbl tr:nth-child(even) td { background:#fcfcfc; }
  table.tbl td.idc { font-variant-numeric:tabular-nums; color:#888; width:52px; }
  table.tbl td.nowrap { white-space:nowrap; }
  form.idf { display:flex; gap:6px; align-items:center; }
  form.idf input[type=number] { width:76px; padding:6px 8px; text-align:center; }
  form.idf button { padding:6px 12px; font-size:12.5px; }
  .pill { display:inline-block; padding:1px 8px; border-radius:999px; font-size:11.5px;
          background:#f0fdf4; color:#166534; border:1px solid #bbf7d0; }
  .pill.off { background:#f3f4f6; color:#6b7280; border-color:#e5e7eb; }
  .foot { text-align:center; font-size:12px; color:#aaa; margin-top:26px; }
  code { background:#f6f6f6; padding:2px 6px; border-radius:4px; font-size:12px; }
</style>
</head>
<body>

<header>
  <div class="wrap">
    <h1>SS+ 配置项管理</h1>
    <a href="admin.php" style="margin-left:auto;font-size:13px;color:#111;text-decoration:none;border:1px solid #e2e2e2;border-radius:8px;padding:6px 12px">← 返回首页</a>
  </div>
</header>

<div class="wrap">

  <!-- ================= 配置项管理 ================= -->
  <div class="card" id="config">
    <h2>配置项管理</h2>
    <div class="desc">改动即时保存，APP 下拉刷新即可生效。已有配置一条一行显示。</div>

    <!-- Boss -->
    <h2 style="margin-top:18px">Boss 种类（<?php echo count($config['boss_types']); ?>）</h2>
    <div class="desc">APP 里 Boss 种类下拉框的数据源。</div>
    <form method="post" class="bar">
      <input type="hidden" name="action" value="add_boss">
      <input type="text" name="name" placeholder="Boss 名称" style="flex:1;min-width:160px">
      <button type="submit">添加</button>
    </form>
    <div class="list">
      <?php if (count($config['boss_types']) === 0): ?>
        <div class="empty">暂无数据</div>
      <?php endif; ?>
      <?php foreach ($config['boss_types'] as $b): ?>
        <div class="row">
          <span class="nm"><?php echo $e($b); ?></span>
          <form method="post">
            <input type="hidden" name="action" value="del_boss">
            <input type="hidden" name="name" value="<?php echo $e($b); ?>">
            <button class="x" type="submit" title="删除">&times;</button>
          </form>
        </div>
      <?php endforeach; ?>
    </div>

    <!-- 星数 -->
    <h2 style="margin-top:22px">预计星数（<?php echo count($config['stars']); ?>）</h2>
    <div class="desc">APP 里预计星数下拉框的数据源。</div>
    <form method="post" class="bar">
      <input type="hidden" name="action" value="add_star">
      <input type="text" name="star" placeholder="星数，如 6" style="flex:1;min-width:160px">
      <button type="submit">添加</button>
    </form>
    <div class="list">
      <?php if (count($config['stars']) === 0): ?>
        <div class="empty">暂无数据</div>
      <?php endif; ?>
      <?php foreach ($config['stars'] as $s): ?>
        <div class="row">
          <span class="nm"><?php echo $e($s); ?>★</span>
          <form method="post">
            <input type="hidden" name="action" value="del_star">
            <input type="hidden" name="star" value="<?php echo $e($s); ?>">
            <button class="x" type="submit" title="删除">&times;</button>
          </form>
        </div>
      <?php endforeach; ?>
    </div>

    <!-- 属性1 -->
    <h2 style="margin-top:22px">属性1（<?php echo count($config['attr1']); ?>）</h2>
    <div class="desc">抗风 / 抗雷 / 抗水 / 抗火等。</div>
    <form method="post" class="bar">
      <input type="hidden" name="action" value="add_attr1">
      <input type="text" name="name" placeholder="属性1 名称" style="flex:1;min-width:160px">
      <button type="submit">添加</button>
    </form>
    <div class="list">
      <?php if (count($config['attr1']) === 0): ?>
        <div class="empty">暂无数据</div>
      <?php endif; ?>
      <?php foreach ($config['attr1'] as $a): ?>
        <div class="row">
          <span class="nm"><?php echo $e($a); ?></span>
          <form method="post">
            <input type="hidden" name="action" value="del_attr1">
            <input type="hidden" name="name" value="<?php echo $e($a); ?>">
            <button class="x" type="submit" title="删除">&times;</button>
          </form>
        </div>
      <?php endforeach; ?>
    </div>

    <!-- 属性2 -->
    <h2 style="margin-top:22px">属性2（<?php echo count($config['attr2']); ?>）</h2>
    <div class="desc">坚韧 / 愤怒等。</div>
    <form method="post" class="bar">
      <input type="hidden" name="action" value="add_attr2">
      <input type="text" name="name" placeholder="属性2 名称" style="flex:1;min-width:160px">
      <button type="submit">添加</button>
    </form>
    <div class="list">
      <?php if (count($config['attr2']) === 0): ?>
        <div class="empty">暂无数据</div>
      <?php endif; ?>
      <?php foreach ($config['attr2'] as $a): ?>
        <div class="row">
          <span class="nm"><?php echo $e($a); ?></span>
          <form method="post">
            <input type="hidden" name="action" value="del_attr2">
            <input type="hidden" name="name" value="<?php echo $e($a); ?>">
            <button class="x" type="submit" title="删除">&times;</button>
          </form>
        </div>
      <?php endforeach; ?>
    </div>
  </div>

</div>

<script>
(function () {
  var p = new URLSearchParams(location.search);
  var m = p.get('msg');
  if (!m) { return; }
  window.alert(m);                       // 浏览器弹窗提示结果
  var u = new URL(location.href);
  u.searchParams.delete('msg');
  u.searchParams.delete('t');
  window.history.replaceState(null, '', u.toString());   // 清掉参数，刷新不再弹
})();
</script>

</body>
</html>
