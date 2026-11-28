// Stub JNI implementation when MNN-LLM is not linked.
// Replace with mnn_jni.cpp and link MNN for real inference and embedding.
#include <jni.h>
#include <string>
#include <android/log.h>
#define STUB_LOG_TAG "com.xmankevin.lightspot.debug"

static bool s_loaded = false;

extern "C" {

// --- MnnNative (LLM) ---
JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_initMnnNative(JNIEnv *, jobject, jstring) {
    __android_log_print(ANDROID_LOG_WARNING, STUB_LOG_TAG,
        "MnnJniStub: initMnnNative called (stub). Build with MNN-LLM to get real implementation.");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_resetLlmSessionNative(JNIEnv *, jobject) {}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_loadModelNative(JNIEnv *, jobject, jstring, jstring, jstring, jint) {
    __android_log_print(ANDROID_LOG_WARNING, STUB_LOG_TAG,
        "MnnJniStub: loadModelNative called (stub), returning false. Build with MNN-LLM to get real implementation.");
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastLoadModelErrorCodeNative(JNIEnv *, jobject) {
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastTuningOpEncoderNumberNative(JNIEnv *, jobject) {
    return 0;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_unloadModelNative(JNIEnv *, jobject) {
    s_loaded = false;
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_isLoadedNative(JNIEnv *, jobject) {
    return s_loaded ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastLoadBackendNative(JNIEnv *env, jobject) {
    return env->NewStringUTF("cpu");
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_generateNative(JNIEnv *env, jobject, jstring, jstring, jint, jstring) {
    return env->NewStringUTF("");
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_generateStreamingNative(
    JNIEnv *env, jobject, jstring, jstring, jint, jstring, jobject) {
    return env->NewStringUTF("");
}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_checkModelDynamicShapeNative(JNIEnv *, jobject, jstring) {
    return -1; // stub: 检测失败
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_probeOpenClSupportNative(JNIEnv *env, jobject) {
    return env->NewStringUTF("unsupported:stub_build");
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_probeHexagonSupportNative(JNIEnv *env, jobject, jstring) {
    return env->NewStringUTF("unsupported:stub_build");
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_debugWarmupChunkSizesNative(JNIEnv *env, jobject, jintArray) {
    return env->NewStringUTF("error:stub_build");
}

// 以下 stub 与 mnn_jni.cpp 同名 JNI 一一对应（JniStubParityGuardTest 冻结差集为空）；
// 只记一条 warning 并返回安全默认值，保证 stub 构建下调用不 UnsatisfiedLinkError。
static void stubNoop(const char *name) {
    __android_log_print(ANDROID_LOG_WARNING, STUB_LOG_TAG, "MnnJniStub: %s called (stub, no-op).", name);
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setUseHexagonNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setUseHexagonNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setUseOpenClNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setUseOpenClNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setLookaheadEnabledNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setLookaheadEnabledNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setDraftPredictLengthNative(JNIEnv *, jobject, jint) {
    stubNoop("setDraftPredictLengthNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setEnableThinkingNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setEnableThinkingNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setPowerModeNative(JNIEnv *, jobject, jstring) {
    stubNoop("setPowerModeNative");
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getActualPipelineNative(JNIEnv *env, jobject) {
    return env->NewStringUTF("");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_requestCancelGenerationNative(JNIEnv *, jobject) {
    stubNoop("requestCancelGenerationNative");
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_waitForGenerationIdleNative(JNIEnv *, jobject, jlong) {
    return JNI_TRUE; // stub 无生成，视为已 idle
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_resetCancelFlagNative(JNIEnv *, jobject) {
    stubNoop("resetCancelFlagNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setStructuredJsonDecodeNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setStructuredJsonDecodeNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setTranslationGreedyDecodeNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setTranslationGreedyDecodeNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setFreeformSummaryGreedyDecodeNative(JNIEnv *, jobject, jboolean) {
    stubNoop("setFreeformSummaryGreedyDecodeNative");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_setInboxTriageExpectedBucketsNative(JNIEnv *, jobject, jint) {
    stubNoop("setInboxTriageExpectedBucketsNative");
}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_wasLastGenerationGarbageNative(JNIEnv *, jobject) {
    return JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnNative_getLastContextJsonNative(JNIEnv *, jobject) {
    return nullptr; // Kotlin 侧为 String?，null 表示无上下文
}

// --- MnnEmbeddingNative (Embedding) ---
// 签名必须与 mnn_jni.cpp 完全一致：modelPath + 显式后端顺序（缺失/不一致会导致 UnsatisfiedLinkError 闪退）。
JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_loadModelEmbeddingNative(JNIEnv *, jobject, jstring, jobjectArray) {
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_setEmbeddingComputeProfileNative(JNIEnv *, jobject, jint, jstring, jint, jlong) {}

JNIEXPORT jint JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_queryEmbeddingStateNative(JNIEnv *, jobject) {
    return 0; // NOT_LOADED
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_getEmbeddingBackendNative(JNIEnv *env, jobject) {
    return env->NewStringUTF("");
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_unloadModelEmbeddingNative(JNIEnv *, jobject) {}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_isLoadedEmbeddingNative(JNIEnv *, jobject) {
    return JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_encodeNative(JNIEnv *env, jobject, jstring) {
    return nullptr;
}

JNIEXPORT jobjectArray JNICALL
Java_com_xmankevin_lightspot_native_MnnEmbeddingNative_encodeBatchNative(JNIEnv *, jobject, jobjectArray) {
    return nullptr;
}

// --- MnnTtsNative (TTS 多文件) ---
JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_loadModelTtsNative(JNIEnv *, jobject, jstring, jstring) {
    __android_log_print(ANDROID_LOG_WARNING, STUB_LOG_TAG,
        "MnnJniStub: loadModelTtsNative called (stub), returning false. Build with MNN-LLM to get real implementation.");
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_unloadModelTtsNative(JNIEnv *, jobject) {}

JNIEXPORT jboolean JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_isLoadedTtsNative(JNIEnv *, jobject) {
    return JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_getLastErrorTtsNative(JNIEnv *env, jobject) {
    return env->NewStringUTF("mnn_stub_not_loaded");
}

JNIEXPORT jbyteArray JNICALL
Java_com_xmankevin_lightspot_native_MnnTtsNative_synthesizeToPcmNative(JNIEnv *, jobject, jstring, jstring) {
    return nullptr;
}

} // extern "C"
