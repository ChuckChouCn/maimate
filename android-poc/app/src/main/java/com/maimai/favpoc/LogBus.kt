package com.maimai.favpoc

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object LogBus {
    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val history = ArrayList<String>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val vpnRunning = AtomicBoolean(false)
    val passthroughCount = AtomicInteger(0)

    @Volatile
    var lastStatus: String = "未启动"

    @Volatile
    var trafficStats: String = "tx=0 rx=0"

    fun log(msg: String) {
        val line = "[${timeFmt.format(Date())}] $msg"
        Log.i("MaimaiFavPoc", msg)
        synchronized(history) {
            history.add(line)
            if (history.size > 200) {
                history.removeAt(0)
            }
        }
        listeners.forEach { it(line) }
    }

    fun getHistory(): List<String> = synchronized(history) { history.toList() }

    fun addListener(listener: (String) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }

    fun clear() {
        synchronized(history) { history.clear() }
        passthroughCount.set(0)
    }
}
