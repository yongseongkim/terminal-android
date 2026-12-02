package com.personal.terminal.domain.input

import com.personal.terminal.domain.model.BarMode
import com.personal.terminal.domain.model.ExtraKeyButton

/**
 * 확장 키 목록의 순서 변경·편집·삭제를 각 BarMode 내부에서 순수 함수로 처리하고 orderIndex를 정규화한다.
 */
object ExtraKeyListEditor {

    fun moveUp(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        move(items, id, delta = -1)

    fun moveDown(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        move(items, id, delta = 1)

    fun upsert(items: List<ExtraKeyButton>, button: ExtraKeyButton): List<ExtraKeyButton> {
        val existing = items.firstOrNull { it.id == button.id }
        val updated = when {
            existing == null -> items + button.copy(orderIndex = Int.MAX_VALUE)
            existing.barMode == button.barMode -> items.map {
                if (it.id == button.id) button.copy(orderIndex = existing.orderIndex) else it
            }
            else -> items.filterNot { it.id == button.id } + button.copy(orderIndex = Int.MAX_VALUE)
        }
        return normalizeAll(updated)
    }

    fun remove(items: List<ExtraKeyButton>, id: String): List<ExtraKeyButton> =
        normalizeAll(items.filterNot { it.id == id })

    private fun move(items: List<ExtraKeyButton>, id: String, delta: Int): List<ExtraKeyButton> {
        val target = items.firstOrNull { it.id == id } ?: return items
        val sameMode = items
            .filter { it.barMode == target.barMode }
            .sortedBy { it.orderIndex }
            .toMutableList()

        val index = sameMode.indexOfFirst { it.id == id }
        val newIndex = index + delta
        if (index < 0 || newIndex !in sameMode.indices) return items

        val removed = sameMode.removeAt(index)
        sameMode.add(newIndex, removed)

        val reindexedSameMode = sameMode.mapIndexed { idx, btn -> btn.copy(orderIndex = idx) }
        val otherModes = items.filterNot { it.barMode == target.barMode }
        return normalizeAll(otherModes + reindexedSameMode)
    }

    private fun normalizeAll(items: List<ExtraKeyButton>): List<ExtraKeyButton> =
        BarMode.entries.flatMap { mode ->
            items
                .filter { it.barMode == mode }
                .sortedBy { it.orderIndex }
                .mapIndexed { idx, btn -> btn.copy(orderIndex = idx) }
        }
}
