package com.mediaflow.core.util

import android.util.Log

object FlowLog {
    fun d(tag: String, msg: String) = runCatching { Log.d(tag, msg) }
    fun e(tag: String, msg: String) = runCatching { Log.e(tag, msg) }
}
