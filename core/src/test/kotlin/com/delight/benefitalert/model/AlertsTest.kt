package com.delight.benefitalert.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AlertsTest {

    private val today = LocalDate.of(2026, 12, 14)

    private fun program(id: String, daysLeft: Long?) = Program(
        id = id, title = id, summary = "", category = "", supportType = "", org = "",
        sido = null, sigungu = null, minAge = null, maxAge = null, tags = emptyList(),
        target = "", criteria = "", content = "", howToApply = "", periodText = "",
        deadline = daysLeft?.let { today.plusDays(it) }, contact = "", url = "",
    )

    private fun keys(daysLeft: Long?, sent: Set<String> = emptySet()) =
        Alerts.deadlineAlerts(listOf(program("a", daysLeft)), today, sent).map { it.key to it.daysLeft }

    @Test
    fun `단계에 들어서면 그 단계 알림을 보낸다`() {
        assertEquals(listOf("a|7" to 7), keys(7))
        assertEquals(listOf("a|3" to 3), keys(3))
        assertEquals(listOf("a|1" to 1), keys(1))
        assertEquals(listOf("a|0" to 0), keys(0))
    }

    @Test
    fun `확인을 건너뛰었어도 단계 안에 있으면 실제 남은 날로 알린다`() {
        assertEquals(listOf("a|7" to 5), keys(5))
        assertEquals(listOf("a|3" to 2), keys(2))
    }

    @Test
    fun `같은 단계 알림은 한 번만 보낸다`() {
        assertTrue(keys(5, sent = setOf("a|7")).isEmpty())
        // 다음 단계로 넘어가면 다시 보낸다.
        assertEquals(listOf("a|3" to 3), keys(3, sent = setOf("a|7")))
    }

    @Test
    fun `마감이 멀거나 지났거나 없으면 알리지 않는다`() {
        assertTrue(keys(8).isEmpty())
        assertTrue(keys(-1).isEmpty())
        assertTrue(keys(null).isEmpty())
    }

    @Test
    fun `찜에서 빠진 사업의 기록은 지운다`() {
        assertEquals(setOf("a|7", "a|3"), Alerts.pruneSent(setOf("a|7", "a|3", "b|1"), setOf("a")))
    }

    @Test
    fun `알림 문구`() {
        assertEquals("오늘이 신청 마감일입니다.", Alerts.deadlineMessage(0))
        assertEquals("신청 마감이 내일입니다.", Alerts.deadlineMessage(1))
        assertEquals("신청 마감까지 5일 남았습니다.", Alerts.deadlineMessage(5))
    }
}
