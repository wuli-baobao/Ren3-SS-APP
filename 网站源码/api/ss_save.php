<?php
/**
 * SS+ 保存接口（新增 / 更新）
 * POST /api/ss_save.php
 * body: {"key":"xxx","id":0,"boss_type":"...","expected_stars":"6","leader":"...",
 *        "member1":"","member2":"","member3":"","member4":"","weight":0,
 *        "expiration_time":"2026-11-21 21:43:02","is_visible":1,"note":"无 + 无"}
 *
 * 返回：{"success": true, "id": 123}
 */

declare(strict_types=1);

require_once __DIR__ . '/../db_config.php';

header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, X-API-Key');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(204);
    exit;
}

$raw = file_get_contents('php://input');
$data = json_decode((string)$raw, true);

if (!is_array($data)) {
    echo json_encode(['success' => false, 'error' => 'Invalid JSON body'], JSON_UNESCAPED_UNICODE);
    exit;
}

$key = isset($data['key']) ? (string)$data['key'] : '';
if ($key === '') {
    $key = (string)($_SERVER['HTTP_X_API_KEY'] ?? '');
}
if (SS_API_KEY === '' || $key !== SS_API_KEY) {
    echo json_encode(['success' => false, 'error' => 'Invalid API key'], JSON_UNESCAPED_UNICODE);
    exit;
}

$boss_type      = isset($data['boss_type'])      ? trim((string)$data['boss_type'])      : '';
$expected_stars = isset($data['expected_stars']) ? trim((string)$data['expected_stars']) : '';
$leader         = isset($data['leader'])         ? trim((string)$data['leader'])         : '';

if ($boss_type === '' || $expected_stars === '' || $leader === '') {
    echo json_encode(
        ['success' => false, 'error' => 'boss_type / expected_stars / leader 不能为空'],
        JSON_UNESCAPED_UNICODE
    );
    exit;
}

$member1 = isset($data['member1']) ? trim((string)$data['member1']) : '';
$member2 = isset($data['member2']) ? trim((string)$data['member2']) : '';
$member3 = isset($data['member3']) ? trim((string)$data['member3']) : '';
$member4 = isset($data['member4']) ? trim((string)$data['member4']) : '';
$note    = isset($data['note'])    ? trim((string)$data['note'])    : '';
$weight  = isset($data['weight'])  ? (int)$data['weight']         : 0;
$visible = isset($data['is_visible']) ? (int)$data['is_visible']   : 1;
$id      = isset($data['id'])      ? (int)$data['id']             : 0;

/** 到期时间：接受 "yyyy-MM-dd'T'HH:mm" 或 "yyyy-MM-dd HH:mm:ss"，空 = 无限 */
$expireSql = null;
if (isset($data['expiration_time']) && trim((string)$data['expiration_time']) !== '') {
    $raw_exp = str_replace('T', ' ', trim((string)$data['expiration_time']));
    $ts = strtotime($raw_exp);
    if ($ts !== false) {
        $expireSql = date('Y-m-d H:i:s', $ts);
    }
}

ssApiHit('ss_save');

try {
    $conn = getDbConnection();

    if ($id > 0) {
        $stmt = $conn->prepare(
            'UPDATE ss_plus SET
                boss_type = :boss_type, expected_stars = :expected_stars, leader = :leader,
                member1 = :member1, member2 = :member2, member3 = :member3, member4 = :member4,
                weight = :weight, expiration_time = :expiration_time,
                is_visible = :is_visible, note = :note
             WHERE id = :id'
        );
        $stmt->execute([
            ':boss_type'      => $boss_type,
            ':expected_stars' => $expected_stars,
            ':leader'         => $leader,
            ':member1'        => $member1,
            ':member2'        => $member2,
            ':member3'        => $member3,
            ':member4'        => $member4,
            ':weight'         => $weight,
            ':expiration_time' => $expireSql,
            ':is_visible'     => $visible,
            ':note'           => $note,
            ':id'             => $id,
        ]);
        $newId = $id;
        $ok    = $stmt->rowCount() >= 0;
    } else {
        $stmt = $conn->prepare(
            'INSERT INTO ss_plus
                (boss_type, expected_stars, leader, member1, member2, member3, member4,
                 weight, expiration_time, is_visible, note)
             VALUES
                (:boss_type, :expected_stars, :leader, :member1, :member2, :member3, :member4,
                 :weight, :expiration_time, :is_visible, :note)'
        );
        $stmt->execute([
            ':boss_type'      => $boss_type,
            ':expected_stars' => $expected_stars,
            ':leader'         => $leader,
            ':member1'        => $member1,
            ':member2'        => $member2,
            ':member3'        => $member3,
            ':member4'        => $member4,
            ':weight'         => $weight,
            ':expiration_time' => $expireSql,
            ':is_visible'     => $visible,
            ':note'           => $note,
        ]);
        $newId = (int)$conn->lastInsertId();
        $ok    = true;
    }

    ssApiLog(
        'ss_save',
        $id > 0 ? '修改' : '编辑',
        (bool)$ok,
        ($id > 0 ? '更新 ID=' : '新增 ID=') . $newId . ' ' . $boss_type
    );

    echo json_encode(['success' => (bool)$ok, 'id' => $newId], JSON_UNESCAPED_UNICODE);
} catch (Throwable $e) {
    ssApiLog('ss_save', $id > 0 ? '修改' : '编辑', false, '保存失败：' . $e->getMessage());
    http_response_code(500);
    echo json_encode(['success' => false, 'error' => '保存失败'], JSON_UNESCAPED_UNICODE);
}
