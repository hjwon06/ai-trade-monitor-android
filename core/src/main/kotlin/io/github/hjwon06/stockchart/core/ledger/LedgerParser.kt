package io.github.hjwon06.stockchart.core.ledger

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * docs/LEDGER.md 계약의 6파일 파서. StockSeries.parse 처럼 JsonElement 로 읽는다.
 * 키가 없거나 형이 틀리면 IllegalArgumentException — 메시지에 파일 · 칸 · 몇 번째를 적는다.
 */
object LedgerParser {
    fun parseBooks(json: String): Books {
        val f = "books.json"
        val root = root(json, f)
        return Books(
            asOf = root.str(f, "as_of", f),
            source = root.str(f, "source", f),
            targetWon = root.long(f, "target_won", f),
            initialCapital = root.long(f, "initial_capital", f),
            strategies = root.items(f, "strategies", f) { o, w ->
                StrategyBook(
                    name = o.str(f, "name", w),
                    label = o.str(f, "label", w),
                    startDate = o.str(f, "start_date", w),
                    startEquity = o.long(f, "start_equity", w),
                    equity = o.long(f, "equity", w),
                    returnPct = o.dbl(f, "return_pct", w),
                    mddPct = o.dbl(f, "mdd_pct", w),
                    days = o.long(f, "days", w).toInt(),
                )
            },
            equity = root.items(f, "equity", f) { o, w ->
                val values = o.obj(f, "values", w)
                EquityPoint(
                    date = o.str(f, "date", w),
                    values = values.keys.associateWith { values.long(f, it, "$w.values") },
                )
            },
        )
    }

    fun parseTrades(json: String): TradeLog {
        val f = "trades.json"
        val root = root(json, f)
        val names = root.obj(f, "names", f)
        return TradeLog(
            asOf = root.str(f, "as_of", f),
            names = names.keys.associateWith { names.str(f, it, "$f.names") },
            entries = root.items(f, "entries", f) { o, w ->
                Trade(
                    id = o.long(f, "id", w),
                    strategy = o.str(f, "strategy", w),
                    date = o.str(f, "date", w),
                    at = o.str(f, "at", w),
                    code = o.str(f, "code", w),
                    side = o.side(f, "side", w, upper = false),
                    qty = o.long(f, "qty", w),
                    price = o.long(f, "price", w),
                    amount = o.long(f, "amount", w),
                    fee = o.long(f, "fee", w),
                    tax = o.long(f, "tax", w),
                    source = o.strOrNull(f, "source", w),
                    sourceFilled = o.boolOrFalse(f, "source_filled", w),
                )
            },
        )
    }

    fun parseDecisions(json: String): DecisionLog {
        val f = "decisions.json"
        val root = root(json, f)
        return DecisionLog(
            asOf = root.str(f, "as_of", f),
            items = root.items(f, "items", f) { o, w ->
                Decision(
                    id = o.long(f, "id", w),
                    date = o.str(f, "date", w),
                    session = o.str(f, "session", w),
                    strategy = o.str(f, "strategy", w),
                    code = o.str(f, "code", w),
                    action = o.side(f, "action", w, upper = true),
                    confidence = o.dblOrNull(f, "confidence", w),
                    reasons = o.strings(f, "reasons", w),
                    evidence = o.items(f, "evidence", w) { e, ew ->
                        Evidence(e.str(f, "id", ew), e.str(f, "title", ew))
                    },
                )
            },
        )
    }

    fun parseHoldings(json: String): Holdings {
        val f = "holdings.json"
        val root = root(json, f)
        return Holdings(
            asOf = root.str(f, "as_of", f),
            book = root.str(f, "book", f),
            syncedAt = root.str(f, "synced_at", f),
            cash = root.long(f, "cash", f),
            items = root.items(f, "items", f) { o, w ->
                Holding(
                    code = o.str(f, "code", w),
                    name = o.str(f, "name", w),
                    qty = o.long(f, "qty", w),
                    avg = o.long(f, "avg", w),
                    price = o.long(f, "price", w),
                    pnlPct = o.dbl(f, "pnl_pct", w),
                    daysHeld = o.long(f, "days_held", w).toInt(),
                    stopPrice = o.long(f, "stop_price", w),
                    sellBy = o.str(f, "sell_by", w),
                    takeProfitDone = o.bool(f, "take_profit_done", w),
                    takeProfitPrice = o.long(f, "take_profit_price", w),
                )
            },
        )
    }

    fun parseToday(json: String): SessionDay {
        val f = "today.json"
        val root = root(json, f)
        return SessionDay(
            asOf = root.str(f, "as_of", f),
            date = root.str(f, "date", f),
            sessions = root.items(f, "sessions", f) { o, w ->
                val ai = o.obj(f, "ai", w)
                Session(
                    session = o.str(f, "session", w),
                    status = o.str(f, "status", w),
                    candidates = o.long(f, "candidates", w),
                    ai = ai.keys.associateWith { ai.long(f, it, "$w.ai") },
                    rulePassed = o.longOrNull(f, "rule_passed", w),
                    orders = o.items(f, "orders", w) { x, xw ->
                        Order(
                            strategy = x.str(f, "strategy", xw),
                            code = x.str(f, "code", xw),
                            name = x.str(f, "name", xw),
                            side = x.side(f, "side", xw, upper = false),
                            qty = x.long(f, "qty", xw),
                            status = x.str(f, "status", xw),
                            source = x.str(f, "source", xw),
                        )
                    },
                    rejections = o.items(f, "rejections", w) { x, xw ->
                        Rejection(x.str(f, "strategy", xw), x.str(f, "code", xw), x.str(f, "reason", xw))
                    },
                )
            },
        )
    }

    fun parseJournals(json: String): JournalLog {
        val f = "journals.json"
        val root = root(json, f)
        return JournalLog(
            asOf = root.str(f, "as_of", f),
            items = root.items(f, "items", f) { o, w ->
                Journal(
                    date = o.str(f, "date", w),
                    title = o.str(f, "title", w),
                    summary = o.strings(f, "summary", w),
                    lessons = o.strings(f, "lessons", w),
                    bodyMd = o.str(f, "body_md", w),
                )
            },
        )
    }

    fun parseRuleChanges(json: String): RuleChangeLog {
        val f = "rule_changes.json"
        val root = root(json, f)
        return RuleChanges.check(
            RuleChangeLog(
                asOf = root.str(f, "as_of", f),
                book = root.str(f, "book", f),
                source = root.str(f, "source", f),
                items = root.items(f, "items", f) { o, w ->
                    RuleChange(
                        date = o.str(f, "date", w),
                        session = o.str(f, "session", w),
                        kind = o.str(f, "kind", w),
                        title = o.str(f, "title", w),
                        detail = o.strings(f, "detail", w),
                        ref = o.str(f, "ref", w),
                    )
                },
            ),
        )
    }

    // --- 칸 읽기. file = 파일 이름, where = "entries[3]" 같은 위치 ---

    private fun fail(file: String, where: String, key: String, why: String): Nothing =
        throw IllegalArgumentException("$where.$key: $why") // where 는 늘 파일 이름으로 시작한다

    private fun root(json: String, file: String): JsonObject {
        val el = try {
            Json.parseToJsonElement(json)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("$file: JSON 이 아니다 (${e.message})", e)
        }
        return el as? JsonObject ?: throw IllegalArgumentException("$file: 최상위가 객체가 아니다")
    }

    private fun JsonObject.need(file: String, key: String, where: String): JsonElement =
        this[key] ?: fail(file, where, key, "칸이 없다")

    private fun JsonObject.str(file: String, key: String, where: String): String {
        val p = need(file, key, where) as? JsonPrimitive
        if (p == null || p is JsonNull || !p.isString) fail(file, where, key, "문자열이어야 한다")
        return p.content
    }

    private fun JsonObject.strOrNull(file: String, key: String, where: String): String? {
        val e = this[key] ?: return null
        if (e is JsonNull) return null
        return str(file, key, where)
    }

    private fun JsonObject.long(file: String, key: String, where: String): Long {
        val p = need(file, key, where) as? JsonPrimitive
        if (p == null || p is JsonNull || p.isString) fail(file, where, key, "정수여야 한다")
        return p.longOrNull ?: fail(file, where, key, "정수여야 한다: ${p.content}")
    }

    /** 칸이 없거나 null 이면 null. 계약상 null 을 허용하는 칸(rule_passed)에만 쓴다. */
    private fun JsonObject.longOrNull(file: String, key: String, where: String): Long? {
        val e = this[key] ?: return null
        if (e is JsonNull) return null
        return long(file, key, where)
    }

    private fun JsonObject.dbl(file: String, key: String, where: String): Double {
        val p = need(file, key, where) as? JsonPrimitive
        if (p == null || p is JsonNull || p.isString) fail(file, where, key, "숫자여야 한다")
        return p.doubleOrNull ?: fail(file, where, key, "숫자여야 한다: ${p.content}")
    }

    /** 칸이 없거나 null 이면 null. 계약상 null 을 허용하는 칸(확신도)에만 쓴다. */
    private fun JsonObject.dblOrNull(file: String, key: String, where: String): Double? {
        if (this[key] is JsonNull) return null
        return dbl(file, key, where)
    }

    private fun JsonObject.bool(file: String, key: String, where: String): Boolean {
        val p = need(file, key, where) as? JsonPrimitive
        if (p == null || p is JsonNull || p.isString) fail(file, where, key, "참거짓이어야 한다")
        return when (p.content) {
            "true" -> true
            "false" -> false
            else -> fail(file, where, key, "참거짓이어야 한다: ${p.content}")
        }
    }

    /** `source_filled` 는 옛 매도 행에만 있다. 없으면 false. */
    private fun JsonObject.boolOrFalse(file: String, key: String, where: String): Boolean {
        val e = this[key] ?: return false
        if (e is JsonNull) return false
        return bool(file, key, where)
    }

    private fun JsonObject.obj(file: String, key: String, where: String): JsonObject =
        need(file, key, where) as? JsonObject ?: fail(file, where, key, "객체여야 한다")

    private fun JsonObject.array(file: String, key: String, where: String): JsonArray =
        need(file, key, where) as? JsonArray ?: fail(file, where, key, "배열이어야 한다")

    private fun <T> JsonObject.items(
        file: String,
        key: String,
        where: String,
        read: (JsonObject, String) -> T,
    ): List<T> = array(file, key, where).mapIndexed { i, el ->
        val w = "$where.$key[$i]"
        read(el as? JsonObject ?: throw IllegalArgumentException("$w: 객체여야 한다"), w)
    }

    private fun JsonObject.strings(file: String, key: String, where: String): List<String> =
        array(file, key, where).mapIndexed { i, el ->
            val p = el as? JsonPrimitive
            if (p == null || p is JsonNull || !p.isString) {
                throw IllegalArgumentException("$where.$key[$i]: 문자열이어야 한다")
            }
            p.content
        }

    private fun JsonObject.side(file: String, key: String, where: String, upper: Boolean): Side {
        val s = str(file, key, where)
        val want = if (upper) listOf("BUY", "SELL") else listOf("buy", "sell")
        return when (s) {
            want[0] -> Side.BUY
            want[1] -> Side.SELL
            else -> fail(file, where, key, "${want[0]} 또는 ${want[1]} 여야 한다: $s")
        }
    }
}
