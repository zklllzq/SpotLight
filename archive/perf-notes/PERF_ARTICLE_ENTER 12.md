# Article 进场 Perfetto / Systrace 对照（baseline 生成前后）

## 埋点名（代码侧）

[`PerfTrace`](../app/src/main/java/com/xmankevin/lightspot/util/PerfTrace.kt) 统一前缀 **`LS.`**。在 Perfetto（或 Studio System Trace）里请搜 **`LS.Article.enter`**，对应：

| 切片名 | 含义 |
|--------|------|
| `LS.Article.enter.window` | 文章覆盖层打开窗口（含转场窗口） |
| `LS.Article.enter.wait` | 转场结束后错峰再等帧 / stagger |
| `LS.Article.exit.window` | 关闭文章 |

主页快照：`LS.Home.freeze.blit`、`LS.Home.snapshot.record`。

## 合并 baseline-prof 前 diff（成本低）

生成产物通常在构建目录；合并入 `app/src/main/baseline-prof.txt` 前：

```bash
chmod +x scripts/check-baseline-prof.sh
./scripts/check-baseline-prof.sh app/src/main/baseline-prof.txt
./scripts/check-baseline-prof.sh path/to/generated-baseline-prof.txt
```

可选与当前主干对比：

```bash
diff -u app/src/main/baseline-prof.txt path/to/generated-baseline-prof.txt | less
# 或
OLD=app/src/main/baseline-prof.txt NEW=path/to/generated.txt ./scripts/check-baseline-prof.sh --diff
```

确认仍含 **`ArticleDetailOverlayKt`、`ArticleScreenKt`** 等 `Lcom/...` 行后再提交。

## Release APK + Perfetto 对照（成本中）

「生成前 / 生成后」各装一次 **同一机型**、同一场景（冷启动 → 点一条资讯进文章），各录一段 trace，对比 **`LS.Article.enter.wait`** 耗时（或 window 全长）。

### 方式 A：adb + perfetto（约 15s，按需改包名）

```bash
adb shell "perfetto -o /data/local/tmp/ls.perfetto -t 15s \
  sched freq idle am wm gfx view binder hal dalvik input res rs ss"

# 前台操作：启动 App → 点资讯进文章 → 返回（在 15s 内完成）

adb pull /data/local/tmp/ls.perfetto .
```

用 [ui.perfetto.dev](https://ui.perfetto.dev) 打开，搜索 **`LS.Article`**。

### 方式 B：Android Studio

Profiler → **System Trace**（或 CPU Recording 中带 System Trace），录制同样操作后，在时间轴搜索 **`LS.Article.enter`**。

### 对照注意

- 首次点击受 JIT 影响大；可多录几次取中位数。
- baseline 主要缩短 **dex 热点解释编译**；若瓶颈在 IO/WebView，slice 降幅可能不明显。
- Release 需 **`debuggable` false** 时可仅用 Perfetto；如需 `atrace`，部分机型仍可用 `adb shell atrace`，优先 Perfetto。
