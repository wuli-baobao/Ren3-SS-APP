<?php
/**
 * SS+ 数据 ID 管理
 * 站点：<你的域名>/admin_ids.php
 *
 * 功能：
 *   - 查看当前全部 SS+ 数据
 *   - 重置 ID 自增：把所有 ID 按当前顺序重排成 1、2、3…
 *   - 单独修改任意一条数据的 ID 数字
 *
 * 说明：这里只能改 ID，其它内容请回 APP 里改。
 * 操作结果用浏览器弹窗提示（POST → 重定向 → GET，刷新不会重复提交）。
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';


$message = '';
$messageType = 'ok';

/** 数据库连接（HTML 页面用，连不上返回 null 而不是直接退出） */
$db = tryGetDbConnection();

$action = isset($_POST['action']) ? (string)$_POST['action'] : '';

switch ($action) {
    // ---------- 重置 ID 自增：把所有 ID 按原顺序重排为 1、2、3… ----------
    case 'reset_ids':
        if ($db === null) {
            $message = '数据库连接失败，无法重置 ID';
            $messageType = 'err';
            break;
        }
        try {
            $oldIds = $db->query('SELECT id FROM `ss_plus` ORDER BY id ASC')->fetchAll(PDO::FETCH_COLUMN);
            $count = count($oldIds);
            if ($count === 0) {
                $message = '当前没有数据，无需重置';
                break;
            }
            $db->beginTransaction();
            // 先整体搬到临时区，避免主键冲突
            $db->exec('UPDATE `ss_plus` SET id = id + 1000000');
            $stmt = $db->prepare('UPDATE `ss_plus` SET id = :new WHERE id = :old');
            $next = 1;
            foreach ($oldIds as $oldId) {
                $stmt->execute([':new' => $next, ':old' => (int)$oldId + 1000000]);
                $next++;
            }
            $db->commit();
            // 同步自增计数器（DDL 会隐式提交，放在事务外）
            $db->exec('ALTER TABLE `ss_plus` AUTO_INCREMENT = ' . $next);
            $message = '已重置 ID：共 ' . $count . ' 条，现为 1 ~ ' . ($next - 1)
                     . '，以后新增从 ' . $next . ' 开始';
        } catch (Throwable $e) {
            if ($db->inTransaction()) {
                $db->rollBack();
            }
            $message = '重置失败：' . $e->getMessage();
            $messageType = 'err';
        }
        break;

    // ---------- 单独修改某条数据的 ID ----------
    case 'set_id':
        $oldId = isset($_POST['old_id']) ? (int)$_POST['old_id'] : 0;
        $newId = isset($_POST['new_id']) ? (int)$_POST['new_id'] : 0;
        if ($db === null) {
            $message = '数据库连接失败，无法修改 ID';
            $messageType = 'err';
        } elseif ($oldId <= 0) {
            $message = '原 ID 无效';
            $messageType = 'err';
        } elseif ($newId <= 0) {
            $message = '新 ID 必须是正整数';
            $messageType = 'err';
        } elseif ($oldId === $newId) {
            $message = 'ID 没有变化';
        } else {
            try {
                $db->beginTransaction();
                $chk = $db->prepare('SELECT id FROM `ss_plus` WHERE id = :id');
                $chk->execute([':id' => $oldId]);
                if ($chk->fetchColumn() === false) {
                    $db->rollBack();
                    $message = '原 ID ' . $oldId . ' 不存在';
                    $messageType = 'err';
                    break;
                }
                $chk->execute([':id' => $newId]);
                $targetTaken = $chk->fetchColumn() !== false;

                $up = $db->prepare('UPDATE `ss_plus` SET id = :new WHERE id = :old');
                if ($targetTaken) {
                    // 目标 ID 已被占用 —— 两条互换（先用负数做中转，避免主键冲突）
                    $up->execute([':new' => -$oldId, ':old' => $oldId]);
                    $up->execute([':new' => $oldId, ':old' => $newId]);
                    $up->execute([':new' => $newId, ':old' => -$oldId]);
                    $message = '已交换 ID：' . $oldId . ' ↔ ' . $newId;
                } else {
                    $up->execute([':new' => $newId, ':old' => $oldId]);
                    $message = '已把 ID ' . $oldId . ' 改为 ' . $newId;
                }
                $db->commit();
            } catch (Throwable $e) {
                if ($db->inTransaction()) {
                    $db->rollBack();
                }
                $message = '修改失败：' . $e->getMessage();
                $messageType = 'err';
            }
        }
        break;
}

/** SS+ 数据列表（放在操作之后，保证改完立即看到新值） */
$rows = [];
$dbError = '';
if ($db !== null) {
    try {
        $rows = $db->query(
            'SELECT id, boss_type, expected_stars, leader, member1, member2, member3, member4,
                    weight, is_visible, note, expiration_time, created_at
             FROM `ss_plus` ORDER BY id ASC'
        )->fetchAll(PDO::FETCH_ASSOC);
    } catch (Throwable $e) {
        $dbError = $e->getMessage();
    }
}

/**
 * 操作完成后重定向到 GET（PRG）：
 *   - 浏览器弹窗提示结果，不再在屏幕上方显示消息条
 *   - 刷新页面不会重复执行刚才的操作
 */
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $tip = ($message !== '') ? $message : '操作完成';
    header('Location: admin_ids.php?msg=' . urlencode($tip) . '&t=' . $messageType);
    exit;
}

$e = static fn(string $s): string => htmlspecialchars($s, ENT_QUOTES, 'UTF-8');
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>数据 ID 管理 · SS+ 家族站</title>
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
  input[type=number] {
    border:1px solid #e2e2e2; border-radius:8px; padding:10px 12px;
    font-size:13.5px; font-family:inherit; background:#fcfcfc; color:#111;
  }
  input[type=number]:focus { outline:none; border-color:#111; background:#fff; }
  button { border:0; border-radius:8px; padding:9px 16px; font-size:13.5px; cursor:pointer;
           background:#111; color:#fff; font-weight:500; }
  button:hover { opacity:.85; }
  .bar { display:flex; gap:10px; align-items:center; margin-top:14px; flex-wrap:wrap; }
  .msg { border-radius:10px; padding:11px 14px; font-size:13.5px; margin-top:16px; }
  .msg.ok { background:#f0fdf4; color:#166534; border:1px solid #bbf7d0; }
  .msg.err { background:#fef2f2; color:#991b1b; border:1px solid #fecaca; }

  .table-wrap { border:1px solid #eee; border-radius:10px; overflow:auto; max-height:600px; margin-top:12px; }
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
  .empty { padding:14px; color:#bbb; font-size:13px; text-align:center; }
  .foot { text-align:center; font-size:12px; color:#aaa; margin-top:26px; }
  code { background:#f6f6f6; padding:2px 6px; border-radius:4px; font-size:12px; }
</style>
</head>
<body>

<header>
  <div class="wrap">
    <h1>SS+ 数据 ID 管理</h1>
    <a href="admin.php" style="margin-left:auto;font-size:13px;color:#111;text-decoration:none;border:1px solid #e2e2e2;border-radius:8px;padding:6px 12px">← 返回首页</a>
  </div>
</header>

<div class="wrap">

  <div class="card">
    <h2>SS+ 数据 ID 管理</h2>
    <div class="desc">
      下方是当前全部 SS+ 数据，这里只能改 <b>ID 数字</b>，其它内容不受影响。<br>
      「重置 ID 自增」会把所有 ID 按现在的先后顺序重排成 1、2、3…，删除过数据后用来把编号排整齐；
      重排不会改动任何 SS+ 内容，以后新增的数据从最大 ID + 1 开始。
    </div>

    <div class="bar">
      <form method="post" onsubmit="return confirm('确定把所有 ID 重排为 1、2、3…？此操作不可撤销。');">
        <input type="hidden" name="action" value="reset_ids">
        <button type="submit">重置 ID 自增</button>
      </form>
    </div>

    <?php if ($db === null): ?>
      <div class="msg err">数据库连接失败，ID 管理功能不可用。请检查 db_config.php 里的数据库配置。</div>
    <?php elseif ($dbError !== ''): ?>
      <div class="msg err">读取数据失败：<?php echo $e($dbError); ?></div>
    <?php elseif (count($rows) === 0): ?>
      <div class="table-wrap"><div class="empty">当前没有 SS+ 数据</div></div>
    <?php else: ?>
      <div class="table-wrap">
        <table class="tbl">
          <thead>
            <tr>
              <th>ID</th>
              <th>Boss</th>
              <th>星数</th>
              <th>车头</th>
              <th>队员</th>
              <th>属性</th>
              <th>到期时间</th>
              <th>状态</th>
              <th>改 ID</th>
            </tr>
          </thead>
          <tbody>
            <?php foreach ($rows as $r): ?>
              <?php
                $members = array_filter([
                    (string)($r['member1'] ?? ''),
                    (string)($r['member2'] ?? ''),
                    (string)($r['member3'] ?? ''),
                    (string)($r['member4'] ?? ''),
                ], static fn(string $v): bool => $v !== '');
                $expire = (string)($r['expiration_time'] ?? '');
              ?>
              <tr>
                <td class="idc"><?php echo (int)$r['id']; ?></td>
                <td><?php echo $e((string)$r['boss_type']); ?></td>
                <td class="nowrap"><?php echo $e((string)$r['expected_stars']); ?>★</td>
                <td class="nowrap"><?php echo $e((string)$r['leader']); ?></td>
                <td><?php echo $e(implode(' / ', $members)); ?></td>
                <td><?php echo $e((string)($r['note'] ?? '')); ?></td>
                <td class="nowrap"><?php echo $expire === '' ? '无限' : $e($expire); ?></td>
                <td>
                  <?php if ((int)$r['is_visible'] === 1): ?>
                    <span class="pill">显示</span>
                  <?php else: ?>
                    <span class="pill off">隐藏</span>
                  <?php endif; ?>
                </td>
                <td>
                  <form method="post" class="idf">
                    <input type="hidden" name="action" value="set_id">
                    <input type="hidden" name="old_id" value="<?php echo (int)$r['id']; ?>">
                    <input type="number" name="new_id" min="1" step="1" value="<?php echo (int)$r['id']; ?>">
                    <button type="submit">改</button>
                  </form>
                </td>
              </tr>
            <?php endforeach; ?>
          </tbody>
        </table>
      </div>
    <?php endif; ?>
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
