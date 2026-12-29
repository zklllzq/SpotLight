# Phase 5 证据 · v14719-unplanned-dep-bumps

## 批次 A
RED: V14719 batchA 失败 AssertionError L43（旧 datastore 1.2.0）
GREEN: V14719 2 tests PASS after toml 1.2.1 / lifecycle 2.11.0 / core-ktx 1.19.0 / coroutines 1.11.0
BUILD: assembleDebug SUCCESS; activity-compose 仍 1.13.0; 玻璃五件套 PASS

## 批次 B
RED: V14719 batchB_jsoup1231 失败 AssertionError L88（旧 jsoup 1.18.1）
GREEN: V14719 + IthomeTable* + ArticleContentParser* + HtmlLinkParser + TranslationPostProcessor + TranslatedHtmlParagraphRealign PASS after toml 1.23.1
BUILD: assembleDebug SUCCESS; 玻璃五件套 + DialogWidth PASS

## 批次 C
RED: V14719 batchC_window151 失败 AssertionError L94（旧 window 1.2.0）
GREEN: V14719 + LightSpotAdaptiveInfoTest PASS after toml 1.5.1；未改 AdaptiveInfo 源码（API 兼容）；未改 Rotation*
BUILD: assembleDebug SUCCESS; 玻璃五件套 + DialogWidth PASS；折叠/分屏 manual-qa=未测

## 批次 D
RED: V14719 batchD_media3_1_10_1 失败 AssertionError L100（旧 media3 1.5.1）
GREEN: V14719 + Media3HdrPlayerViewInflateTest + VideoPlayerHdrFullscreenTest PASS after toml 1.10.1
BUILD: assembleDebug SUCCESS; assembleRelease SUCCESS（1m55s；VideoBlockView TrackSelectionParameters.Builder deprecated warning）；玻璃五件套 + DialogWidth PASS

## 批次 E
RED: V14719 batchE pins AssertionError L106；classpath dump 仍 4.12.0（L137）
GREEN: catalog retrofit/converter-gson 3.0.0 + okhttp 5.4.0 + force okhttp/okhttp-android/okhttp-jvm；dump=`okhttp-android:5.4.0` + `logging-interceptor:5.4.0` + retrofit 3.0.0（无 4.x）
BUILD: assembleDebug SUCCESS; assembleRelease SUCCESS；玻璃五件套 + DialogWidth PASS

## 批次 F
RED: V14719 batchF_testStackPins 失败 AssertionError L158（junit 仍 1.2.1）
GREEN: ext-junit 1.3.0 / espresso 3.7.0 / uiautomator 2.4.0 / test-core+rules 1.7.0 catalog；去掉 1.6.1 硬编码
BUILD: compileDebugAndroidTestKotlin SUCCESS（无 compileReleaseAndroidTestKotlin 任务，debug 为项目等价）；assembleDebug SUCCESS；玻璃五件套 + DialogWidth PASS

## 批次 G
RED: V14719 batchG 失败 AssertionError L177（macro 仍 1.2.4）
GREEN: macro-junit4 1.4.1 + profileinstaller 1.4.1；baselineprofile 插件保持 `1.5.0-alpha07`（AGP 9 线；不得退 1.4.1）
BUILD: compileBenchmarkReleaseKotlin SUCCESS；assembleDebug SUCCESS；assembleRelease SUCCESS；玻璃五件套 + DialogWidth PASS

## 版本号
RED: V14719 versionNameAndCode_14719 失败 AssertionError L199（仍 1.4.7.18/14718）
GREEN: app versionName 1.4.7.19 / versionCode 14719；V14718 仅改 version 两处；V14719+V14718 守卫 PASS
BUILD: assembleDebug SUCCESS；assembleRelease SUCCESS；玻璃五件套 + DialogWidth PASS

## 文档
README 当前版本 1.4.7.19；UPGRADE 新开 1.4.7.19 块（A–G、OkHttp force、失败出口、Haze/Backdrop 未升、Daemon JVM 21）

## 收尾
Haze 2.0.0-alpha03 / Backdrop 2.0.0 / BOM 2026.08.00 / Coil 3.5.0 未升；无视觉降级 diff；无整文件 restore
