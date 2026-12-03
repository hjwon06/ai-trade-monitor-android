package io.github.hjwon06.stockchart.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

data class StockSeries(
    val code: String,
    val name: String,
    val source: String,
    val candles: Map<Period, List<Candle>>,
) {
    companion object {
        /**
         * docs/DATA.md 형식: `{"code","name","source",...,"D","W","M"}`.
         * 봉은 `[날짜, 시가, 고가, 저가, 종가, 거래량]`, 오래된 것부터.
         * 주기 키가 없으면 그 주기는 빈 목록이다.
         */
        fun parse(json: String): StockSeries {
            val root = Json.parseToJsonElement(json).jsonObject
            val candles = Period.entries.associateWith { period ->
                (root[period.name] as? JsonArray)?.map { row -> parseCandle(row.jsonArray) } ?: emptyList()
            }
            return StockSeries(
                code = root.getValue("code").jsonPrimitive.content,
                name = root.getValue("name").jsonPrimitive.content,
                source = root.getValue("source").jsonPrimitive.content,
                candles = candles,
            )
        }

        private fun parseCandle(row: JsonArray): Candle {
            require(row.size == 6) { "봉 한 줄은 6칸이어야 한다: ${row.size}칸" }
            return Candle(
                date = row[0].jsonPrimitive.content,
                open = row[1].jsonPrimitive.long,
                high = row[2].jsonPrimitive.long,
                low = row[3].jsonPrimitive.long,
                close = row[4].jsonPrimitive.long,
                volume = row[5].jsonPrimitive.long,
            )
        }
    }
}
