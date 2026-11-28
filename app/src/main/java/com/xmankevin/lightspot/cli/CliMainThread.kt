package com.xmankevin.lightspot.cli

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 命令从套接字线程进来，改界面必须回到主线程（底栏选中、打开设置子页等）。
 */
object CliMainThread {
    private val main = Handler(Looper.getMainLooper())

    /** [block] 一定在主线程执行：已在主线程直接跑，否则投递过去并等结果。 */
    @AnyThread
    fun <T> run(@MainThread block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            // lint 看不懂上面的 Looper 判断。
            @SuppressLint("ThreadConstraint")
            val here = block()
            return here
        }
        val done = CountDownLatch(1)
        val box = arrayOfNulls<Any?>(1)
        val err = arrayOfNulls<Throwable>(1)
        main.post {
            try {
                box[0] = block()
            } catch (t: Throwable) {
                err[0] = t
            } finally {
                done.countDown()
            }
        }
        if (!done.await(8, TimeUnit.SECONDS)) {
            error("主线程执行超时")
        }
        err[0]?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return box[0] as T
    }
}
