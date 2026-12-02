package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.ExtraKeyButton

/**
 * 단일 단축키 목록의 순서 변경·편집·삭제를 순수 함수로 처리하고 orderIndex를 0부터 정규화한다.
 */
object ExtraKeyListEditor {

    fun moveUp(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        moveByDelta(items, id, delta = -1)

    fun moveDown(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        moveByDelta(items, id, delta = 1)

    fun move(items: List<ExtraKeyButton>, fromIndex: Int, toIndex: Int): List<ExtraKeyButton> {
        val ordered = items.sortedBy { it.orderIndex }.toMutableList()
        if (fromIndex !in ordered.indices || toIndex !in ordered.indices || fromIndex == toIndex) {
            return items
        }
        val removed = ordered.removeAt(fromIndex)
        ordered.add(toIndex, removed)
        return normalize(ordered)
    }

    fun upsert(items: List<ExtraKeyButton>, button: ExtraKeyButton): List<ExtraKeyButton> {
        val sorted = items.sortedBy { it.orderIndex }
        val existingIndex = sorted.indexOfFirst { it.id == button.id }
        val updated = if (existingIndex >= 0) {
            sorted.mapIndexed { idx, item ->
                if (idx == existingIndex) button else item
            }
        } else {
            sorted + button
        }
        return normalize(updated)
    }

    fun remove(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        normalize(items.sortedBy { it.orderIndex }.filterNot { it.id == id })

    private fun moveByDelta(items: List<ExtraKeyButton>, id: String, delta: Int): List<ExtraKeyButton> {
        val ordered = items.sortedBy { it.orderIndex }
        val index = ordered.indexOfFirst { it.id == id }
        if (index < 0) return items
        return move(ordered, index, index + delta)
    }

    private fun normalize(items: List<ExtraKeyButton>): List<ExtraKeyButton> =
        items.mapIndexed { idx, btn -> btn.copy(orderIndex = idx) }
}
