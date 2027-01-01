<?php
/**
 * 数据库初始化脚本
 * 站点：<你的域名>/
 *
 * 只做一件事：建好 SS+ 数据表（以及配置文件）。
 * 可重复访问 —— 只增不改，不会清空已有数据。
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';

$steps   = [];
$success = true;

try {
    $conn = getDbConnection();

    // ---------- 1. 建 SS+ 数据表 ----------
    $sql = "CREATE TABLE IF NOT EXISTS `ss_plus` (
        `id` int(11) NOT NULL AUTO_INCREMENT,
        `boss_type` varchar(100) NOT NULL COMMENT 'Boss种类',
        `expected_stars` varchar(50) NOT NULL COMMENT '预计星数',
        `leader` varchar(100) NOT NULL COMMENT '车头',
        `member1` varchar(100) DEFAULT NULL COMMENT '队员1',
        `member2` varchar(100) DEFAULT NULL COMMENT '队员2',
        `member3` varchar(100) DEFAULT NULL COMMENT '队员3',
        `member4` varchar(100) DEFAULT NULL COMMENT '队员4',
        `weight` int(11) DEFAULT '0' COMMENT '排序权重',
        `is_visible` tinyint(1) DEFAULT '1' COMMENT '是否显示',
        `note` varchar(500) DEFAULT '' COMMENT '备注',
        `expiration_time` datetime DEFAULT NULL COMMENT '到期时间',
        `created_at` timestamp DEFAULT CURRENT_TIMESTAMP,
        PRIMARY KEY (`id`),
        KEY `idx_weight` (`weight`),
        KEY `idx_expire` (`expiration_time`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";

    $conn->exec($sql);
    $steps[] = ['ok' => true, 'text' => 'SS+ 数据表 ss_plus 已就绪'];

    // ---------- 2. API 调用统计表 ----------
    $sqlStat = "CREATE TABLE IF NOT EXISTS `ss_api_stat` (
        `id` int(11) NOT NULL AUTO_INCREMENT,
        `day` varchar(10) NOT NULL COMMENT '日期 YYYY-MM-DD',
        `api` varchar(50) NOT NULL COMMENT '接口名',
        `cnt` int(11) NOT NULL DEFAULT '0' COMMENT '调用次数',
        PRIMARY KEY (`id`),
        UNIQUE KEY `uk_day_api` (`day`,`api`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";

    $conn->exec($sqlStat);
    $steps[] = ['ok' => true, 'text' => 'API 调用统计表 ss_api_stat 已就绪'];

    // ---------- 3. API 调用明细表（记录不可删除） ----------
    $conn->exec(ssApiLogTableSql());
    $steps[] = ['ok' => true, 'text' => 'API 调用明细表 ss_api_log 已就绪'];

    // ---------- 4. APP 控制状态表（维护 / 公告 / APK 更新） ----------
    $conn->exec(ssAppControlTableSql());
    $conn->exec('INSERT IGNORE INTO ss_app_control (id) VALUES (1)');
    $steps[] = ['ok' => true, 'text' => 'APP 控制状态表 ss_app_control 已就绪'];

    // ---------- 5. APP 控制表补列（版本号） ----------
    ssAppControlMigrate($conn);
    $steps[] = ['ok' => true, 'text' => 'APP 控制表 version_code 已就绪'];

    // ---------- 6. 老库升级：补字段 ----------
    $columns = [
        'expiration_time' => "ALTER TABLE `ss_plus` ADD COLUMN `expiration_time` datetime DEFAULT NULL COMMENT '到期时间'",
        'note'            => "ALTER TABLE `ss_plus` ADD COLUMN `note` varchar(500) DEFAULT '' COMMENT '备注'",
    ];
    foreach ($columns as $name => $alter) {
        $check = $conn->prepare(
            'SELECT COUNT(*) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = ? AND TABLE_NAME = \'ss_plus\' AND COLUMN_NAME = ?'
        );
        $check->execute([DB_NAME, $name]);
        if ((int)$check->fetchColumn() === 0) {
            $conn->exec($alter);
            $steps[] = ['ok' => true, 'text' => '补齐字段 ' . $name];
        } else {
            $steps[] = ['ok' => true, 'text' => '字段 ' . $name . ' 已存在'];
        }
    }

    // ---------- 7. 生成配置文件 ----------
    $cfg = ssLoadConfig();   // 不存在会自动按默认值创建
    ssSaveConfig($cfg);
    $steps[] = ['ok' => true, 'text' => '配置文件 api/ss_config.json 已就绪'];

    // ---------- 8. 现状统计 ----------
    $count = (int)$conn->query('SELECT COUNT(*) FROM `ss_plus`')->fetchColumn();
    $steps[] = ['ok' => true, 'text' => '当前已有 ' . $count . ' 条 SS+ 数据'];
} catch (Throwable $e) {
    $success = false;
    $steps[]  = ['ok' => false, 'text' => '失败：' . $e->getMessage()];
}
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>初始化 · SS+ 家族站</title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    background:#f5f5f5; color:#111; min-height:100vh;
    display:flex; align-items:center; justify-content:center; padding:24px;
  }
  .card { background:#fff; width:100%; max-width:560px; border-radius:16px; padding:32px;
          box-shadow:0 2px 16px rgba(0,0,0,.06); border:1px solid #ececec; }
  h1 { font-size:20px; font-weight:600; letter-spacing:.5px; margin-bottom:6px; }
  .sub { font-size:13px; color:#888; margin-bottom:24px; }
  .row { display:flex; gap:10px; align-items:flex-start; font-size:14px; line-height:1.7;
         padding:9px 0; border-bottom:1px solid #f2f2f2; }
  .row:last-child { border-bottom:0; }
  .mark { flex:0 0 18px; font-size:14px; }
  .ok .mark { color:#16a34a; }
  .bad .mark { color:#dc2626; }
  .bad { color:#dc2626; }
  .bar { height:4px; background:#f0f0f0; border-radius:2px; margin:20px 0 24px; overflow:hidden; }
  .bar i { display:block; height:100%; width:<?php echo $success ? '100%' : '60%'; ?>;
           background:<?php echo $success ? '#16a34a' : '#dc2626'; ?>; }
  .btns { display:flex; gap:10px; }
  a.btn { flex:1; text-align:center; padding:11px 0; border-radius:8px; text-decoration:none;
          font-size:14px; font-weight:500; background:#111; color:#fff; }
  a.btn.ghost { background:#fff; color:#111; border:1px solid #e0e0e0; }
  .tip { margin-top:18px; font-size:12px; color:#aaa; line-height:1.7; }
</style>
</head>
<body>
<div class="card">
  <h1>SS+ 家族站 · 数据库初始化</h1>
  <div class="sub"><?php echo htmlspecialchars((string)($_SERVER['HTTP_HOST'] ?? '你的域名'), ENT_QUOTES, 'UTF-8'); ?></div>

  <div class="bar"><i></i></div>

  <?php foreach ($steps as $s): ?>
    <div class="row <?php echo $s['ok'] ? 'ok' : 'bad'; ?>">
      <span class="mark"><?php echo $s['ok'] ? '✓' : '✗'; ?></span>
      <span><?php echo htmlspecialchars($s['text'], ENT_QUOTES, 'UTF-8'); ?></span>
    </div>
  <?php endforeach; ?>

  <div class="btns">
    <a class="btn" href="admin.php">打开配置后台</a>
    <a class="btn ghost" href="api/ss_list.php?key=在此填入你自己的密钥">测试列表接口</a>
  </div>

  <div class="tip">
    本脚本可重复访问，只建表 / 补字段，不会清空已有数据。<br>
    部署完成后请删除或限制本文件的访问权限。
  </div>
</div>
</body>
</html>
