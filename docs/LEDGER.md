# 장부 묶음 — 자동매수 모의 장부를 앱으로 (계약)

앱 `app/src/main/assets/ledger/` 의 JSON 은 자동매수(auto-trader)의 **모의투자 장부**를 내보낸 것이다.
돈은 모의 돈이고 시장 가격은 실제다(한국투자증권 KIS 모의투자). 모든 파일의 `as_of` 는 같은 순간이다.

넣는 것: 장부 행(매수 · 매도) · AI 판단(BUY/SELL 의 이유 · 확신도 · 근거 제목) · 보유 · 마지막 거래일 회차 · 매매일지 · 장부별 자산.
빼는 것: 계좌번호 · API 키 · AI 원문 출력과 입력 묶음 · LLM 호출 기록. 내보낼 때 계좌번호가 결과 어디에도 없는지 기계로 확인한다.

## 장부(strategy) 6개

| name | label | 뜻 |
|---|---|---|
| ai | AI | AI 가 하루 두 번(08:40 · 12:30) 사고팔 종목을 정한다. 실제 모의계좌 주문이 이 장부다 |
| team | 팀 | AI 판단 + 반대 담당 검토를 나란히 비교하는 장부(가상) |
| rules | 규칙 | 같은 판단에 매수 규칙(시장 필터 · 추격 금지)을 건 장부(가상) |
| ma_rule | 이동평균 | 5일선이 20일선을 넘으면 사는 규칙 장부(가상) |
| trend | 추세 | 월 1회 10개월 평균 위면 ETF 보유(가상) |
| kodex200 | KODEX200 | 기준. 첫날 사서 계속 보유 |

## 파일

### books.json — 장부별 자산
`{as_of, source, target_won, initial_capital, strategies[], equity[]}`
- `strategies[]`: `{name, label, start_date, start_equity, equity, return_pct, mdd_pct, days}` — 수익률은 **각자 시작일부터**
- `equity[]`: `{date, values: {장부: 자산(원)}}` — 그날 장부가 없으면 키가 없다
- `target_won`: 한 달 마진 목표(1,000,000)

### trades.json — 장부 행
`{as_of, source, names: {종목코드: 이름}, entries[]}` — `entries` 는 id 순(= 일어난 순서)
- `{id, strategy, date(yyyy-MM-dd), at(ISO 시각), code, side(buy|sell), qty, price, amount, fee, tax, source, source_filled?}`
- `amount` = 체결 금액, `fee` = 수수료, `tax` = 세금(매도만)
- `source`: `decision`(판단) · `take_profit`(절반 익절) · `stop_loss`(손절) · `max_hold`(보유 기한) · `watch_stop`(감시 손절) · `breakeven`(본전 손절) · `forced`(이동평균 강제 매도) · null(매수 옛 행)
- `source_filled: true` = 옛 매도 행이라 원본 칸이 비어 있어, 서버 HUD 와 같은 규칙으로 채운 값

### decisions.json — 판단
`{as_of, items[]}` — BUY · SELL 만(HOLD 는 뺐다)
- `{id, date, session(am|pm), strategy, code, action(BUY|SELL), confidence(0~1 또는 null), reasons[], evidence[{id, title}]}`
- 근거 `id` 모양: `종목:news:…` 기사 · `종목:flow:yyyyMMdd` 수급 · `종목:price:yyyyMMdd` 일봉 · `market:…` 시장 기사

### holdings.json — 지금 보유(AI 장부 = 모의계좌)
`{as_of, book:"ai", synced_at, cash, items[]}`
- `{code, name, qty, avg, price, pnl_pct, days_held, stop_price, sell_by, take_profit_done, take_profit_price}`
- `stop_price` 손절가(평단 −3%, 절반 익절 뒤엔 평단), `take_profit_price` 절반 익절가(+5%), `sell_by` 보유 기한

### today.json — 마지막으로 끝난 거래일의 회차
`{as_of, date, sessions[]}` — `{session, status, candidates, ai: {BUY: n, HOLD: n, SELL: n}, rule_passed(없으면 null), orders[], rejections[]}`
- `orders[]`: `{strategy, code, name, side, qty, status, source}` — 강제 매도 주문은 `strategy` 에 사유 이름이 들어간다
- `rejections[]`: `{strategy, code, reason}` — 사유는 서버 원문(예: `10 held, limit 10`)

### journals.json — AI 매매일지
`{as_of, items[]}` 최신순 — `{date, title, summary[], lessons[], body_md}`. 본문은 `## 제목` · `- 항목` · `  - 하위 항목` · `|` 표 · 문단을 쓴다(MdBlocks)

### rule_changes.json — AI 장부 규칙이 바뀐 날
`{as_of, book, source, items[]}` 오래된 순 — `{date, session(am|pm), kind(start|change), title, detail[], ref}`. `date` 는 그 규칙이 처음 적용된 거래일(머지 시각 다음의 첫 회차), `ref` 는 auto-trader 머지 커밋. 서버 장부에서 내보낸 것이 아니라 auto-trader git 이력을 루미가 읽어 적은 것이다(2026-12-04, 회차 시각 오전 08:40 · 오후 12:30 기준). 11-27 이후 AI 장부 매도에 source `decision` 이 0건인 것으로 'AI 판단으로는 안 팖'을 장부에서 확인했다

### candles/{code}.json — 차트용 일봉
`{code, name, source, fetched_at, fields, D[], W[], M[]}` — 장부에 나온 종목 전부, 2026-07-01 ~ 마지막 거래일. `D` 한 줄 = `[yyyyMMdd, 시, 고, 저, 종, 거래량]`, W · M 은 비어 있다

## 계산 규칙 (서버 HUD 와 같게 — 시험 정답지 core/src/test/resources/ledger/expected.json)

**거래 묶음(Episode)** — 장부별 · 종목별로 id 순으로 훑는다. 0주일 때 매수가 묶음을 열고, 매도로 0주가 되면 닫는다.
- 손익 = 매도액 합 − 매수액 합 − 비용(그 묶음 모든 행의 수수료 + 세금)
- 수익률 = 손익 ÷ 매수액 합 × 100, 소수 둘째 자리
- 이김 = 손익 > 0
- 청산 = 마지막 매도 행 `source` 가 take_profit · stop_loss · max_hold · watch_stop · breakeven 이면 그것, `forced` 면 forced, 그 밖은 decision
- **강제 청산** = source 가 take_profit · stop_loss · max_hold · watch_stop · breakeven · forced 인 매도. 규칙이 판 것이라 AI 판단이 없다
- 기준값(12-04 06:43): AI 닫힌 묶음 152 · 이김 58 · 실현 손익 −2,608,682원 · 열린 8

**한 달 마진(판 것만)** — 장부별 · 종목별 FIFO.
- 매수 1건 = 묶음 1개, 원가 = 금액 + 수수료
- 매도 1건의 주당 받은 몫 = (금액 − 수수료 − 세금) ÷ 주수. 오래된 묶음부터 채운다
- 묶음이 다 팔린 매도일의 달이 그 묶음이 닫힌 달. 덜 팔린 묶음은 어디에도 안 넣는다
- 달 목록 = 그 장부 시작일(books.json `strategies[].start_date`)의 달부터 as_of 의 달까지 빠짐없이. 거래 없는 달은 0 — 서버는 자산 기록이 있는 달을 다 낸다(예: 규칙 10 · 11월 0원 · 이동평균 12월 0원)
- 달마다: trades = 닫힌 묶음 수(원가 > 0), margin_won = Σ(받은 몫 − 원가) 반올림, traded_won = Σ원가 반올림, avg_trade_pct = 묶음 수익률 평균(소수 둘째)
- 반올림은 짝수 쪽(서버 파이썬 round 와 같음, Kotlin `kotlin.math.round`)
- 기준값(12-04 06:43): AI 12월 +150,853원(10번)

**판단 찾기** — 행 하나의 판단 = 같은 장부 · 종목 · 날짜 · (매수 → BUY, 매도 → SELL) 중 id 가 가장 큰 것. 강제 청산 매도(위 정의 6가지)는 그날 SELL 판단이 있어도 null — 서버 HUD 도 판단 매도일 때만 이유를 붙인다.

이 규칙은 내보낸 묶음만으로 서버 값과 전부 같게 나오는 것을 파이썬으로 먼저 확인했다(월 마진 전 장부 · 전 달, AI 닫힌 152건 한 건씩, 차이 0).
