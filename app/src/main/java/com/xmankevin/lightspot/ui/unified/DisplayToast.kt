package com.xmankevin.lightspot.ui.unified
import android.content.Context
import android.widget.Toast
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.DisplayTextKind
fun showDisplayToast(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
    val formatted = DisplayCopyGateway.formatForDisplay(message, DisplayTextKind.Toast)
    Toast.makeText(context, formatted, duration).show()
}
