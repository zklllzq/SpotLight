package com.xmankevin.lightspot.native
import android.util.Log
import java.lang.reflect.Modifier

/**
 * Release R8（optimize + 混淆 + 资源收缩）完整性探针。
 * 启动时用反射确认「必须按名字访问」的成员仍在原名：JNI native 方法、C++ 按名回调的 [MnnNative.StreamChunkListener.onChunk]。
 * 其余应用类本就参与混淆，不在此检查。只打 [Log.i]，不抛给用户；tag [TAG] 在 release/debug 均可见。
 */
object ReleaseMinifyIntegrityProbe {

    const val TAG = "LightSpot/R8"

    enum class Kind { CLASS, NATIVE_METHOD, METHOD }

    data class Check(
        val id: String,
        val kind: Kind,
        val className: String,
        val methodName: String? = null,
    )

    val checks: List<Check> = listOf(
        Check("jni-mnn-class", Kind.CLASS, "com.xmankevin.lightspot.native.MnnNative"),
        Check("jni-mnn-init", Kind.NATIVE_METHOD, "com.xmankevin.lightspot.native.MnnNative", "initMnnNative"),
        Check("jni-mnn-load", Kind.NATIVE_METHOD, "com.xmankevin.lightspot.native.MnnNative", "loadModelNative"),
        Check("jni-mnn-generate", Kind.NATIVE_METHOD, "com.xmankevin.lightspot.native.MnnNative", "generateNative"),
        Check("jni-mnn-unload", Kind.NATIVE_METHOD, "com.xmankevin.lightspot.native.MnnNative", "unloadModelNative"),
        Check("jni-mnn-loaded", Kind.NATIVE_METHOD, "com.xmankevin.lightspot.native.MnnNative", "isLoadedNative"),
        Check("jni-emb-class", Kind.CLASS, "com.xmankevin.lightspot.native.MnnEmbeddingNative"),
        Check(
            "jni-emb-load",
            Kind.NATIVE_METHOD,
            "com.xmankevin.lightspot.native.MnnEmbeddingNative",
            "loadModelEmbeddingNative",
        ),
        Check(
            "jni-emb-encode",
            Kind.NATIVE_METHOD,
            "com.xmankevin.lightspot.native.MnnEmbeddingNative",
            "encodeNative",
        ),
        Check(
            "jni-emb-unload",
            Kind.NATIVE_METHOD,
            "com.xmankevin.lightspot.native.MnnEmbeddingNative",
            "unloadModelEmbeddingNative",
        ),
        Check(
            "jni-callback-on-chunk",
            Kind.METHOD,
            "com.xmankevin.lightspot.native.MnnNative\$StreamChunkListener",
            "onChunk",
        ),
        Check("compose-gestures", Kind.CLASS, "androidx.compose.foundation.gestures.Orientation"),
    )

    fun run() {
        checks.forEach { check ->
            val ok = evaluate(check)
            val target = check.methodName?.let { "${check.className}#$it" } ?: check.className
            Log.i(TAG, "${if (ok) "OK" else "FAIL"} ${check.id} $target")
        }
    }

    fun evaluate(check: Check): Boolean {
        return try {
            val clazz = Class.forName(check.className)
            when (check.kind) {
                Kind.CLASS -> true
                Kind.NATIVE_METHOD -> {
                    val name = check.methodName ?: return false
                    clazz.declaredMethods.any { it.name == name && Modifier.isNative(it.modifiers) }
                }
                Kind.METHOD -> {
                    val name = check.methodName ?: return false
                    clazz.declaredMethods.any { it.name == name }
                }
            }
        } catch (_: Throwable) {
            false
        }
    }
}
