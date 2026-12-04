#!/usr/bin/env bash
# CI 에뮬레이터에서 앱 화면을 찍는다 — 화면 검증용(GitHub Actions screens 잡이 부른다)
# 결과: screens/*.png · perf.log · errors.log (아티팩트 'screens')
# 탭은 extra tab 으로 연다. 아직 없는 탭 이름은 앱이 오늘 탭으로 연다(그 사진은 오늘 탭과 같다).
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
tab() { adb shell am start -S -W -n "$PKG/.MainActivity" --es tab "$1"; sleep 6; }

# 설치 직후 첫 실행은 느려 검은 화면 · 끌기 무시가 나온다(run 14 · 15) — 한 번 띄워 데운다
tab today
tab today;    shot 01-today;    up; shot 01b-today-more
tab stocks;   shot 02-stocks
tab holdings; shot 03-holdings; up; shot 03b-holdings-more
tab journal;  shot 04-journal
# 일지 하루치(표가 들어 있다). 날짜는 장부 기준 마지막 날
adb shell am start -S -W -n "$PKG/.JournalActivity" --es date 2026-12-03; sleep 5
shot 04b-journal-day; up; shot 04c-journal-more
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 217590 --es date 2026-12-03
# '왜 샀나' 판: date 가 오면 그날 표식을 골라 판을 연다(티엠씨 12-03 매수 · 같은 날 절반 익절)
sleep 6; shot 05a-why
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930
sleep 5; shot 05-chart
# 길게 누르는 중에 찍는다 (십자선)
adb shell input swipe $((W/2)) $((H/2)) $((W/2)) $((H/2)) 3000 &
sleep 1.6; shot 06-crosshair; wait
# 오른쪽으로 끌어 지난 봉을 본다 (처음 화면은 마지막 봉이 오른쪽 끝)
adb shell input swipe $((W/4)) $((H/2)) $((W*3/4)) $((H/2)) 300
sleep 2; shot 07-scrolled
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
tab today;    shot 10-today-360dp
tab holdings; shot 11-holdings-360dp
adb shell am start -S -W -n "$PKG/.chart.ChartActivity" --es code 005930; sleep 5; shot 12-chart-360dp
adb shell wm size reset

adb logcat -d '*:E' > screens/errors.log || true
