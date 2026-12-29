## 1. 菜单选已有的页

### Task 1: 文章没盖住时菜单不采预挂层 · type: behavior

- [x] 1.1 RED：先写失败测试，竖屏文章层挂着但没盖住页面时，菜单选源结果是带着列表的那一页，不是预挂层。跑该测试，确认目前失败。
- [x] 1.2 GREEN：预挂层仍创建现有采样源；只有文章正在盖住或正在收回时才把它登记成前台页。不新增采样层。上述测试通过。
- [x] 1.3 BUILD：`./gradlew :app:testReleaseUnitTest --tests 'com.xmankevin.lightspot.ui.unified.UnifiedDialogBackdropAndPressOverflowRegressionTest'` 与新增选源测试通过。文章打开时菜单仍采文章层。

## 2. 标题同一段

### Task 2: 返回时跟当时露着的标题 · type: behavior

- [x] 2.1 RED：测试「正文大标题还有任意部分露着 → 跟正文大标题；完全滑走 → 跟顶栏；设置入口跟子页顶栏」。先失败。
- [x] 2.2 GREEN：打开和返回用同一段标题，从入口飞到这段、再飞回。页内另一份标题在飞行时不另画。测试通过。
- [x] 2.3 自检：不改文章回顶动效（mem-046）。回顶相关现有测试仍通过。

## 3. 返回时内容渐隐

### Task 3: 收回一开始其余内容就渐隐 · type: behavior

- [x] 3.1 RED：测试返回时除标题外的内容从收回开始渐隐，不再等收回后段才整页一起淡。先失败。
- [x] 3.2 GREEN：整页仍缩回入口。飞行标题不吃这段透明度。没有入口时仍短淡出。测试通过。
- [x] 3.3 BUILD：现有长出时长测试（500 / 460）仍通过。

## 4. 光晕跟着内容变淡

### Task 4: 返回不等光晕，更亮的一层也淡 · type: behavior

- [x] 4.1 RED：测试返回立即开始，光晕透明度与内容渐隐同一进度，更亮的一层也乘这一个进度。平时点击时长常量仍是 640。先失败或锁住 640 的现有测试保持。
- [x] 4.2 GREEN：不把松手状态拨回按压，不关模糊，不拆形变，不改进入下一级的短消散。测试通过。
- [x] 4.3 BUILD：`InteractiveChromeGlowNavigationGateTest` 与光晕时长相关现有测试通过。

## 5. 版本与说明

### Task 5: 版本号更新 · type: verify-build

- [x] 5.1 核对当前 versionName 1.5.0.03、versionCode 15003。
- [x] 5.2 写入 versionName 1.5.0.04、versionCode 15004。只改这两项。
- [x] 5.3 BUILD：构建产物版本与目标一致。
- [x] 5.4 本 task 完成。

## 6. 版本说明

本 change 跳过视觉 mockup 审阅。

### Task 6: README 与 UPGRADE 刷新 · type: verify-build

- [x] 6.1 UPGRADE 新增 1.5.0.04 一节：标题同一段、返回内容渐隐、光晕跟着淡、竖屏筛选菜单采到列表。不写新的存储格式。
- [x] 6.2 README 当前版本改为 1.5.0.04，并指向这一节。
- [x] 6.3 自检：没有两段重复的当前版本说明。
- [x] 6.4 本 task 完成。
