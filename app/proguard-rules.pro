# === 基础属性 ===
# 泛型签名 / 内部类 / 注解：Retrofit 解析 suspend 返回类型、kotlinx.serialization 生成的序列化器需要。
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
# 崩溃栈可经 mapping.txt 还原到源文件行号。
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# === 应用代码：默认参与 R8 收缩 / 优化 / 混淆，只为「按名字访问」的成员单独保留 ===

# JNI 回调：mnn_jni.cpp 以 GetMethodID(cls, "onChunk", "(Ljava/lang/String;)V") 按名字回调流式片段。
# native 方法与其所在类的名字由 AGP 默认规则（keepclasseswithmembernames native）保留。
-keep interface com.xmankevin.lightspot.native.MnnNative$StreamChunkListener {
    void onChunk(java.lang.String);
}
-keepclassmembers class * implements com.xmankevin.lightspot.native.MnnNative$StreamChunkListener {
    void onChunk(java.lang.String);
}

# ViewModel：默认 Factory 经反射调用无参 / Application 构造器。
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}

# PDF 阅读面：ArticlePdfViewerHost 按名字反射取阅读器视图与惯性滚动器（横竖屏恢复位置、回顶停惯性）。
-keepclassmembers class androidx.pdf.compose.PdfViewerState {
    androidx.pdf.view.PdfView getPdfView$pdf_compose();
}
-keepclassmembers class androidx.pdf.view.PdfView {
    androidx.pdf.view.RelativeScroller scroller;
}

# === Compose（手势包；PointerInputScopeImpl 在当前 Compose 已不存在，不再 keep 过时类名）===
-keep class androidx.compose.foundation.gestures.** { *; }

-dontwarn androidx.compose.**
