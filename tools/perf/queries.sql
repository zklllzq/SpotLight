-- LightSpot 文章页转场性能分析 SQL
-- 每个查询用 `-- @@ title` 分隔；analyze.sh 会按块分别调用 trace_processor
-- 目标：定位 ~300ms 进入动画窗内掉帧根因

-- @@ LS.* sections 时间序
SELECT
  name AS section,
  printf('%.2f ms', dur/1e6) AS dur_ms,
  printf('%.3f s',  ts/1e9)  AS ts
FROM slice
WHERE name LIKE 'LS.%'
ORDER BY ts;

-- @@ LS.* 耗时聚合
SELECT
  name AS section,
  COUNT(*) AS hits,
  printf('%.2f ms', SUM(dur)/1e6) AS total_ms,
  printf('%.2f ms', MAX(dur)/1e6) AS max_ms,
  printf('%.2f ms', AVG(dur)/1e6) AS avg_ms
FROM slice
WHERE name LIKE 'LS.%'
GROUP BY name
ORDER BY SUM(dur) DESC;

-- @@ 主线程 Choreographer#doFrame 超 16ms
WITH proc AS (
  SELECT upid, pid FROM process WHERE name = 'com.xmankevin.lightspot.debug' LIMIT 1
),
ui AS (
  SELECT t.utid FROM thread t, proc p
  WHERE t.upid = p.upid AND t.tid = p.pid
)
SELECT
  printf('%.3f s',  s.ts/1e9)  AS at,
  printf('%.2f ms', s.dur/1e6) AS dur_ms,
  s.name
FROM slice s
JOIN thread_track tt ON s.track_id = tt.id
JOIN ui u ON tt.utid = u.utid
WHERE (s.name = 'Choreographer#doFrame' OR s.name = 'doFrame')
  AND s.dur > 16e6
ORDER BY s.dur DESC
LIMIT 30;

-- @@ 主线程 超 32ms 的任意 slice（可能是真正罪魁）
WITH proc AS (
  SELECT upid, pid FROM process WHERE name = 'com.xmankevin.lightspot.debug' LIMIT 1
),
ui AS (
  SELECT t.utid FROM thread t, proc p
  WHERE t.upid = p.upid AND t.tid = p.pid
)
SELECT
  printf('%.3f s',  s.ts/1e9)  AS at,
  printf('%.2f ms', s.dur/1e6) AS dur_ms,
  s.name
FROM slice s
JOIN thread_track tt ON s.track_id = tt.id
JOIN ui u ON tt.utid = u.utid
WHERE s.dur > 32e6
ORDER BY s.dur DESC
LIMIT 30;

-- @@ 打开窗内主线程 TOP 忙段（>2ms）
WITH proc AS (
  SELECT upid, pid FROM process WHERE name = 'com.xmankevin.lightspot.debug' LIMIT 1
),
ui AS (
  SELECT t.utid FROM thread t, proc p WHERE t.upid = p.upid AND t.tid = p.pid
),
win AS (
  SELECT ts AS ts_start, ts + dur AS ts_end
  FROM slice WHERE name = 'LS.Article.openArticle.total'
  ORDER BY ts DESC LIMIT 1
)
SELECT
  printf('%.2f ms', s.dur/1e6) AS dur_ms,
  s.name,
  printf('%.3f s',  s.ts/1e9)  AS at
FROM slice s
JOIN thread_track tt ON s.track_id = tt.id
JOIN ui u ON tt.utid = u.utid, win w
WHERE s.ts >= w.ts_start AND s.ts <= (w.ts_end + 500e6)
  AND s.dur > 2e6
ORDER BY s.dur DESC
LIMIT 30;

-- @@ 打开窗内 全进程 TOP 忙段（>4ms）
WITH proc AS (
  SELECT upid FROM process WHERE name = 'com.xmankevin.lightspot.debug' LIMIT 1
),
win AS (
  SELECT ts AS ts_start, ts + dur AS ts_end
  FROM slice WHERE name = 'LS.Article.openArticle.total'
  ORDER BY ts DESC LIMIT 1
)
SELECT
  t.name AS thread,
  printf('%.2f ms', s.dur/1e6) AS dur_ms,
  s.name AS slice
FROM slice s
JOIN thread_track tt ON s.track_id = tt.id
JOIN thread t ON tt.utid = t.utid
JOIN proc p ON t.upid = p.upid, win w
WHERE s.ts >= w.ts_start AND s.ts <= (w.ts_end + 500e6)
  AND s.dur > 4e6
ORDER BY s.dur DESC
LIMIT 30;

-- @@ Compose 热点：Recomposer/measure/layout/draw 汇总
WITH proc AS (
  SELECT upid, pid FROM process WHERE name = 'com.xmankevin.lightspot.debug' LIMIT 1
),
ui AS (
  SELECT t.utid FROM thread t, proc p
  WHERE t.upid = p.upid AND t.tid = p.pid
)
SELECT
  s.name,
  COUNT(*) AS hits,
  printf('%.2f ms', SUM(s.dur)/1e6) AS total_ms,
  printf('%.2f ms', MAX(s.dur)/1e6) AS max_ms,
  printf('%.2f ms', AVG(s.dur)/1e6) AS avg_ms
FROM slice s
JOIN thread_track tt ON s.track_id = tt.id
JOIN ui u ON tt.utid = u.utid
WHERE s.name IN (
  'Recomposer:recompose', 'Compose:recompose',
  'AndroidOwner:measureAndLayout', 'AndroidOwner:onMeasure', 'AndroidOwner:onLayout',
  'measureAndLayout', 'Record View#draw()', 'traversal', 'animation',
  'Choreographer#doFrame'
)
GROUP BY s.name
ORDER BY SUM(s.dur) DESC;

-- @@ SurfaceFlinger 实际掉帧
SELECT
  printf('%.3f s',  ts/1e9)  AS at,
  printf('%.2f ms', dur/1e6) AS dur_ms,
  jank_type,
  on_time_finish,
  layer_name
FROM actual_frame_timeline_slice
WHERE jank_type != 'None' AND layer_name LIKE '%lightspot%'
ORDER BY ts
LIMIT 30;
