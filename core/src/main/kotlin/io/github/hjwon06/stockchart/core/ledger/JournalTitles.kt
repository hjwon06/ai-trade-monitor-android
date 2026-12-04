package io.github.hjwon06.stockchart.core.ledger

/** 일지 제목의 날짜 앞머리('2026-12-03 매매일지: ' · '11/30 매매일지: ')를 떼어 목록용 짧은 제목을 만든다. */
object JournalTitles {
    private val prefix = Regex("""^(\d{4}-\d{2}-\d{2}|\d{1,2}/\d{1,2}) 매매일지: """)

    /** 앞머리가 없으면 그대로, 있으면 뗀 나머지. 하루치 화면 제목은 원문을 쓰므로 여기를 거치지 않는다. */
    fun short(title: String): String = title.replace(prefix, "")
}
