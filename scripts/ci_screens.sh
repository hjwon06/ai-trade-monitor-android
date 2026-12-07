#!/usr/bin/env bash
# CI 에뮬레이터에서 앱 화면을 찍는다 — 화면 검증용(GitHub Actions screens 잡이 부른다)
# 결과: screens/*.png · perf.log · errors.log (아티팩트 'screens')
# 탭은 extra tab 으로 연다(account · stocks · journal). 모르는 이름은 앱이 계좌 탭으로 연다.
set -u
PKG=io.github.hjwon06.stockchart
mkdir -p screens
adb wait-for-device
adb shell settings put system screen_off_timeout 600000 || true
adb install -r apk/*.apk
shot() { adb exec-out screencap -p > "screens/$1.png"; }
size=$(adb shell wm size | tr -d '\r' | awk '/Physical/{print $3}')
W=${size%x*}; H=${size#*x}
# 한 번 끌기는 느린 에뮬레이터에서 가끔 안 먹는다(run 14 오늘 탭) — 두 번 끈다
up() { for _ in 1 2; do adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/2)) 500; sleep 1; done; sleep 1; }
# 장부 6파일을 다 읽기 전에는 '불러오는 중'만 보인다. 느린 에뮬레이터에서 6초를 넘긴 적이 있다(run 28 종목 탭)
# — 화면 덤프에 그 글자가 없어질 때까지 2초씩 최대 20초 기다린다. 덤프가 실패하면 다시 본다.
ready() {
  for _ in $(seq 1 10); do
    adb shell rm -f /sdcard/ui.xml
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    x=$(adb shell cat /sdcard/ui.xml 2>/dev/null)
    case "$x" in *"<hierarchy"*) case "$x" in *"불러오는 중"*) ;; *) return 0 ;; esac ;; esac
    sleep 2
  done
}
tab() { adb shell am start -S -W -n "$PKG/.MainActivity" --es tab "$1"; sleep 4; ready; }
# 화면 덤프에서 노드를 찾아 가운데를 누른다. $1 = 'id/<리소스 id>' 또는 화면 글자 그대로(예: 대한전선)
node_xy() {
  adb shell rm -f /sdcard/ui.xml
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml 2>/dev/null | python3 -c '
import re, sys
key = sys.argv[1]
for m in re.finditer(r"<node [^>]*>", sys.stdin.read()):
    n = m.group(0)
    hit = re.search(r"resource-id=\"[^\"]*:" + re.escape(key) + "\"", n) if key.startswith("id/") else ("text=\"" + key + "\"" in n)
    b = re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", n)
    if hit and b:
        x1, y1, x2, y2 = map(int, b.groups())
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
' "$1"
}
tapnode() { xy=$(node_xy "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; else echo "tapnode: $1 못 찾음"; fi; }
# 노드 가운데에서 위(up) · 아래(down)로 300px 를 300ms 에 민다 — 손잡이 줄 열기 · 판 머리 닫기(제이 12-07 11:13)
swipenode() {
  xy=$(node_xy "$1")
  if [ -z "$xy" ]; then echo "swipenode: $1 못 찾음"; return; fi
  x=${xy% *}; y=${xy#* }
  if [ "$2" = up ]; then y2=$((y - 300)); else y2=$((y + 300)); fi
  adb shell input swipe "$x" "$y" "$x" "$y2" 300
}

# 설치 직후 첫 실행은 느려 검은 화면 · 끌기 무시가 나온다(run 14 · 15) — 한 번 띄워 데운다
tab account
tab account;  shot 01-account
# 그래프 아래 11-27 눈금을 눌러 '규칙 바뀐 날' 설명 칸을 연다. 눈금은 그래프 안에 그린 것이라 화면 노드가 없어
# 좌표로 누른다(1080x2400 에서 run 28 사진으로 잰 자리). 빗나가면 사진이 01-account 와 같다.
adb shell input tap $((W*795/1080)) $((H*1290/2400)); sleep 2; shot 01c-account-rule
tab stocks;   shot 02-stocks;   up; shot 02b-stocks-more
# 보유 카드 8장 아래 '끝난 종목'까지 내려간다
up; up; up; shot 02c-stocks-done
tab journal;  shot 04-journal
# 일지 하루치(표가 들어 있다). 날짜는 장부 기준 마지막 날
adb shell am start -S -W -n "$PKG/.JournalActivity" --es date 2026-12-03; sleep 5
shot 04b-journal-day; up; shot 04c-journal-more
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 217590 --es date 2026-12-03
# '왜 샀나' 판: date 가 오면 그날 표식을 골라 판을 연다(티엠씨 12-03 매수 · 같은 날 절반 익절)
sleep 6; shot 05a-why
# 시세 파일이 없는 종목(공개 레포에는 시세 파일이 없다): 차트 대신 이유 칸이 뜨고 죽지 않는다
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 000000; sleep 4; shot 05b-no-candles
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930
sleep 5; shot 05-chart
# 길게 누르는 중에 찍는다 (십자선)
adb shell input swipe $((W/2)) $((H/2)) $((W/2)) $((H/2)) 3000 &
sleep 1.6; shot 06-crosshair; wait
# 오른쪽으로 끌어 지난 봉을 본다 (처음 화면은 마지막 봉이 오른쪽 끝)
adb shell input swipe $((W/4)) $((H/2)) $((W*3/4)) $((H/2)) 300
sleep 2; shot 07-scrolled
# 손잡이 줄(제이 12-07 11:13): 아래 '최근 매매' 줄을 밀어 올리면 가장 최근 매매로 판이 열린다(삼성전자 12-01 매수)
# → 이전(11-25 매도) → 판 머리를 밀어 내려 닫기 → 손잡이 누르기로 다시 열기
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930; sleep 5
shot 05c-handle
swipenode id/trade_handle up; sleep 2.5; shot 05d-swipe-open
tapnode id/why_prev; sleep 2.5; shot 05e-prev
# 화면 크기가 바뀌어도(폴드6 접기 · 펴기와 같은 일) 고른 매매 판(11-25 매도)과 보던 구간이 그대로인지(제이 12-07 16:28)
adb shell wm size 945x2100; sleep 5; shot 05e2-resized
adb shell wm size reset; sleep 5; shot 05e3-resized-back
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 5; shot 05e4-rotated
adb shell settings put system user_rotation 0; sleep 5; shot 05e5-rotated-back
swipenode id/why_title down; sleep 2; shot 05f-swipe-closed
tapnode id/trade_handle; sleep 2.5; shot 05g-tap-open
# 성능 시험 뒤 원래 차트로: 종목 차트에서 단추로 시험 → 결과 줄 + 이 종목 일봉 · 표식 · 손잡이 줄
adb logcat -c
tapnode id/perfButton
for _ in $(seq 1 45); do adb logcat -d -s StockChartPerf:I | grep -q "candles=" && break; sleep 2; done
sleep 3; shot 09b-perf-restored
# 가짜 일봉(공개판처럼 시세 파일이 없을 때 — debug 는 sample extra 로 강제): 가짜 줄 · 표식 · 손잡이 줄 → 밀어 올림
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930 --ez sample true; sleep 5; shot 05h-sample
swipenode id/trade_handle up; sleep 2.5; shot 05i-sample-open
# -S 로 새로 띄운다: 같은 화면이 이미 떠 있으면 extra 가 안 들어간다(run 14 재생 · 성능 사진이 끌기 사진과 같았다)
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930 --ez replay true
sleep 8; shot 08-replay
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --ez perf true
# 성능 시험은 가짜 봉 만들기 + 6초 스윕이라 오래 걸린다 — 결과 줄이 찍힐 때까지 기다린다(최대 90초)
for _ in $(seq 1 45); do adb logcat -d -s StockChartPerf:I | grep -q "candles=" && break; sleep 2; done
sleep 1; shot 09-perf
adb logcat -d -s StockChartPerf:I > screens/perf.log || true

# 폴드6 커버 화면 폭(약 368dp)보다 좁은 360dp 에서 잘림을 본다: 945px / 2.625 = 360dp
adb shell wm size 945x2100
tab account;  shot 10-account-360dp
tab stocks;   shot 11-stocks-360dp
tab journal;  shot 11b-journal-360dp
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930; sleep 5; shot 12-chart-360dp
# 판 머리(제목 · 이전 · 다음 · 닫기)가 360dp 에서 잘리지 않는지 — 10-16 매수는 앞뒤 매매가 다 있다
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930 --es date 2026-10-16; sleep 5; shot 12b-chart-why-360dp
adb shell wm size reset

# README 시연 녹화(제이 12-04 14:56 결정 — 에뮬레이터로 먼저, 너무 나쁘면 제이가 폴드6로).
# 계좌 → 11-27 규칙 칸 → 종목 목록 → 보유 카드 → 차트(왜 샀나 · 끌기 · 십자선) → 일지. 사진을 다 찍은 뒤라 에뮬레이터가 덜 바쁘다
tab account
adb shell screenrecord --size 720x1600 --bit-rate 3000000 --time-limit 60 /sdcard/demo.mp4 & REC=$!
sleep 3
adb shell input tap $((W*795/1080)) $((H*1290/2400)); sleep 4
tapnode id/tab_stocks; sleep 3
adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/3)) 600; sleep 1.5
adb shell input swipe $((W/2)) $((H/3)) $((W/2)) $((H*3/4)) 600; sleep 1.5
tapnode 대한전선; sleep 4
# 손잡이 줄을 밀어 올려 가장 최근 매매 → 이전 → 판 머리를 밀어 내려 닫기(대한전선)
swipenode id/trade_handle up; sleep 3
tapnode id/why_prev; sleep 3
swipenode id/why_title down; sleep 2
adb shell input swipe $((W/4)) $((H*2/5)) $((W*3/4)) $((H*2/5)) 700; sleep 2
adb shell input swipe $((W/2)) $((H*2/5)) $((W/2)) $((H*2/5)) 2500; sleep 1.5
adb shell input keyevent KEYCODE_BACK; sleep 2.5
tapnode id/tab_journal; sleep 3.5
adb shell pkill -INT screenrecord || true
wait $REC; sleep 2
adb pull /sdcard/demo.mp4 screens/demo.mp4 || true

adb logcat -d '*:E' > screens/errors.log || true
