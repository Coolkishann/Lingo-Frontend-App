package com.lingofloat.app.service

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveInputResult(
    val text: String,
    val canReplace: Boolean,
    val isProtected: Boolean = false
)

class LingoAccessibilityService : AccessibilityService() {

    private var lastFocusedNode: AccessibilityNodeInfo? = null
    private var activeTargetNode: AccessibilityNodeInfo? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        updateInputActiveState()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
            val source = event.source
            if (source != null) {
                val pkg = source.packageName?.toString()
                if (pkg != packageName && !source.isPassword && source.isEditable) {
                    lastFocusedNode = source
                }
            }
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> updateInputActiveState()
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        _isInputActive.value = false
        lastFocusedNode = null
        activeTargetNode = null
        super.onDestroy()
    }

    private fun updateInputActiveState() {
        val currentWindows = runCatching { windows }.getOrNull().orEmpty()
        val imeOpen = currentWindows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }

        val activeAppPackage = currentWindows
            .firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && (it.isActive || it.isFocused)
            }
            ?.root
            ?.packageName
            ?.toString()
            ?: rootInActiveWindow?.packageName?.toString()

        if (activeAppPackage == packageName) {
            _isInputActive.value = false
            return
        }

        val focusedNode = findFocusedEditableNode()
        val isPassword = focusedNode?.isPassword == true

        _isInputActive.value = imeOpen && !isPassword
    }

    /**
     * Reads text from the currently focused editable field ONLY when explicitly requested.
     * Password fields are always rejected.
     */
    fun readActiveInputText(): ActiveInputResult {
        val node = findFocusedEditableNode()
            ?: return ActiveInputResult(text = "", canReplace = false, isProtected = false)

        if (node.isPassword) {
            activeTargetNode = null
            return ActiveInputResult(text = "", canReplace = false, isProtected = true)
        }

        activeTargetNode = node

        val text = if (node.isShowingHintText) {
            ""
        } else {
            node.text?.toString().orEmpty()
        }

        return ActiveInputResult(
            text = text,
            canReplace = node.isEditable,
            isProtected = false
        )
    }

    /**
     * Replaces text in the previously captured or currently focused editable field.
     * Returns false if direct replacement is not supported by the target app.
     */
    fun replaceActiveInputText(newText: String): Boolean {
        val candidate = activeTargetNode?.takeIf { it.refresh() } ?: findFocusedEditableNode()
        if (candidate == null || candidate.isPassword || !candidate.isEditable) {
            return false
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        return candidate.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFocusedEditableNode(): AccessibilityNodeInfo? {
        rootInActiveWindow?.let { root ->
            if (root.packageName?.toString() != packageName) {
                findEditableInTree(root)?.let { return it }
            }
        }

        for (window in windows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() == packageName) continue
            findEditableInTree(root)?.let { return it }
        }

        return lastFocusedNode?.takeIf {
            it.refresh() && it.packageName?.toString() != packageName && it.isEditable
        }
    }

    private fun findEditableInTree(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
            if (focused.isEditable || focused.isPassword) {
                return focused
            }
        }

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if ((current.isEditable || current.isPassword) && current.isFocused) {
                return current
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    companion object {
        @Volatile
        var instance: LingoAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _isInputActive = MutableStateFlow(false)
        val isInputActive: StateFlow<Boolean> = _isInputActive.asStateFlow()
    }
}
