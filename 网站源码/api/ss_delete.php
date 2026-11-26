<?php
/**
 * SS+ 删除接口
 * POST /api/ss_delete.php
 * body: {"key":"xxx","id":123}
 *
 * 返回：{"success": true}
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

$id = isset($data['id']) ? (int)$data['id'] : 0;
if ($id <= 0) {
    echo json_encode(['success' => false, 'error' => 'Invalid id'], JSON_UNESCAPED_UNICODE);
    exit;
}

ssApiHit('ss_delete');

try {
    $conn = getDbConnection();
    $stmt = $conn->prepare('DELETE FROM ss_plus WHERE id = :id');
    $stmt->execute([':id' => $id]);

    ssApiLog('ss_delete', '删除', true, 'ID=' . $id);

    echo json_encode(['success' => true], JSON_UNESCAPED_UNICODE);
} catch (Throwable $e) {
    ssApiLog('ss_delete', '删除', false, '删除失败：' . $e->getMessage());
    http_response_code(500);
    echo json_encode(['success' => false, 'error' => '删除失败'], JSON_UNESCAPED_UNICODE);
}
