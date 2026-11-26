<?php
/**
 * SS+ 列表查询接口
 * GET  /api/ss_list.php?key=xxx
 *
 * 返回：{"success": true, "data": [...]}
 * 字段：id / boss_type / expected_stars / leader / member1-4 /
 *       weight / expiration_time / is_visible / note / created_at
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

/** 钥匙校验：query 的 key 或请求头 X-API-Key，任一正确即放行 */
$key = isset($_GET['key']) ? (string)$_GET['key'] : '';
if ($key === '') {
    $key = (string)($_SERVER['HTTP_X_API_KEY'] ?? '');
}
if (SS_API_KEY === '' || $key !== SS_API_KEY) {
    echo json_encode(['success' => false, 'error' => 'Invalid API key'], JSON_UNESCAPED_UNICODE);
    exit;
}

ssApiHit('ss_list');

try {
    $conn = getDbConnection();
    $sql = 'SELECT id, boss_type, expected_stars, leader, member1, member2, member3, member4,
                   weight, expiration_time, is_visible, note, created_at
            FROM ss_plus
            ORDER BY weight DESC, created_at DESC';
    $result = $conn->query($sql);

    $data = [];
    while ($row = $result->fetch()) {
        $data[] = [
            'id'              => (int)$row['id'],
            'boss_type'       => (string)$row['boss_type'],
            'expected_stars'  => (string)$row['expected_stars'],
            'leader'          => (string)$row['leader'],
            'member1'         => $row['member1'] === null ? '' : (string)$row['member1'],
            'member2'         => $row['member2'] === null ? '' : (string)$row['member2'],
            'member3'         => $row['member3'] === null ? '' : (string)$row['member3'],
            'member4'         => $row['member4'] === null ? '' : (string)$row['member4'],
            'weight'          => (int)$row['weight'],
            'expiration_time' => $row['expiration_time'] ? (string)$row['expiration_time'] : '',
            'is_visible'      => (int)$row['is_visible'],
            'note'            => $row['note'] === null ? '' : (string)$row['note'],
            'created_at'      => (string)$row['created_at'],
        ];
    }

    ssApiLog('ss_list', '拉取', true, '返回 ' . count($data) . ' 条');

    echo json_encode(['success' => true, 'data' => $data], JSON_UNESCAPED_UNICODE);
} catch (Throwable $e) {
    ssApiLog('ss_list', '拉取', false, '查询失败：' . $e->getMessage());
    http_response_code(500);
    echo json_encode(['success' => false, 'error' => '查询失败'], JSON_UNESCAPED_UNICODE);
}
