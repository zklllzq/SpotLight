package com.xmankevin.lightspot.ui.components

import com.xmankevin.lightspot.ui.unified.unifiedDialogConfirmIconForText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedDialogFooterTest {

    @Test
    fun unifiedDialogConfirmIconForText_mapsKnownLabels() {
        assertEquals(Icons.Default.Save, unifiedDialogConfirmIconForText("保存"))
        assertEquals(Icons.Default.Delete, unifiedDialogConfirmIconForText("删除"))
        assertEquals(Icons.Default.Add, unifiedDialogConfirmIconForText("创建"))
        assertEquals(Icons.Default.Add, unifiedDialogConfirmIconForText("新建主题"))
        assertEquals(Icons.Default.Close, unifiedDialogConfirmIconForText("关闭"))
        assertEquals(Icons.Default.Check, unifiedDialogConfirmIconForText("确认"))
    }
}
