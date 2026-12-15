package com.xmankevin.lightspot.ui.components;

import androidx.annotation.OptIn;
import androidx.compose.animation.core.FiniteAnimationSpec;
import androidx.compose.material3.ExperimentalMaterial3Api;
import androidx.compose.material3.SheetState;
import androidx.compose.material3.SheetValue;

/**
 * Material3 1.5 的 SheetState 拉起/收起 motion 与拖拽锚点是 Kotlin internal。
 * 字节码后缀为 {@code $androidx_compose_material3_material3}。Java 按该签名调用，改名即编译失败。
 */
@OptIn(markerClass = ExperimentalMaterial3Api.class)
final class UnifiedPanelSheetInternals {

    private UnifiedPanelSheetInternals() {
    }

    static void setMotionSpecs(SheetState state, FiniteAnimationSpec<Float> spec) {
        state.setShowMotionSpec$androidx_compose_material3_material3(spec);
        state.setHideMotionSpec$androidx_compose_material3_material3(spec);
    }

    static float anchorPosition(SheetState state, SheetValue value) {
        return state.getAnchoredDraggableState$androidx_compose_material3_material3()
            .getAnchors()
            .positionOf(value);
    }
}
