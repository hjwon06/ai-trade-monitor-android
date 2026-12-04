package io.github.hjwon06.stockchart.core.ledger

/**
 * 회차 흐름 후보 → AI 사자 → 규칙 통과 → 매수. [rulePassed] 는 서버가 안 준 회차에서 null.
 * [bought] = AI 장부의 체결(filled) 매수 주문 수.
 */
data class SessionFlow(
    val session: String,
    val status: String,
    val candidates: Long,
    val aiBuy: Long,
    val rulePassed: Long?,
    val bought: Long,
    val orders: List<Order>,
)

/** 일지 오늘 줄에 필요한 것: 판 날짜와 회차별 흐름. 값은 today.json 그대로. */
data class TodayBoard(
    val sessionDate: String,
    val sessions: List<SessionFlow>,
) {
    companion object {
        const val MAIN_BOOK = "ai"

        fun build(day: SessionDay): TodayBoard =
            TodayBoard(sessionDate = day.date, sessions = day.sessions.map(::flow))

        private fun flow(s: Session) = SessionFlow(
            session = s.session,
            status = s.status,
            candidates = s.candidates,
            aiBuy = s.ai["BUY"] ?: 0L,
            rulePassed = s.rulePassed,
            bought = s.orders.count { it.strategy == MAIN_BOOK && it.side == Side.BUY && it.status == "filled" }.toLong(),
            orders = s.orders,
        )
    }
}
