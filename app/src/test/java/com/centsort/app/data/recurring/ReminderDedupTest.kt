package com.centsort.app.data.recurring

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderDedupTest {

    @Test
    fun `key combines payment id and next run day`() {
        assertEquals("p1:20000", ReminderDedup.key("p1", 20000L))
    }

    @Test
    fun `filterNew returns only candidates without notification`() {
        val candidates = listOf("a" to 100L, "b" to 200L, "c" to 300L)
        val notified = setOf(ReminderDedup.key("b", 200L))
        assertEquals(listOf("a" to 100L, "c" to 300L), ReminderDedup.filterNew(candidates, notified))
    }

    @Test
    fun `same payment with shifted next run is a new candidate`() {
        val old = ReminderDedup.key("p1", 100L)
        val candidates = listOf("p1" to 200L)
        // Старый ключ не блокирует напоминание для нового периода
        assertEquals(candidates, ReminderDedup.filterNew(candidates, setOf(old)))
    }

    @Test
    fun `prune keeps only valid keys`() {
        val notified = setOf("a:1", "b:2", "c:3")
        val valid = setOf("a:1", "c:3")
        assertEquals(setOf("a:1", "c:3"), ReminderDedup.prune(notified, valid))
    }
}
