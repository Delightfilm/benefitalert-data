package com.delight.benefitalert.model

import java.time.LocalDate

/** 어떤 마감 알림을 보낼지 정합니다. 화면이나 기기 기능과 무관한 계산만 합니다. */
object Alerts {

    /** 마감 며칠 전에 알릴지. 큰 수부터. */
    private val STAGES = listOf(7, 3, 1, 0)

    data class DeadlineAlert(val program: Program, val daysLeft: Int, val key: String)

    /**
     * 지금 보내야 할 마감 알림.
     *
     * 하루 한 번 하는 확인이 며칠 건너뛰어질 수도 있으므로 "정확히 3일 전"이 아니라
     * "3일 전 단계에 들어섰는데 아직 그 단계 알림을 안 보냈으면" 보냅니다.
     * 예: 3일 전 확인을 놓치고 2일 전에 확인하면 그때 "2일 남음"으로 알립니다.
     *
     * @param sent 이미 보낸 알림의 [DeadlineAlert.key] 들
     */
    fun deadlineAlerts(bookmarked: List<Program>, today: LocalDate, sent: Set<String>): List<DeadlineAlert> =
        bookmarked.mapNotNull { p ->
            val days = Deadlines.daysLeft(p.deadline, today)?.toInt() ?: return@mapNotNull null
            if (days < 0) return@mapNotNull null
            // 지금 들어서 있는 단계 = 남은 날 이상인 단계 가운데 가장 작은 것.
            val stage = STAGES.lastOrNull { it >= days } ?: return@mapNotNull null
            val key = "${p.id}|$stage"
            if (key in sent) null else DeadlineAlert(p, days, key)
        }

    /** 찜에서 빠진 사업의 기록을 지워 저장소가 끝없이 커지지 않게 합니다. */
    fun pruneSent(sent: Set<String>, bookmarks: Set<String>): Set<String> =
        sent.filterTo(HashSet()) { it.substringBeforeLast('|') in bookmarks }

    fun deadlineMessage(daysLeft: Int): String = when (daysLeft) {
        0 -> "오늘이 신청 마감일입니다."
        1 -> "신청 마감이 내일입니다."
        else -> "신청 마감까지 ${daysLeft}일 남았습니다."
    }
}
