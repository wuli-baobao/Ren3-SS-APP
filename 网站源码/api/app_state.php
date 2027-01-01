<?php
/**
 * SS+ APP 控制状态接口
 * GET /api/app_state.php
 *
 * 返回：
 * {
 *   "success": true,
 *   "maintenance": {"enabled": false, "notice": ""},
 *   "announce": {"text": ""},
 *   "update": {"version_name": "", "version_code": 0,
 *              "apk_url": "", "force": false, "changelog": ""}
 * }
 *
 * 说明：
 *   - 本接口用于 APP 的维护 / 公告 / 更新检查 / 远程配置，**不计入 API 调用统计**
 *   - 只读状态，不校验钥匙（与 api/ss_config.json 一致）
 *   - version_code 是版本号（YYMMDD），APP 拿它跟本机版本号比大小决定要不要提示更新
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

$ctrl = ssGetAppControl();

if ($ctrl === null) {
    // 表还没建：全部按「不维护 / 无公告 / 不提示更新」处理，不影响 APP 使用
    echo json_encode([
        'success'     => true,
        'ready'       => false,
        'maintenance' => ['enabled' => false, 'notice' => ''],
        'announce'    => ['text' => ''],
        'update'      => [
            'version_name' => '',
            'version_code' => 0,
            'apk_url'      => '',
            'force'        => false,
            'changelog'    => '',
        ],
    ], JSON_UNESCAPED_UNICODE);
    exit;
}

echo json_encode([
    'success'     => true,
    'ready'       => true,
    'maintenance' => [
        'enabled' => $ctrl['maintenance_enabled'] === 1,
        'notice'  => $ctrl['maintenance_notice'],
    ],
    'announce'    => [
        'text' => $ctrl['announce_text'],
    ],
    'update'      => [
        'version_name' => $ctrl['version_name'],
        'version_code' => (int)$ctrl['version_code'],
        'apk_url'      => $ctrl['apk_url'],
        'force'        => $ctrl['force_update'] === 1,
        'changelog'    => $ctrl['changelog'],
    ],
], JSON_UNESCAPED_UNICODE);
