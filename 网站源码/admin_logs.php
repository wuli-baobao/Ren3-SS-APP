<?php
/**
 * SS+ API 调用详情
 * 站点：<你的域名>/admin_logs.php
 *
 * - 顶部显示四类操作的次数：拉取 / 修改 / 编辑 / 删除
 * - 下方列出全部调用明细：时间（年月日时分秒）、操作、成功与否、IP、接口、附加信息
 * - 可按「全部」或「指定日期」查看
 * - 记录只增不删，页面不提供任何删除入口
 */

declare(strict_types=1);

require_once __DIR__ . '/db_config.php';


/** 筛选日期：空 = 全部 */
$date = isset($_GET['date']) ? trim((string)$_GET['date']) : '';
if ($date !== '') {
    if (!preg_match('/^(\d{4})-(\d{2})-(\d{2})$/', $date, $dm)
        || !checkdate((int)$dm[2], (int)$dm[3], (int)$dm[1])) {
        $date = '';   /* 非法日期按「全部」处理 */
    }
}
$isAll = ($date === '');

/** 弹窗初值：沿用当前正在查看的日期；没有筛选（全部）时用今天 */
$initDate = ($date !== '') ? $date : date('Y-m-d');

$page  = isset($_GET['page']) ? max(1, (int)$_GET['page']) : 1;
$perPage = 50;

/* ================= 导出 .log ================= */

/** 导出上限，防止一次性拉太多把内存撑爆 */
const SS_LOG_EXPORT_MAX = 100000;

/** 显示宽度：中文/全角算 2 列，英文数字算 1 列 */
function ssDispWidth(string $s): int
{
    $len = mb_strlen($s, 'UTF-8');
    $wide = preg_match_all(
        '/[\x{2E80}-\x{9FFF}\x{AC00}-\x{D7A3}\x{F900}-\x{FAFF}\x{FE30}-\x{FE4F}\x{FF00}-\x{FF60}\x{FFE0}-\x{FFE6}]/u',
        $s
    );
    return $len + (int)$wide;
}

/** 按显示宽度右侧补空格 */
function ssPad(string $s, int $w): string
{
    $pad = $w - ssDispWidth($s);
    return $pad > 0 ? $s . str_repeat(' ', $pad) : $s;
}

/**
 * 导出当前筛选条件下的全部调用明细为 .log 文本（带表头的对齐表格）
 */
function ssExportLog(?string $date): void
{
    $total = ssApiLogCount($date);
    $limit = min($total, SS_LOG_EXPORT_MAX);
    $rows  = ssApiLogList($date, max($limit, 1), 0);

    $head = ['操作时间', '操作', '结果', '来源 IP', '接口', '详情'];

    /* 先算每列宽度 */
    $cells = [];
    $width = [];
    foreach ($head as $i => $h) {
        $width[$i] = ssDispWidth($h);
    }
    foreach ($rows as $r) {
        $c = [
            (string)$r['req_time'],
            (string)$r['op'],
            ((int)$r['ok'] === 1 ? '成功' : '失败'),
            (string)$r['ip'],
            (string)$r['api'],
            (string)$r['detail'],
        ];
        $cells[] = $c;
        foreach ($c as $i => $v) {
            $w = ssDispWidth($v);
            if ($w > $width[$i]) {
                $width[$i] = $w;
            }
        }
    }

    /* 拼文本 */
    $lines = [];
    $lines[] = '# SS+ API 调用明细';
    $lines[] = '# 站点: ' . (string)($_SERVER['HTTP_HOST'] ?? 'localhost');
    $lines[] = '# 导出时间: ' . date('Y-m-d H:i:s');
    $lines[] = '# 筛选条件: ' . ($date === null || $date === '' ? '全部记录' : $date);
    $lines[] = '# 记录条数: ' . count($cells) . ($total > SS_LOG_EXPORT_MAX ? '（共 ' . $total . ' 条，已截断至上限 ' . SS_LOG_EXPORT_MAX . ' 条）' : '');
    $lines[] = '';

    $headLine = '';
    foreach ($head as $i => $h) {
        $headLine .= ($i === 0 ? '' : '  ') . ssPad($h, $width[$i]);
    }
    $lines[] = rtrim($headLine);

    foreach ($cells as $c) {
        $line = '';
        $last = count($c) - 1;
        foreach ($c as $i => $v) {
            if ($i === $last) {
                $line .= $v;               /* 最后一列不补空格 */
            } else {
                $line .= ssPad($v, $width[$i]) . '  ';
            }
        }
        $lines[] = $line;
    }

    $content = implode("\n", $lines) . "\n";
    $filename = 'ss_api_log_' . date('Ymd_His') . '.log';

    $body = "\xEF\xBB\xBF" . $content;   /* UTF-8 BOM：Windows 记事本打开不乱码 */

    header('Content-Type: text/plain; charset=utf-8');
    header('Content-Disposition: attachment; filename="' . $filename . '"');
    header('Content-Length: ' . strlen($body));
    header('Cache-Control: no-store');

    echo $body;
    exit;
}

/* 触发导出 */
if (isset($_GET['export']) && $_GET['export'] === 'log') {
    ssExportLog($isAll ? null : $date);
}

$stat  = ssApiLogStat($isAll ? null : $date);
$total = ssApiLogCount($isAll ? null : $date);
$pages = max(1, (int)ceil($total / $perPage));
if ($page > $pages) {
    $page = $pages;
}
$rows = ssApiLogList($isAll ? null : $date, $perPage, ($page - 1) * $perPage);

/** 分页链接：带上当前筛选条件 */
$link = static function (int $p) use ($date): string {
    $q = [];
    if ($date !== '') {
        $q[] = 'date=' . urlencode($date);
    }
    if ($p > 1) {
        $q[] = 'page=' . $p;
    }
    return 'admin_logs.php' . (count($q) ? '?' . implode('&', $q) : '');
};

$e = static fn(string $s): string => htmlspecialchars($s, ENT_QUOTES, 'UTF-8');

/**
 * 明细区域 HTML（整页首屏和 AJAX 翻页共用同一份，保证两边完全一致）
 * @param array       $rows 当前页数据
 * @param int         $page 当前页
 * @param int         $pages 总页数
 * @param int         $total 总条数
 * @param callable    $link 分页链接生成器
 * @param callable    $e 转义函数
 */
function ssRenderLogList(array $rows, int $page, int $pages, int $total, callable $link, callable $e): string
{
    ob_start();
    if (count($rows) === 0) {
        echo '<div class="table-wrap"><div class="empty">没有调用记录</div></div>';
    } else {
        ?>
        <div class="table-wrap">
          <table class="tbl">
            <thead>
              <tr>
                <th>操作时间</th>
                <th>操作</th>
                <th>结果</th>
                <th>来源 IP</th>
                <th>接口</th>
                <th>详情</th>
              </tr>
            </thead>
            <tbody>
              <?php foreach ($rows as $r): ?>
                <tr>
                  <td class="nowrap"><?php echo $e((string)$r['req_time']); ?></td>
                  <td class="op nowrap"><?php echo $e((string)$r['op']); ?></td>
                  <td class="nowrap">
                    <?php if ((int)$r['ok'] === 1): ?>
                      <span class="pill ok">成功</span>
                    <?php else: ?>
                      <span class="pill bad">失败</span>
                    <?php endif; ?>
                  </td>
                  <td class="nowrap"><?php echo $e((string)$r['ip']); ?></td>
                  <td class="nowrap"><code><?php echo $e((string)$r['api']); ?></code></td>
                  <td><?php echo $e((string)$r['detail']); ?></td>
                </tr>
              <?php endforeach; ?>
            </tbody>
          </table>
        </div>

        <div class="pager">
          <a href="<?php echo $e($link($page - 1)); ?>" data-page="<?php echo $page - 1; ?>"
             class="<?php echo $page <= 1 ? 'dis' : ''; ?>">← 上一页</a>
          <span>第 <?php echo $page; ?> / <?php echo $pages; ?> 页 · 共 <?php echo number_format($total); ?> 条</span>
          <a href="<?php echo $e($link($page + 1)); ?>" data-page="<?php echo $page + 1; ?>"
             class="<?php echo $page >= $pages ? 'dis' : ''; ?>">下一页 →</a>
        </div>
        <?php
    }
    return (string)ob_get_clean();
}

/* 只返回明细片段（AJAX 翻页用），不输出整页 */
if (isset($_GET['part']) && $_GET['part'] === 'list') {
    header('Content-Type: text/html; charset=utf-8');
    header('Cache-Control: no-store');
    echo ssRenderLogList($rows, $page, $pages, $total, $link, $e);
    exit;
}
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>调用详情 · SS+ 家族站</title>
<style>
  * { margin:0; padding:0; box-sizing:border-box; }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif;
    background:#f5f5f5; color:#111; line-height:1.6; padding:0 0 60px;
  }
  header { background:#fff; border-bottom:1px solid #ebebeb; padding:18px 0; position:sticky; top:0; z-index:10; }
  .wrap { max-width:1080px; margin:0 auto; padding:0 20px; }
  header .wrap { display:flex; align-items:baseline; gap:12px; flex-wrap:wrap; }
  h1 { font-size:18px; font-weight:600; letter-spacing:.3px; }
  .card { background:#fff; border:1px solid #ebebeb; border-radius:14px; padding:22px; margin-top:16px; }
  h2 { font-size:15px; font-weight:600; margin-bottom:4px; }
  .desc { font-size:12.5px; color:#999; margin-bottom:14px; }

  /* ---------- 筛选 ---------- */
  .filter { display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-bottom:16px; }
  .filter a, .filter button {
    display:inline-block; border:1px solid #e2e2e2; border-radius:8px; padding:7px 14px;
    font-size:13px; color:#111; background:#fff; cursor:pointer; text-decoration:none;
  }
  .filter a:hover, .filter button:hover { border-color:#111; }
  .filter .on { background:#111; color:#fff; border-color:#111; }
  input[type=date] { border:1px solid #e2e2e2; border-radius:8px; padding:7px 12px; font-size:13px;
                     font-family:inherit; background:#fcfcfc; color:#111; }
  input[type=date]:focus { outline:none; border-color:#111; background:#fff; }

  /* ---------- 计数 ---------- */
  .nums { display:grid; grid-template-columns:repeat(4,1fr); gap:14px; }
  @media (max-width:640px) { .nums { grid-template-columns:repeat(2,1fr); } }
  .num { border:1px solid #eee; border-radius:12px; padding:16px 18px; background:#fcfcfc; }
  .num .k { font-size:13px; color:#666; }
  .num .v { font-size:32px; font-weight:600; letter-spacing:-.5px; margin-top:2px;
            font-variant-numeric:tabular-nums; }
  .num .u { font-size:12px; color:#bbb; margin-left:4px; font-weight:400; }
  .num .t { font-size:11.5px; color:#aaa; margin-top:2px; }
  .sum { margin-top:14px; font-size:12.5px; color:#888; }

  /* ---------- 明细表 ---------- */
  .table-wrap { border:1px solid #eee; border-radius:10px; overflow:auto; max-height:600px; margin-top:12px; }
  table.tbl { width:100%; border-collapse:collapse; font-size:13px; }
  table.tbl th { position:sticky; top:0; background:#fafafa; text-align:left; font-weight:600;
                 color:#666; padding:9px 10px; border-bottom:1px solid #eee; white-space:nowrap; }
  table.tbl td { padding:8px 10px; border-bottom:1px solid #f4f4f4; vertical-align:top; }
  table.tbl tr:last-child td { border-bottom:0; }
  table.tbl tr:nth-child(even) td { background:#fcfcfc; }
  table.tbl td.nowrap { white-space:nowrap; }
  .pill { display:inline-block; padding:1px 9px; border-radius:999px; font-size:11.5px; white-space:nowrap; }
  .pill.ok { background:#f0fdf4; color:#166534; border:1px solid #bbf7d0; }
  .pill.bad { background:#fef2f2; color:#991b1b; border:1px solid #fecaca; }
  .op { font-weight:500; }
  .empty { padding:16px; color:#bbb; font-size:13px; text-align:center; }
  .pager { display:flex; align-items:center; gap:10px; margin-top:14px; font-size:13px; color:#888; flex-wrap:wrap; }
  /* 明细区域：AJAX 翻页时淡出 */
  #logList { transition:opacity .15s; }
  #logList.loading { opacity:.45; pointer-events:none; }
  .pager a { border:1px solid #e2e2e2; border-radius:8px; padding:6px 12px; color:#111; text-decoration:none; background:#fff; }
  .pager a:hover { border-color:#111; }
  .pager a.dis { color:#ccc; border-color:#eee; pointer-events:none; }
  .foot { text-align:center; font-size:12px; color:#aaa; margin-top:26px; }

  /* ---------- 日期选择弹窗（固定长宽） ---------- */
  .dp-mask { display:none; position:fixed; left:0; top:0; right:0; bottom:0;
             background:rgba(0,0,0,.35); z-index:50; align-items:center; justify-content:center; }
  .dp-mask.on { display:flex; }
  .dp { width:320px; height:280px; background:#fff; border-radius:14px; overflow:hidden;
        box-shadow:0 8px 32px rgba(0,0,0,.22); display:flex; flex-direction:column; }
  .dp-head { display:flex; align-items:center; justify-content:space-between;
             padding:14px 16px; border-bottom:1px solid #eee; }
  .dp-title { font-size:14.5px; font-weight:600; }
  .dp-x { border:0; background:transparent; color:#bbb; font-size:19px; line-height:1;
          cursor:pointer; padding:0 2px; }
  .dp-x:hover { color:#111; }
  .dp-all { display:block; margin:12px 16px 0; padding:9px 12px; border:1px solid #e2e2e2;
            border-radius:8px; font-size:13px; color:#333; cursor:pointer; background:#fafafa;
            text-decoration:none; }
  .dp-all:hover { border-color:#111; background:#fff; }
  .dp-body { padding:16px 16px 0; }
  .dp-row { display:flex; gap:8px; }
  .dp-cell { flex:1; min-width:0; text-align:center; }
  .dp-cell span { display:block; font-size:12px; color:#888; margin-bottom:5px; }
  .dp-body select { width:100%; border:1px solid #e2e2e2; border-radius:8px; padding:7px 4px;
                    font-size:13.5px; font-family:inherit; background:#fcfcfc; color:#111;
                    text-align:center; }
  .dp-body select:focus { outline:none; border-color:#111; background:#fff; }
  .dp-tip { font-size:11.5px; color:#aaa; margin-top:10px; text-align:center; }
  .dp-foot { margin-top:auto; padding:12px 16px 16px; display:flex; gap:10px; }
  .dp-foot button { flex:1; border-radius:8px; padding:9px 0; font-size:13.5px; cursor:pointer; }
  .dp-ok { border:0; background:#111; color:#fff; }
  .dp-cancel { border:1px solid #e2e2e2; background:#fff; color:#111; }
  code { background:#f6f6f6; padding:2px 6px; border-radius:4px; font-size:12px; }
</style>
</head>
<body>

<header>
  <div class="wrap">
    <h1>SS+ 调用详情</h1>
    <a href="admin.php" style="margin-left:auto;font-size:13px;color:#111;text-decoration:none;border:1px solid #e2e2e2;border-radius:8px;padding:6px 12px">← 返回首页</a>
  </div>
</header>

<div class="wrap">

  <!-- ================= 统计 ================= -->
  <div class="card">
    <h2>调用次数</h2>
    <div class="desc">APP 每调用一次接口就会记一条，含操作时间、来源 IP 和是否成功。记录只增不删。</div>

    <div class="filter">
      <button type="button" id="pickDateBtn">选择日期</button>
      <?php if (!$isAll): ?>
        <span style="font-size:12.5px;color:#999">当前查看：<?php echo $e($date); ?></span>
      <?php else: ?>
        <span style="font-size:12.5px;color:#999">当前查看：全部记录</span>
      <?php endif; ?>
      <a href="admin_logs.php?export=log<?php echo $isAll ? '' : '&date=' . urlencode($date); ?>"
         style="margin-left:auto">导出日志</a>
    </div>

    <div class="nums">
      <div class="num">
        <div class="k">拉取</div>
        <div class="v"><?php echo number_format($stat['拉取']); ?><span class="u">次</span></div>
        <div class="t">APP 拉取 SS+ 数据</div>
      </div>
      <div class="num">
        <div class="k">修改</div>
        <div class="v"><?php echo number_format($stat['修改']); ?><span class="u">次</span></div>
        <div class="t">改已有的一条数据</div>
      </div>
      <div class="num">
        <div class="k">编辑</div>
        <div class="v"><?php echo number_format($stat['编辑']); ?><span class="u">次</span></div>
        <div class="t">新增一条数据</div>
      </div>
      <div class="num">
        <div class="k">删除</div>
        <div class="v"><?php echo number_format($stat['删除']); ?><span class="u">次</span></div>
        <div class="t">删掉一条数据</div>
      </div>
    </div>

    <div class="sum">
      共 <b><?php echo number_format($total); ?></b> 条记录 ·
      成功 <b><?php echo number_format($stat['total']); ?></b> 次 ·
      失败 <b><?php echo number_format($stat['fail']); ?></b> 次
    </div>
  </div>

  <!-- ================= 明细 ================= -->
  <div class="card">
    <h2>调用明细</h2>
    <div class="desc">按时间倒序，最多显示 <?php echo $perPage; ?> 条一页。</div>

    <div id="logList"><?php echo ssRenderLogList($rows, $page, $pages, $total, $link, $e); ?></div>
  </div>

</div>

<!-- ================= 日期选择弹窗 ================= -->
<div class="dp-mask" id="dpMask">
  <div class="dp">
    <div class="dp-head">
      <span class="dp-title">选择查看日期</span>
      <button type="button" class="dp-x" id="dpX">&times;</button>
    </div>

    <a class="dp-all" id="dpAll" href="admin_logs.php">全部记录（不按日期筛选）</a>

    <form method="get" action="admin_logs.php" id="dpForm">
      <div class="dp-body">
        <div class="dp-row">
          <div class="dp-cell"><span>年</span><select id="dpY" name="y"></select></div>
          <div class="dp-cell"><span>月</span><select id="dpM" name="m"></select></div>
          <div class="dp-cell"><span>日</span><select id="dpD" name="d"></select></div>
        </div>
        <input type="hidden" name="date" id="dpDate">
        <div class="dp-tip">只能选择今天及以前的日期</div>
      </div>

      <div class="dp-foot">
        <button type="button" class="dp-cancel" id="dpCancel">取消</button>
        <button type="submit" class="dp-ok">查看</button>
      </div>
    </form>
  </div>
</div>

<script>
(function () {
  var TODAY    = '<?php echo date('Y-m-d'); ?>';
  var INIT    = '<?php echo $initDate; ?>';
  var MIN_YEAR = <?php echo (int)date('Y') - 6; ?>;
  var CUR_Y = parseInt(TODAY.substr(0, 4), 10);
  var CUR_M = parseInt(TODAY.substr(5, 2), 10);
  var CUR_D = parseInt(TODAY.substr(8, 2), 10);
  /* 初值：上次查看的那一天（没有筛选时就是今天） */
  var INIT_Y = parseInt(INIT.substr(0, 4), 10);
  var INIT_M = parseInt(INIT.substr(5, 2), 10);
  var INIT_D = parseInt(INIT.substr(8, 2), 10);

  var mask = document.getElementById('dpMask');
  var btn  = document.getElementById('pickDateBtn');
  var elY  = document.getElementById('dpY');
  var elM  = document.getElementById('dpM');
  var elD  = document.getElementById('dpD');
  if (!mask || !btn || !elY) { return; }

  function opt(val, text, sel) {
    var o = document.createElement('option');
    o.value = val; o.textContent = text;
    if (sel) { o.selected = true; }
    return o;
  }

  // 年：最早年份 ~ 当前年，默认选中初值的年
  function fillYears() {
    elY.innerHTML = '';
    var def = (INIT_Y >= MIN_YEAR && INIT_Y <= CUR_Y) ? INIT_Y : CUR_Y;
    for (var i = MIN_YEAR; i <= CUR_Y; i++) {
      elY.appendChild(opt(i, String(i), i === def));
    }
  }

  // 月：当前年时不超过当前月；默认选中初值的月
  function fillMonths() {
    var y = parseInt(elY.value, 10);
    var max = (y === CUR_Y) ? CUR_M : 12;
    var def = (y === INIT_Y) ? INIT_M : 1;
    if (def > max) { def = max; }
    elM.innerHTML = '';
    for (var i = 1; i <= max; i++) {
      var v = (i < 10 ? '0' : '') + i;
      elM.appendChild(opt(v, i + ' 月', i === def));
    }
  }

  // 日：当月天数上限；当前月时不超过今天；默认选中初值的日
  function fillDays() {
    var y = parseInt(elY.value, 10);
    var m = parseInt(elM.value, 10);
    var max = new Date(y, m, 0).getDate();
    if (y === CUR_Y && m === CUR_M) { max = CUR_D; }
    var def = (y === INIT_Y && m === INIT_M) ? INIT_D : 1;
    if (def > max) { def = max; }
    elD.innerHTML = '';
    for (var i = 1; i <= max; i++) {
      var v = (i < 10 ? '0' : '') + i;
      elD.appendChild(opt(v, i + ' 日', i === def));
    }
  }

  function refresh() { fillMonths(); fillDays(); syncDate(); }

  // 同步到隐藏字段，随表单一起提交
  function syncDate() {
    var el = document.getElementById('dpDate');
    if (el) { el.value = elY.value + '-' + elM.value + '-' + elD.value; }
  }

  fillYears();
  refresh();

  elY.addEventListener('change', refresh);
  elM.addEventListener('change', function () { fillDays(); syncDate(); });
  elD.addEventListener('change', syncDate);

  function open()  { mask.classList.add('on'); }
  function close() { mask.classList.remove('on'); }

  btn.addEventListener('click', open);
  document.getElementById('dpX').addEventListener('click', close);
  document.getElementById('dpCancel').addEventListener('click', close);
  mask.addEventListener('click', function (e) { if (e.target === mask) { close(); } });

})();
</script>

<!-- ================= 明细区域 AJAX 翻页 ================= -->
<script>
(function () {
  var box = document.getElementById('logList');
  if (!box) { return; }

  box.addEventListener('click', function (ev) {
    var a = ev.target.closest ? ev.target.closest('a[data-page]') : null;
    if (!a || a.classList.contains('dis')) { return; }

    ev.preventDefault();
    var url = a.getAttribute('href') || '';
    if (!url) { return; }

    box.classList.add('loading');

    fetch(url + (url.indexOf('?') >= 0 ? '&' : '?') + 'part=list', {
      credentials: 'same-origin',
      headers: { 'X-Requested-With': 'fetch' }
    })
      .then(function (r) {
        if (!r.ok) { throw new Error('HTTP ' + r.status); }
        return r.text();
      })
      .then(function (html) {
        box.innerHTML = html;
        box.classList.remove('loading');
        // 翻完页滚回明细区顶部，否则停在长列表底部看不到新内容
        var top = box.getBoundingClientRect().top + window.pageYOffset - 76;
        if (window.pageYOffset > top) {
          window.scrollTo({ top: top, behavior: 'smooth' });
        }
      })
      .catch(function () {
        box.classList.remove('loading');
        location.href = url;      // 取片段失败就退回整页跳转
      });
  });
})();
</script>

</body>
</html>
