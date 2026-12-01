package ru.mojashkola.watch.collect

import android.view.accessibility.AccessibilityNodeInfo

/** Обходит дерево вьюх и собирает весь видимый текст: text + contentDescription. */
object TextHarvester {

    private const val MAX_NODES = 1200

    fun collect(root: AccessibilityNodeInfo?): String {
        if (root == null) return ""

        val out = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++

            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { append(out, it) }
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { append(out, it) }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return out.toString()
    }

    private fun append(sb: StringBuilder, value: String) {
        if (sb.isEmpty() || sb.last() != '\n') sb.append('\n')
        sb.append(value)
    }
}
