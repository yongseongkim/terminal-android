package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.ExtraKeyButton

/**
 * 단일 단축키 목록의 순서 변경·편집·삭제를 순수 함수로 처리하고 orderIndex를 0부터 정규화한다.
 */
object ExtraKeyListEditor {

    fun moveUp(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        move(items, id, delta = -1)

    fun moveDown(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        move(items, id, delta = 1)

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

    private fun move(items: List<ExtraKeyButton>, id: String, delta: Int): List<ExtraKeyButton> {
        val ordered = items.sortedBy { it.orderIndex }.toMutableList()
        val index = ordered.indexOfFirst { it.id == id }
        val newIndex = index + delta
        if (index < 0 || newIndex !in ordered.indices) return items

        val removed = ordered.removeAt(index)
        ordered.add(newIndex, removed)
        return normalize(ordered)
    }

    private fun normalize(items: List<ExtraKeyButton>): List<ExtraKeyButton> =
        items.mapIndexed { idx, btn -> btn.copy(orderIndex = idx) }
}
