package com.androidmanager.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.androidmanager.MainActivity
import com.androidmanager.data.Permissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ForceStopProgress(val done: Int, val total: Int, val current: String?)
data class ForceStopResult(val stopped: Int, val total: Int)

/**
 * Automates the system "App info → Force stop → OK" flow for a queue of packages.
 * Works only after the user enables the "Android Manager" accessibility service.
 */
object ForceStopController {
    enum class Stage { IDLE, WAIT_BUTTON, WAIT_CONFIRM, FINISHING }

    private val handler = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<String>()

    @Volatile var stage = Stage.IDLE
        internal set
    @Volatile var current: String? = null
        private set
    private var total = 0
    private var stopped = 0
    private var processed = 0

    private val _progress = MutableStateFlow<ForceStopProgress?>(null)
    val progress: StateFlow<ForceStopProgress?> = _progress.asStateFlow()

    private val _result = MutableStateFlow<ForceStopResult?>(null)
    val result: StateFlow<ForceStopResult?> = _result.asStateFlow()

    val active: Boolean get() = stage != Stage.IDLE

    private val timeout = Runnable { ForceStopService.instance?.let { next(it) } }

    fun start(context: Context, packages: List<String>): Boolean {
        val svc = ForceStopService.instance ?: return false
        queue.clear()
        queue.addAll(packages.filter { it != context.packageName }.distinct())
        if (queue.isEmpty()) return false
        total = queue.size; stopped = 0; processed = 0
        _result.value = null
        next(svc)
        return true
    }

    fun cancel() {
        queue.clear()
        ForceStopService.instance?.let { finish(it) } ?: run { stage = Stage.IDLE; _progress.value = null }
    }

    fun consumeResult() { _result.value = null }

    internal fun onStopped(ctx: Context) {
        stopped++
        stage = Stage.FINISHING
        handler.removeCallbacks(timeout)
        handler.postDelayed({ next(ctx) }, 450)
    }

    internal fun onSkip(ctx: Context) {
        stage = Stage.FINISHING
        handler.removeCallbacks(timeout)
        handler.postDelayed({ next(ctx) }, 150)
    }

    private fun next(ctx: Context) {
        handler.removeCallbacks(timeout)
        val pkg = queue.removeFirstOrNull()
        if (pkg == null) { finish(ctx); return }
        current = pkg
        processed++
        _progress.value = ForceStopProgress(processed - 1, total, pkg)
        stage = Stage.WAIT_BUTTON
        val intent = Permissions.appDetailsIntent(pkg).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        )
        runCatching { ctx.startActivity(intent) }.onFailure { handler.post { next(ctx) }; return }
        handler.postDelayed(timeout, 7000)
    }

    private fun finish(ctx: Context) {
        handler.removeCallbacks(timeout)
        stage = Stage.IDLE
        current = null
        _progress.value = null
        _result.value = ForceStopResult(stopped, total)
        runCatching {
            ctx.startActivity(
                Intent(ctx, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        }
    }
}

class ForceStopService : AccessibilityService() {

    companion object {
        @Volatile var instance: ForceStopService? = null
            private set

        private val forceStopIds = listOf(
            "com.android.settings:id/force_stop_button",
            "com.android.settings:id/right_button",
        )
        private val forceStopTexts = listOf(
            "force stop", "force-stop", "остановить", "принудительно остановить",
            "принудительная остановка", "принуд. остановка", "закрыть принудительно", "stop",
        )
        // Dialog buttons are found by android:id/button1 first; texts are a fallback (e.g. Android TV)
        private val confirmTexts = listOf("ok", "ок", "да", "yes")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!ForceStopController.active) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg == packageName) return // never click inside our own UI

        when (ForceStopController.stage) {
            ForceStopController.Stage.WAIT_BUTTON -> {
                val btn = findForceStop(root) ?: return
                if (!btn.isEnabled) {
                    ForceStopController.onSkip(this) // already stopped
                } else if (click(btn)) {
                    ForceStopController.stage = ForceStopController.Stage.WAIT_CONFIRM
                }
            }
            ForceStopController.Stage.WAIT_CONFIRM -> {
                val ok = findConfirm(root) ?: return
                if (click(ok)) ForceStopController.onStopped(this)
            }
            else -> Unit
        }
    }

    private fun textOf(n: AccessibilityNodeInfo): String =
        (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase() ?: ""

    private fun findForceStop(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        for (id in forceStopIds) {
            root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull { textOf(it) in forceStopTexts || id.endsWith("force_stop_button") }
                ?.let { return it }
        }
        for (t in forceStopTexts) {
            root.findAccessibilityNodeInfosByText(t)?.firstOrNull { textOf(it) == t }?.let { return it }
        }
        return null
    }

    private fun findConfirm(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        root.findAccessibilityNodeInfosByViewId("android:id/button1")?.firstOrNull()?.let { return it }
        for (t in confirmTexts) {
            root.findAccessibilityNodeInfosByText(t)?.firstOrNull {
                textOf(it) == t && it.viewIdResourceName?.contains("force_stop") != true &&
                    it.viewIdResourceName?.endsWith("right_button") != true
            }?.let { return it }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        var depth = 0
        while (n != null && depth < 6) {
            if (n.isClickable && n.isEnabled) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
            depth++
        }
        return false
    }
}
