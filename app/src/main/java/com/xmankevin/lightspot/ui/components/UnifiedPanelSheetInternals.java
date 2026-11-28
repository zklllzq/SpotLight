package com.xmankevin.lightspot.ui.components;

import androidx.annotation.OptIn;
import androidx.compose.animation.core.FiniteAnimationSpec;
import androidx.compose.material3.ExperimentalMaterial3Api;
import androidx.compose.material3.SheetState;
import androidx.compose.material3.SheetValue;

/**
 * Material3 1.4 的 SheetState 拉起/收起 motion 与拖拽锚点是 Kotlin internal，字节码为带 {@code $material3} 后缀的 public 方法。
 * Java 按字节码签名直接调用：编译期校验（M3 改签名即编译失败），不必压制 Kotlin 的 INVISIBLE_REFERENCE 诊断。
 */
@OptIn(markerClass = ExperimentalMaterial3Api.class)
final class UnifiedPanelSheetInternals {

    private UnifiedPanelSheetInternals() {
    }

    static void setMotionSpecs(SheetState state, FiniteAnimationSpec<Float> spec) {
        state.setShowMotionSpec$material3(spec);
        state.setHideMotionSpec$material3(spec);
    }

    static float anchorPosition(SheetState state, SheetValue value) {
        return state.getAnchoredDraggableState$material3().getAnchors().positionOf(value);
    }
}
