package com.ranjit.voiceagent

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo as N

class AgentService : AccessibilityService() {
    companion object { var inst: AgentService? = null }
    private val nodes = ArrayList<N>()

    override fun onServiceConnected() { inst = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { inst = null; return super.onUnbind(i) }

    // Numbered list of what is on screen: index|type|text
    fun dump(): String {
        nodes.clear()
        val sb = StringBuilder()
        fun walk(n: N?) {
            if (n == null) return
            val t = (n.text ?: n.contentDescription)?.toString()?.take(60) ?: ""
            if (n.isVisibleToUser && (n.isClickable || n.isEditable || n.isScrollable || t.isNotBlank())) {
                val type = if (n.isEditable) "input" else if (n.isClickable) "button" else if (n.isScrollable) "scroll" else "text"
                sb.append("${nodes.size}|$type|$t\n"); nodes.add(n)
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(rootInActiveWindow)
        return sb.toString()
    }

    fun click(i: Int) { var n = nodes.getOrNull(i); while (n != null && !n.isClickable) n = n.parent; n?.performAction(N.ACTION_CLICK) }
    fun type(i: Int, s: String) {
        val n = nodes.getOrNull(i) ?: return
        n.performAction(N.ACTION_FOCUS)
        val b = Bundle(); b.putCharSequence(N.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, s)
        n.performAction(N.ACTION_SET_TEXT, b)
    }
    fun scroll() { nodes.firstOrNull { it.isScrollable }?.performAction(N.ACTION_SCROLL_FORWARD) }
    fun open(name: String): Boolean {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = packageManager.queryIntentActivities(q, 0).firstOrNull {
            it.loadLabel(packageManager).toString().contains(name, true)
        } ?: return false
        startActivity(packageManager.getLaunchIntentForPackage(app.activityInfo.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}
