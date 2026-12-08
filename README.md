# AI 매매 관제 — 안드로이드

AI 가 한국투자증권 모의투자 계좌로 한 매매를 폰에서 감시하는 안드로이드 앱. 차트 라이브러리 없이 Canvas 로 그린 캔들 차트 위에 AI 가 사고판 자리와 이유를 겹쳐 보여 준다.

<img src="docs/demo.gif" width="300" alt="앱 시연">

GitHub Actions 에뮬레이터 녹화라 움직임이 끊겨 보인다.

<img src="docs/screens/account.png" width="200" alt="계좌 탭"> <img src="docs/screens/account-rule.png" width="200" alt="규칙 바뀐 날 설명"> <img src="docs/screens/stocks.png" width="200" alt="종목 탭"> <img src="docs/screens/chart-why.png" width="200" alt="차트와 왜 샀나 판">

- `account.png` — 계좌 탭. 평가금액, AI 계좌와 시장(KODEX200) 선
- `account-rule.png` — 규칙이 바뀐 날 눈금을 눌러 연 설명
- `stocks.png` — 종목 탭. 보유 카드와 끝난 종목
- `chart-why.png` — 아래 '최근 매매' 손잡이 줄을 밀어 올려 연 '왜 샀나' 판(이전 · 다음으로 한 건씩 넘김)

## 무엇을 보나

- 계좌: 평가금액, 시작일 대비 수익률, 시장(KODEX200) 선과 AI 계좌 선을 한 그래프에 겹쳐 그린다. 그래프의 규칙 바뀐 날 눈금을 누르면 바뀐 규칙과, 그 규칙으로 지낸 기간의 결과(AI · 시장 수익률)가 나온다.
- 종목: 보유 카드(손절가 ~ 익절가 눈금)와 끝난 종목. 누르면 그 종목 차트가 열린다.
- 차트: 일봉, 5일선 · 20일선, 십자선, 재생. 맨 아래 '최근 매매 · 12-01 매수 · 3주' 손잡이 줄을 위로 밀면(눌러도 된다) 가장 최근 AI 매매로 '왜 샀나' 판이 열리고 그 봉이 가운데로 온다 — 확신도, 이유, 근거 뉴스 제목, 그 매매의 결과. 판 안 이전 · 다음으로 한 건씩 넘기고, 판 머리를 아래로 밀면 닫힌다. 작은 화면에서 표식이 많은 종목(많게는 17개)도 들어가자마자 최근 매매부터 보게 하려고 붙였다. 차트 위 AI 표식을 눌러도 그 매매로 열린다.
- 일지: AI 매매일지 목록과 하루치 화면. 오늘 줄에는 회차 흐름(후보 → AI 사자 → 규칙 통과 → 매수), 규칙이 바뀐 날에는 '규칙 변경' 칸이 붙는다.

## 데이터 — 결과를 숨기지 않는다

- 기간: 2026-10-01 ~ 12-03, 44거래일.
- AI 계좌 -22.51%. 같은 기간 KODEX200 -15.97%.
- 11-27 에 규칙 다섯 가지를 바꿨다(손절 -15% → -3%, 확신도 하한 0.3 → 0.4, 시장 필터, 반대 담당 AI 거부권, AI 판단으로는 안 팖). 바꾼 뒤 5거래일은 AI +5.52%, 시장 +13.29%.
- 돈은 모의, 가격은 실제다. 계좌번호 · 키 · AI 지시문은 뺐다. 장부 형식은 [docs/LEDGER.md](docs/LEDGER.md).
- 일봉 시세 파일은 거래소 시세 재배포 제한 때문에 이 저장소에 없다. 그래서 이 저장소를 받아 돌리면 장부의 매매 날짜 · 가격을 지나가도록 만든 '가짜 일봉'으로 차트를 그리고, 화면에 가짜라고 늘 적는다(`SampleCandles`). 가짜 값도 한국거래소 호가 단위(가격대에 따라 1 · 5 · 10 · 50 · 100 · 500 · 1,000원)에 맞춘다(`KrxTick`). 위 녹화 · 캡처는 진짜 일봉이다. 자세한 것은 [docs/DATA.md](docs/DATA.md).

## 숫자를 어떻게 믿나

- 계산은 안드로이드와 무관한 `core` 모듈(순수 Kotlin)에 있고 JUnit5 로 시험한다.
- 서버(파이썬) 장부 엔진이 낸 정답지 `core/src/test/resources/ledger/expected.json` 과 대조한다. 거래 묶음, 월별 판 것 손익, 종목 요약, 왜 샀나 카드, 계좌 탭 숫자가 이 정답지를 쓴다.
- 일부러 버그를 넣어 시험이 잡는지 보는 변이 시험을 했다: 3a 7/8 · 3b 9/12 · 3c 14/15 · 규칙 기간 9/10. 놓친 것 가운데 넷은 시험을 더한 뒤 다시 넣어 잡히는 것을 확인했다.

## 차트를 어떻게 그렸나

- `ChartView` 하나(View 상속)가 Canvas 에 직접 그린다. 차트 라이브러리는 쓰지 않았다.
- 보이는 봉만 계산하고 그린다. 보이는 구간은 숫자 둘(첫 봉 번호, 봉 수)로만 들고 있다.
- `onDraw` 안에서는 객체를 만들지 않는다. Paint · Path · 가격 범위 · 배열 · 글자 버퍼는 미리 두고 숫자만 오간다.
- 손가락: 끌기, 튕기기, 두 손가락 확대, 길게 눌러 십자선, 짧게 눌러 AI 표식 선택. 손잡이 · 이전 · 다음으로 매매를 고를 때는 지금 보는 봉 수(확대한 정도)를 그대로 둔다. 화면을 돌리거나 폴드6를 접고 펴도 보던 구간과 열린 판을 되살린다(onSaveInstanceState). 가로 화면에서는 판이 차트 오른쪽에 선다.
- 가짜 1분봉 96,720개를 6초 동안 처음부터 끝까지 넘기며 프레임 시간(p50 · p95 · max)을 재는 '성능 시험' 버튼이 있다. debug 빌드와, release 설정에 이 버튼만 켠 perf 빌드(`./gradlew assemblePerf`)에 보인다. 갤럭시 Z 폴드6 커버 화면에서 perf 빌드로 세 번 잰 값(2026-12-08): p50 7.4 · 7.1 · 7.7 ms, p95 10.6 · 7.9 · 11.5 ms, max 14.9 · 71.7 · 65.7 ms. max 는 회차마다 크게 다르다(한 프레임이 튄 회차가 둘). 그 전에 debug 빌드로 한 번 잰 값은 p50 8.3 · p95 10.5 · max 21.8 ms. 시험이 끝나면 결과 줄은 남기고 원래 종목 차트로 돌아온다.

## 구조

`core` — 안드로이드 의존 없는 순수 Kotlin (`core/src/main/kotlin/io/github/hjwon06/stockchart/core/`)
- `Candle.kt` · `Period.kt` · `StockSeries.kt` — 봉, 주기, 일봉 파일 읽기
- `ChartGeometry.kt` — 보이는 구간 · 확대 · 가격 범위 · 눈금 좌표
- `MovingAverage.kt` — 이동평균
- `PriceFormat.kt` · `TextAppend.kt` — 가격 글자 꼴, 객체를 만들지 않는 숫자 · 날짜 쓰기
- `SampleCandles.kt` — 시세 파일이 없을 때 쓰는 가짜 일봉(매매 날짜 · 가격을 지나가는 시드 고정 랜덤워크)
- `KrxTick.kt` — 한국거래소 호가 단위 표. 가짜 일봉의 종가 · 고가 · 저가를 있을 수 있는 가격에 맞춘다
- `KoreanParticle.kt` — 받침을 보고 '로 · 으로' 고르기(결과 줄 '판단으로 끝남')
- `MarkerHit.kt` — 표식 누르기 판정
- `ReplayTape.kt` · `ReplayMarkers.kt` — 일봉 재생 테이프, 재생 커서까지의 표식 거르기
- `SyntheticCandles.kt` — 성능 시험용 가짜 1분봉
- `ledger/LedgerModels.kt` · `LedgerParser.kt` — 장부 파일 모델과 파서
- `ledger/Episodes.kt` — 거래 묶음(끝난 매매 · 손익 · 청산 사유)
- `ledger/MonthlyMargin.kt` — 월별 판 것 손익
- `ledger/AccountBoard.kt` — 계좌 탭 숫자, 규칙 눈금, 규칙 기간 결과
- `ledger/RuleChanges.kt` — 규칙 바뀐 날 읽기와 검사
- `ledger/StockSummaries.kt` — 종목 탭 줄
- `ledger/TradeMarkers.kt` · `DecisionLookup.kt` · `WhyCards.kt` — 차트 표식, 매매의 AI 판단 찾기, 왜 샀나 카드
- `ledger/TradeNav.kt` — 가장 최근 매매, 저장해 둔 매매 되찾기, 고른 매매의 이전 · 다음
- `ledger/TodayBoard.kt` · `JournalTitles.kt` · `MdBlocks.kt` — 일지 오늘 줄, 제목, 본문 블록

`app` — 화면 (`app/src/main/kotlin/io/github/hjwon06/stockchart/`)
- `MainActivity.kt` — 아래 탭 셋(계좌 · 종목 · 일지)
- `LedgerRepository.kt` · `StockRepository.kt` — 장부와 일봉 파일 읽기
- `AccountScreen.kt` · `AccountGraphView.kt` — 계좌 탭, AI · 시장 그래프와 규칙 눈금
- `StockListScreen.kt` · `StockListAdapter.kt` · `HoldingCard.kt` · `StopMeter.kt` — 종목 탭, 보유 카드, 손절 ~ 익절 눈금
- `JournalListScreen.kt` · `JournalListAdapter.kt` · `JournalActivity.kt` — 일지 탭과 하루치 화면
- `SourceLabels.kt` — 청산 사유 글자
- `chart/ChartActivity.kt` — 차트 화면, 재생, 성능 시험, 시세 파일 없음 안내
- `chart/ChartView.kt` — 차트 컨트롤. 아래 조각을 차례로 부른다
- `chart/ChartFrame.kt` · `ChartColors.kt` — 그리기 칸 좌표, 색
- `chart/ChartAxis.kt` · `ChartBars.kt` · `ChartMovingAverages.kt` — 축 · 눈금, 봉, 이동평균과 범례
- `chart/ChartInfoBox.kt` · `PriceTags.kt` — 십자선 정보 상자, 보유선과 가격 꼬리표
- `chart/ChartGestures.kt` — 끌기 · 튕기기 · 확대 · 길게 누르기
- `chart/MarkerLayer.kt` · `WhyPanel.kt` — AI 표식 층, 왜 샀나 판(이전 · 다음, 머리를 아래로 밀어 닫기, 가로 화면에서는 차트 옆)
- `chart/TradeHandle.kt` — 맨 아래 '최근 매매' 손잡이 줄과 위 · 아래로 미는 손짓
- `chart/ReplayClock.kt` — 재생 시계

## 만든 방법 — 코드는 AI 가 짰고, 내가 한 일은 이것이다

코드는 AI 코딩 도구(Claude Code)가 짰다. 내가 한 일은 아래이고, 근거는 커밋 기록과 자동 화면 시험(`scripts/ci_screens.sh`)에 남아 있다.

- 무엇을 만들지 정하고 방향을 두 번 바꿨다: 증권앱 따라 만들기 → 자동매수 관제 앱 → 계좌 하나로 통합.
- 갤럭시 Z 폴드6에서 직접 써 보고 고칠 것을 정했다(2026-12-07): 성능 시험을 실기기에서 쟀고, '왜 샀나' 판을 닫으면 다시 열 길이 없다 · 작은 화면에 표식이 많아(많게는 17개) 고르기 어렵다는 것을 찾아 날짜 칩 줄 → 아래 '최근 매매' 줄을 밀어 올리는 방식(한 번에 한 매매)으로 바꿨다. 바꾼 동작은 자동 화면 시험 장면으로 남겨 다시 깨지지 않게 했다.
- 고친 것을 합치기 전에 거치는 흐름을 만들었다: 작업 지시 → 작업자 → 반례 검수 · 디자인 검수 → 외부 감사(다른 회사 모델, 하루 횟수 상한 안에서) → 서버 빌드 · 단위 시험 · 변이 시험(일부러 버그를 넣어 시험이 잡는지) → GitHub Actions 에뮬레이터 화면 → 머지.

## 빌드

- JDK 17, Android SDK 35
- `./gradlew test assembleDebug`
- minSdk 26 · targetSdk 35 · compileSdk 35 (`app/build.gradle.kts`)
