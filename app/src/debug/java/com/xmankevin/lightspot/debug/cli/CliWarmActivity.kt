package com.xmankevin.lightspot.debug.cli

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.xmankevin.lightspot.MainActivity
import com.xmankevin.lightspot.ui.adaptive.EXTRA_QA_FORCE_CANDYBAR_LANDSCAPE

/**
 * 透明唤起页：把调试包拉到前台，首页可点后再由命令通道执行收件箱。
 */
class CliWarmActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forward = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (intent?.getBooleanExtra(EXTRA_QA_FORCE_CANDYBAR_LANDSCAPE, false) == true) {
            forward.putExtra(EXTRA_QA_FORCE_CANDYBAR_LANDSCAPE, true)
        }
        startActivity(forward)
        finish()
    }
}
