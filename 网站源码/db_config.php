<?php
/**
 * 数据库 + 接口密钥 配置
 * 站点：<你的域名>/
 *
 * 凭据优先读环境变量（推荐在 Kangle 面板里设置），未设置时使用下面的默认值。
 * 环境变量名：SS_DB_HOST / SS_DB_USER / SS_DB_PASS / SS_DB_NAME / SS_API_KEY
 */

declare(strict_types=1);

define('DB_HOST', getenv('SS_DB_HOST') ?: '');
define('DB_USER', getenv('SS_DB_USER') ?: '');
define('DB_PASS', getenv('SS_DB_PASS') ?: '');
define('DB_NAME', getenv('SS_DB_NAME') ?: '');
define('DB_CHARSET', 'utf8mb4');

/** APP 访问接口用的钥匙，APP 与本文件必须一致 */
define('SS_API_KEY', getenv('SS_API_KEY') ?: '');

/** 配置文件（供 APP 拉取配置项） */
define('SS_CONFIG_FILE', __DIR__ . '/api/ss_config.json');

/**
 * 取数据库连接（PDO + 预处理）
 * @return PDO
 */
function getDbConnection(): PDO
{
    static $conn = null;

    if ($conn === null) {
        $dsn = 'mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=' . DB_CHARSET;
        try {
            $conn = new PDO($dsn, DB_USER, DB_PASS, [
                PDO::ATTR_ERRMODE            => PDO::ERRMODE_EXCEPTION,
                PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
                PDO::ATTR_EMULATE_PREPARES   => false,
            ]);
        } catch (PDOException $e) {
            // 不把账号密码回显到页面上
            http_response_code(500);
            header('Content-Type: application/json; charset=utf-8');
            echo json_encode(['success' => false, 'error' => '数据库连接失败'], JSON_UNESCAPED_UNICODE);
            exit;
        }
    }

    return $conn;
}

/**
 * 尝试取数据库连接；连不上返回 null
 * 给 HTML 页面用（admin.php）——页面要能继续显示，不直接输出 JSON 退出。
 */
function tryGetDbConnection(): ?PDO
{
    static $conn = null;
    static $tried = false;

    if ($conn !== null) {
        return $conn;
    }
    if ($tried) {
        return null;
    }
    $tried = true;

    $dsn = 'mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=' . DB_CHARSET;
    try {
        $conn = new PDO($dsn, DB_USER, DB_PASS, [
            PDO::ATTR_ERRMODE            => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES   => false,
        ]);
    } catch (PDOException $e) {
        $conn = null;
    }

    return $conn;
}

/**
 * 统计用的数据库连接（独立于 getDbConnection，避免连不上时直接 exit 影响接口）
 */
function ssStatPdo(): ?PDO
{
    static $pdo = null;
    static $tried = false;

    if ($pdo !== null) {
        return $pdo;
    }
    if ($tried) {
        return null;
    }
    $tried = true;

    $dsn = 'mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=' . DB_CHARSET;
    try {
        $pdo = new PDO($dsn, DB_USER, DB_PASS, [
            PDO::ATTR_ERRMODE            => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES   => false,
        ]);
    } catch (Throwable $e) {
        $pdo = null;
    }
    return $pdo;
}

/**
 * 记一次 API 调用（纯统计；表没建或写失败都不影响接口本身）
 */
function ssApiHit(string $api): void
{
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return;
        }
        $stmt = $pdo->prepare(
            'INSERT INTO ss_api_stat (day, api, cnt) VALUES (:day, :api, 1)
             ON DUPLICATE KEY UPDATE cnt = cnt + 1'
        );
        $stmt->execute([':day' => date('Y-m-d'), ':api' => $api]);
    } catch (Throwable $e) {
        // 统计失败就当没发生
    }
}

/**
 * API 调用明细表（记录不可删除，只增不改）
 */
function ssApiLogTableSql(): string
{
    return "CREATE TABLE IF NOT EXISTS `ss_api_log` (
        `id` bigint(20) NOT NULL AUTO_INCREMENT,
        `api` varchar(50) NOT NULL DEFAULT '' COMMENT '接口名',
        `op` varchar(20) NOT NULL DEFAULT '' COMMENT '操作：拉取/修改/编辑/删除',
        `ok` tinyint(1) NOT NULL DEFAULT '1' COMMENT '是否成功',
        `ip` varchar(64) NOT NULL DEFAULT '' COMMENT '客户端 IP',
        `req_time` varchar(19) NOT NULL DEFAULT '' COMMENT '操作时间',
        `detail` varchar(500) NOT NULL DEFAULT '' COMMENT '附加信息',
        PRIMARY KEY (`id`),
        KEY `idx_req_time` (`req_time`),
        KEY `idx_op` (`op`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
}

/** 客户端 IP（优先取反代传来的真实地址） */
function ssClientIp(): string
{
    $ip = '';
    if (!empty($_SERVER['HTTP_X_FORWARDED_FOR'])) {
        $parts = explode(',', (string)$_SERVER['HTTP_X_FORWARDED_FOR']);
        $ip = trim($parts[0]);
    }
    if ($ip === '' && !empty($_SERVER['REMOTE_ADDR'])) {
        $ip = (string)$_SERVER['REMOTE_ADDR'];
    }
    if ($ip === '' || !filter_var($ip, FILTER_VALIDATE_IP)) {
        $ip = '未知';
    }
    return $ip;
}

/**
 * 写一条调用明细（记录不可删除）
 *
 * @param string $api    接口名
 * @param string $op     操作类型：拉取 / 修改 / 编辑 / 删除
 * @param bool   $ok     是否成功
 * @param string $detail 附加信息
 */
function ssApiLog(string $api, string $op, bool $ok, string $detail = ''): void
{
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return;
        }
        $stmt = $pdo->prepare(
            'INSERT INTO ss_api_log (api, op, ok, ip, req_time, detail)
             VALUES (:api, :op, :ok, :ip, :req_time, :detail)'
        );
        $stmt->execute([
            ':api'      => $api,
            ':op'       => $op,
            ':ok'       => $ok ? 1 : 0,
            ':ip'       => ssClientIp(),
            ':req_time' => date('Y-m-d H:i:s'),
            ':detail'   => mb_substr($detail, 0, 500),
        ]);
    } catch (Throwable $e) {
        // 写日志失败不影响接口本身
    }
}

/**
 * 调用次数统计（全部 或 指定某天）
 * @param string|null $date YYYY-MM-DD，null = 全部
 */
function ssApiLogStat(?string $date = null): array
{
    $ops  = ['拉取', '修改', '编辑', '删除'];
    $stat = ['拉取' => 0, '修改' => 0, '编辑' => 0, '删除' => 0];
    $stat['total'] = 0;
    $stat['fail']  = 0;

    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return $stat;
        }

        $where = '';
        $args  = [];
        if ($date !== null && $date !== '') {
            $where = ' WHERE req_time >= :d1 AND req_time < :d2';
            $args[':d1'] = $date . ' 00:00:00';
            $args[':d2'] = date('Y-m-d', strtotime($date . ' +1 day')) . ' 00:00:00';
        }

        $st = $pdo->prepare('SELECT op, ok, COUNT(*) AS c FROM ss_api_log' . $where . ' GROUP BY op, ok');
        $st->execute($args);
        foreach ($st->fetchAll() as $r) {
            $op  = (string)$r['op'];
            $cnt = (int)$r['c'];
            if ((int)$r['ok'] === 1) {
                if (isset($stat[$op])) {
                    $stat[$op] += $cnt;
                }
                $stat['total'] += $cnt;
            } else {
                $stat['fail'] += $cnt;
            }
        }
    } catch (Throwable $e) {
        // 忽略
    }

    return $stat;
}

/**
 * 取调用明细（全部 或 指定某天），倒序
 */
function ssApiLogList(?string $date = null, int $limit = 50, int $offset = 0): array
{
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return [];
        }

        $where = '';
        $args  = [];
        if ($date !== null && $date !== '') {
            $where = ' WHERE req_time >= :d1 AND req_time < :d2';
            $args[':d1'] = $date . ' 00:00:00';
            $args[':d2'] = date('Y-m-d', strtotime($date . ' +1 day')) . ' 00:00:00';
        }

        $args[':lim'] = $limit;
        $args[':off'] = $offset;
        $st = $pdo->prepare(
            'SELECT api, op, ok, ip, req_time, detail FROM ss_api_log'
            . $where . ' ORDER BY id DESC LIMIT :lim OFFSET :off'
        );
        $st->execute($args);
        return $st->fetchAll();
    } catch (Throwable $e) {
        return [];
    }
}

/** 调用明细总条数 */
function ssApiLogCount(?string $date = null): int
{
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return 0;
        }
        if ($date !== null && $date !== '') {
            $st = $pdo->prepare(
                'SELECT COUNT(*) FROM ss_api_log WHERE req_time >= :d1 AND req_time < :d2'
            );
            $st->execute([
                ':d1' => $date . ' 00:00:00',
                ':d2' => date('Y-m-d', strtotime($date . ' +1 day')) . ' 00:00:00',
            ]);
        } else {
            $st = $pdo->query('SELECT COUNT(*) FROM ss_api_log');
        }
        return (int)$st->fetchColumn();
    } catch (Throwable $e) {
        return 0;
    }
}

/**
 * 读取 API 调用统计
 * @return array ready / total / today / detail / updated_at
 */
function ssApiStat(): array
{
    $out = [
        'ready'      => false,
        'total'      => 0,
        'today'      => 0,
        'detail'     => [],
        'updated_at' => date('Y-m-d H:i:s'),
    ];

    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            $out['error'] = '数据库连接失败';
            return $out;
        }

        $out['total'] = (int)$pdo->query(
            'SELECT COALESCE(SUM(cnt), 0) FROM ss_api_stat'
        )->fetchColumn();

        $st = $pdo->prepare('SELECT COALESCE(SUM(cnt), 0) FROM ss_api_stat WHERE day = :d');
        $st->execute([':d' => date('Y-m-d')]);
        $out['today'] = (int)$st->fetchColumn();

        $st = $pdo->prepare('SELECT api, cnt FROM ss_api_stat WHERE day = :d');
        $st->execute([':d' => date('Y-m-d')]);
        $raw = [];
        foreach ($st->fetchAll() as $r) {
            $raw[(string)$r['api']] = (int)$r['cnt'];
        }
        // 固定展示顺序：拉数据 → 新增/编辑 → 删除（不按字母序）
        $detail = [];
        foreach (['ss_list', 'ss_save', 'ss_delete'] as $k) {
            if (isset($raw[$k])) {
                $detail[$k] = $raw[$k];
                unset($raw[$k]);
            }
        }
        foreach ($raw as $k => $v) {   // 其它接口排在后面
            $detail[$k] = $v;
        }
        $out['detail'] = $detail;

        $out['ready'] = true;
    } catch (Throwable $e) {
        $out['error'] = $e->getMessage();
    }

    return $out;
}

/**
 * APP 控制状态表：维护 / 公告 / APK 更新
 * 表 ss_app_control 只有一行（id = 1）
 */
function ssAppControlTableSql(): string
{
    return "CREATE TABLE IF NOT EXISTS `ss_app_control` (
        `id` int(11) NOT NULL AUTO_INCREMENT,
        `maintenance_enabled` tinyint(1) NOT NULL DEFAULT '0' COMMENT '维护开关',
        `maintenance_notice` varchar(1000) NOT NULL DEFAULT '' COMMENT '维护公告',
        `announce_text` varchar(2000) NOT NULL DEFAULT '' COMMENT 'APP 启动公告',
        `version_name` varchar(50) NOT NULL DEFAULT '' COMMENT '云端版本名',
        `version_code` int(11) NOT NULL DEFAULT '0' COMMENT '云端版本号（YYMMDD）',
        `apk_url` varchar(500) NOT NULL DEFAULT '' COMMENT 'APK 下载地址',
        `force_update` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否强制更新',
        `changelog` varchar(2000) NOT NULL DEFAULT '' COMMENT '更新内容（选填）',
        `updated_at` varchar(32) NOT NULL DEFAULT '' COMMENT '最后修改时间',
        PRIMARY KEY (`id`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
}

/**
 * 补齐后加的列（老站点的 ss_app_control 已经建好，CREATE TABLE IF NOT EXISTS 不会加列）
 */
function ssAppControlMigrate(PDO $pdo): void
{
    try {
        $have = [];
        foreach ($pdo->query('SHOW COLUMNS FROM `ss_app_control`')->fetchAll() as $r) {
            $have[(string)$r['Field']] = true;
        }
        if (!isset($have['version_code'])) {
            $pdo->exec("ALTER TABLE `ss_app_control` ADD COLUMN `version_code` int(11) NOT NULL DEFAULT '0' COMMENT '云端版本号（YYMMDD）'");
        }
    } catch (Throwable $e) {
        // 迁移失败不影响主流程（老字段照常用）
    }
}

/** 建表 + 补列 */
function ssEnsureAppControl(PDO $pdo): void
{
    try {
        $pdo->exec(ssAppControlTableSql());
    } catch (Throwable $e) {
        // 建不了表就按老结构走
    }
    ssAppControlMigrate($pdo);
}

/**
 * 表里有没有这一列（补列失败时按老结构走，别把整个保存搞挂）
 */
function ssAppControlHasColumn(PDO $pdo, string $name): bool
{
    static $cols = null;
    if ($cols === null) {
        $cols = [];
        try {
            foreach ($pdo->query('SHOW COLUMNS FROM `ss_app_control`')->fetchAll() as $r) {
                $cols[(string)$r['Field']] = true;
            }
        } catch (Throwable $e) {
            $cols = [];
        }
    }
    return isset($cols[$name]);
}

/**
 * 读 APP 控制状态
 * @return array|null
 */
function ssGetAppControl(): ?array
{
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            return null;
        }
        ssEnsureAppControl($pdo);
        $stmt = $pdo->prepare('SELECT * FROM ss_app_control WHERE id = 1');
        $stmt->execute();
        $row = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$row) {
            return null;
        }
        return [
            'maintenance_enabled' => (int)$row['maintenance_enabled'],
            'maintenance_notice'  => (string)$row['maintenance_notice'],
            'announce_text'       => (string)$row['announce_text'],
            'version_name'        => (string)$row['version_name'],
            'version_code'        => (int)($row['version_code'] ?? 0),
            'apk_url'             => (string)$row['apk_url'],
            'force_update'        => (int)$row['force_update'],
            'changelog'           => (string)$row['changelog'],
            'updated_at'          => (string)$row['updated_at'],
        ];
    } catch (Throwable $e) {
        return null;
    }
}

/**
 * 写 APP 控制状态
 * @param array $data 要保存的字段
 * @param string $err 失败原因
 * @return bool
 */
function ssSaveAppControl(array $data, &$err = ''): bool
{
    $err = '';
    try {
        $pdo = ssStatPdo();
        if ($pdo === null) {
            $err = '数据库连接失败';
            return false;
        }
        // 表不存在就建一个；老表缺列就补上
        ssEnsureAppControl($pdo);
        $pdo->exec('INSERT IGNORE INTO ss_app_control (id) VALUES (1)');

        // 列可能没补上（没 ALTER 权限时），按实际存在的列拼 SQL
        $sets = [
            'maintenance_enabled = :m',
            'maintenance_notice  = :mn',
            'announce_text       = :an',
            'version_name        = :vn',
            'apk_url             = :au',
            'force_update        = :fu',
            'changelog           = :cl',
            'updated_at          = :ua',
        ];
        $args = [
            ':m'  => !empty($data['maintenance_enabled']) ? 1 : 0,
            ':mn' => (string)($data['maintenance_notice'] ?? ''),
            ':an' => (string)($data['announce_text'] ?? ''),
            ':vn' => (string)($data['version_name'] ?? ''),
            ':au' => (string)($data['apk_url'] ?? ''),
            ':fu' => !empty($data['force_update']) ? 1 : 0,
            ':cl' => (string)($data['changelog'] ?? ''),
            ':ua' => date('Y-m-d H:i:s'),
        ];
        if (ssAppControlHasColumn($pdo, 'version_code')) {
            $sets[] = 'version_code = :vc';
            $args[':vc'] = (int)($data['version_code'] ?? 0);
        }

        $stmt = $pdo->prepare('UPDATE ss_app_control SET ' . implode(', ', $sets) . ' WHERE id = 1');
        $stmt->execute($args);
        return true;
    } catch (Throwable $e) {
        $err = $e->getMessage();
        return false;
    }
}

/**
 * ================= APK 文件（上传 / 混淆下载） =================
 *
 * - APK 统一放在站点根目录的 apk/ 文件夹里
 * - 真实文件名 = 上传时的文件名，不做任何改动
 * - 对外的下载链接是「混淆令牌」：apk_dl.php?t=<令牌>
 *   令牌 = 文件名逐字符 XOR 混淆 → base64url，网页上不出现明文文件名
 * - apk/ 目录禁止直接访问（靠 apk/.htaccess），只能从 apk_dl.php 走
 */

/** 混淆用的固定密钥 */
const SS_APK_KEY = 'ssplus-apk-v1';

/** APK 存放目录（站点根目录下的 apk/） */
function ssApkDir(): string
{
    return __DIR__ . '/apk';
}

/**
 * 文件名是否安全
 * 允许：字母、数字、中文，以及 . _ - + ( ) [ ] 和空格
 * 必须以 .apk 结尾
 * @param string $raw
 * @return string|null 合法则返回清洗后的文件名，非法返回 null
 */
function ssApkSafeName(string $raw): ?string
{
    $name = basename(str_replace('\\', '/', $raw));
    if ($name === '' || $name === '.' || $name === '..') {
        return null;
    }
    if (strlen($name) > 120) {
        return null;
    }
    if (!preg_match('/^[\p{L}\p{N}._\-()+()\[\] ]+$/u', $name)) {
        return null;
    }
    if (strtolower(pathinfo($name, PATHINFO_EXTENSION)) !== 'apk') {
        return null;
    }
    return $name;
}

/**
 * 文件名 → 混淆令牌（URL 安全，可直接放进链接）
 */
function ssApkObfuscate(string $name): string
{
    $key = SS_APK_KEY;
    $out = '';
    $len = strlen($name);
    for ($i = 0; $i < $len; $i++) {
        $out .= chr(ord($name[$i]) ^ ord($key[$i % strlen($key)]));
    }
    return rtrim(strtr(base64_encode($out), '+/', '-_'), '=');
}

/**
 * 混淆令牌 → 文件名；令牌不合法返回 null
 */
function ssApkDeobfuscate(string $token): ?string
{
    $token = trim($token);
    if ($token === '' || !preg_match('/^[A-Za-z0-9_-]+$/', $token)) {
        return null;
    }
    $b64 = strtr($token, '-_', '+/');
    $pad = strlen($b64) % 4;
    if ($pad !== 0) {
        $b64 .= str_repeat('=', 4 - $pad);
    }
    $raw = base64_decode($b64, true);
    if ($raw === false || $raw === '') {
        return null;
    }
    $key = SS_APK_KEY;
    $out = '';
    $len = strlen($raw);
    for ($i = 0; $i < $len; $i++) {
        $out .= chr(ord($raw[$i]) ^ ord($key[$i % strlen($key)]));
    }
    $name = ssApkSafeName($out);
    if ($name === null || $name !== $out) {
        return null;   // 反解出来的名字不合法（含路径分隔符等）直接拒绝
    }
    return $name;
}

/**
 * 列出 apk/ 目录下的所有 apk 文件（按修改时间倒序）
 * @return array<int,array{name:string,size:int,time:int}>
 */
function ssApkList(): array
{
    $dir = ssApkDir();
    if (!is_dir($dir)) {
        return [];
    }
    $items = @scandir($dir);
    if ($items === false) {
        return [];
    }
    $out = [];
    foreach ($items as $it) {
        if ($it === '.' || $it === '..') {
            continue;
        }
        $path = $dir . '/' . $it;
        if (!is_file($path)) {
            continue;
        }
        if (strtolower(pathinfo($it, PATHINFO_EXTENSION)) !== 'apk') {
            continue;
        }
        $out[] = [
            'name' => $it,
            'size' => (int)(@filesize($path) ?: 0),
            'time' => (int)(@filemtime($path) ?: 0),
        ];
    }
    usort($out, static function (array $a, array $b): int {
        return $b['time'] <=> $a['time'];
    });
    return $out;
}

/** 文件大小格式化 */
function ssApkSize(int $bytes): string
{
    if ($bytes >= 1048576) {
        return round($bytes / 1048576, 2) . ' MB';
    }
    if ($bytes >= 1024) {
        return round($bytes / 1024, 1) . ' KB';
    }
    return $bytes . ' B';
}

/** 时间格式化 */
function ssApkTime(int $ts): string
{
    return $ts > 0 ? date('Y-m-d H:i:s', $ts) : '-';
}

/**
 * 移动上传的文件到目标位置
 * 正常 HTTP 上传走 move_uploaded_file；其它环境退化为 rename / copy
 */
function ssApkMoveFile(string $tmp, string $target): bool
{
    if (is_uploaded_file($tmp)) {
        return move_uploaded_file($tmp, $target);
    }
    if (@rename($tmp, $target)) {
        return true;
    }
    return @copy($tmp, $target);
}

/** 默认配置项（首次访问 install.php / admin.php 时用于生成 ss_config.json） */
function ssDefaultConfig(): array
{
    return [
        'boss_types' => [
            '隼白之影', '汇编工程师', '出神入化', '残心', '绫翼', '毒手', '秃顶赤面鬼',
            '暗之身', '赤晶龙王', '青翼龙王', '赤青龙王', '异化毒龙', '赤须年兽王',
            '虎纹年兽王', '金面年兽王', '黄金大嘴蝠', '风栖', '犬太郎', '八咫乌',
            '复仇者V型', '王者之剑', '资深前台', '掠夺者号', '优子',
        ],
        'stars'      => ['1', '2', '3', '4', '5', '6'],
        'attr1'      => ['无', '强化抗风', '强化抗雷', '强化抗水', '强化抗火', '抗风', '抗雷', '抗水', '抗火'],
        'attr2'      => ['无', '坚韧', '愤怒'],
    ];
}

/** 读取配置（不存在则用默认值创建） */
function ssLoadConfig(): array
{
    $default = ssDefaultConfig();

    if (!file_exists(SS_CONFIG_FILE)) {
        @file_put_contents(
            SS_CONFIG_FILE,
            json_encode($default, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE)
        );
        return $default;
    }

    $raw = @file_get_contents(SS_CONFIG_FILE);
    $data = json_decode((string)$raw, true);

    if (!is_array($data)) {
        $data = [];
    }
    foreach (['boss_types', 'stars', 'attr1', 'attr2'] as $key) {
        if (!isset($data[$key]) || !is_array($data[$key])) {
            $data[$key] = ($key === 'boss_types' || $key === 'stars') ? [] : $default[$key];
        }
    }

    return $data;
}

/**
 * 写回配置
 *
 * 写入方式按稳妥程度依次尝试：
 *   1) 写临时文件再 rename（原子替换，不会写到一半损坏正式文件）
 *   2) 文件本身不可写时，先删掉再新建（目录可写通常就能解决）
 *   3) 直接覆盖写
 *
 * @param array  $config 配置内容
 * @param string $err    失败原因（成功时为空字符串）
 * @return bool  是否写入成功
 */
function ssSaveConfig(array $config, &$err = ''): bool
{
    $err = '';

    // 1) 先确认能编成 JSON —— 否则会写出一个 0 字节的坏文件
    $json = json_encode($config, JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE);
    if ($json === false) {
        $err = '配置内容无法编码成 JSON：' . json_last_error_msg();
        return false;
    }

    $file = SS_CONFIG_FILE;
    $dir  = dirname($file);

    if (!is_dir($dir)) {
        $err = '目录不存在：' . $dir;
        return false;
    }
    if (!is_writable($dir)) {
        $err = '目录不可写：' . $dir . '（目录权限 ' . ssPermText($dir) . '）';
        return false;
    }

    // 2) 临时文件 + rename
    $tmp = $file . '.tmp';
    if (@file_put_contents($tmp, $json, LOCK_EX) !== false) {
        if (@rename($tmp, $file)) {
            return true;
        }
        @unlink($tmp);
    }

    // 3) 文件不可写时，删掉重建
    if (file_exists($file) && !is_writable($file)) {
        @unlink($file);
        if (@file_put_contents($file, $json, LOCK_EX) !== false) {
            return true;
        }
    }

    // 4) 直接写
    if (@file_put_contents($file, $json, LOCK_EX) !== false) {
        return true;
    }

    $err = ssLastWriteError($file);
    return false;
}

/** 取最后一次文件写入的真实错误 */
function ssLastWriteError(string $file): string
{
    $e   = error_get_last();
    $msg = ($e && !empty($e['message'])) ? $e['message'] : '未知错误';

    $base = (string)ini_get('open_basedir');
    if ($base !== '' && stripos($msg, 'open_basedir') !== false) {
        return '受 PHP open_basedir 限制（' . $base . '）';
    }
    if (stripos($msg, 'permission') !== false || stripos($msg, 'denied') !== false) {
        return '权限不足：' . $msg . '（目录 ' . ssPermText(dirname($file))
             . '，文件 ' . (file_exists($file) ? ssPermText($file) : '不存在') . '）';
    }
    if (stripos($msg, 'no space') !== false) {
        return '磁盘空间不足：' . $msg;
    }
    return $msg;
}

/** 权限文字说明（八进制） */
function ssPermText(string $path): string
{
    if (!file_exists($path)) {
        return '不存在';
    }
    $p = @fileperms($path);
    if ($p === false) {
        return '未知';
    }
    return substr(sprintf('%o', $p), -4);
}

/**
 * 配置文件当前状态（给后台页面做诊断用）
 * @return array
 */
function ssConfigFileStatus(): array
{
    $file = SS_CONFIG_FILE;
    $dir  = dirname($file);
    return [
        'file'        => $file,
        'dir'         => $dir,
        'dir_exists'  => is_dir($dir),
        'dir_writable'=> is_dir($dir) && is_writable($dir),
        'file_exists' => file_exists($file),
        'file_writable'=> file_exists($file) && is_writable($file),
        'open_basedir'=> (string)ini_get('open_basedir'),
        'dir_perm'    => ssPermText($dir),
        'file_perm'   => ssPermText($file),
    ];
}
