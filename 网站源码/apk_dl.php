<?php
/**
 * APK 下载网关
 * 站点：<你的域名>/apk_dl.php?t=<混淆令牌>
 *
 * 作用：把「混淆令牌」还原成真实文件名，再把 apk/ 目录里的 APK 文件输出出去。
 * 网页上看到的链接里不出现明文文件名，只有令牌。
 *
 * 安全：
 *   - 令牌解出来的名字会再走一遍 ssApkSafeName() 校验（挡路径穿越）
 *   - 还用 realpath 确认文件确实在 apk/ 目录里面
 *   - apk/ 目录本身禁止直接访问（apk/.htaccess）
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';

$token = isset($_GET['t']) ? trim((string)$_GET['t']) : '';
$name  = ssApkDeobfuscate($token);

if ($name === null) {
    http_response_code(404);
    header('Content-Type: text/plain; charset=utf-8');
    echo 'Not Found';
    exit;
}

$dir  = ssApkDir();
$real = realpath($dir . '/' . $name);
$dirR = realpath($dir);

if ($real === false || $dirR === false || strpos($real, $dirR . DIRECTORY_SEPARATOR) !== 0 || !is_file($real)) {
    http_response_code(404);
    header('Content-Type: text/plain; charset=utf-8');
    echo 'Not Found';
    exit;
}

$size = (int)(@filesize($real) ?: 0);

header('Content-Type: application/vnd.android.package-archive');
header('Content-Disposition: attachment; filename="' . rawurlencode($name) . '"; filename*=UTF-8\'\'' . rawurlencode($name));
header('Content-Length: ' . $size);
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');

readfile($real);
exit;
