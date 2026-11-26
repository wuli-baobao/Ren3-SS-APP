<?php
/**
 * SS+ API 调用统计（给首页「实况」用）
 * GET /api/ss_stat.php
 *
 * 返回：{"success":true,"total":123,"today":45,"detail":{"ss_list":40,...},"updated_at":"2026-11-09 14:10:00"}
 *
 * 说明：
 *   - 本接口自己**不计入**调用统计（否则会越刷越多）
 *   - 只读统计，不校验钥匙（与 api/ss_config.json 一致）
 */

declare(strict_types=1);

require_once __DIR__ . '/../db_config.php';

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, X-API-Key');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(204);
    exit;
}

$stat = ssApiStat();

echo json_encode([
    'success'    => true,
    'ready'      => $stat['ready'],
    'total'      => $stat['total'],
    'today'      => $stat['today'],
    'detail'     => $stat['detail'],
    'updated_at' => $stat['updated_at'],
], JSON_UNESCAPED_UNICODE);
