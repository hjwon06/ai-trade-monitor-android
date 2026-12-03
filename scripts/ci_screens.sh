#!/usr/bin/env bash
# CI 에뮬레이터에서 앱 화면을 찍는다 — 화면 검증용(GitHub Actions screens 잡이 부른다)
# 결과: screens/*.png · perf.log · errors.log (아티팩트 'screens')
set -u
PKG=io.github.hjwon06.stockchart
mkdir -p screens
adb wait-for-device
adb shell settings put system screen_off_timeout 600000 || true
adb install -r apk/*.apk
shot() { adb exec-out screencap -p > "screens/$1.png"; }
size=$(adb shell wm size | tr -d '\r' | awk '/Physical/{print $3}')
W=${size%x*}; H=${size#*x}

adb shell am start -W -n "$PKG/.MainActivity"
sleep 6; shot 01-list
adb shell am start -W -n "$PKG/.chart.ChartActivity" --es code 005930
sleep 5; shot 02-chart
# 길게 누르는 중에 찍는다 (십자선)
adb shell input swipe $((W/2)) $((H/2)) $((W/2)) $((H/2)) 3000 &
sleep 1.6; shot 03-crosshair; wait
# 오른쪽으로 끌어 지난 봉을 본다 (처음 화면은 마지막 봉이 오른쪽 끝)
adb shell input swipe $((W/4)) $((H/2)) $((W*3/4)) $((H/2)) 300
sleep 2; shot 04-scrolled
adb shell am start -W -n "$PKG/.chart.ChartActivity" --es code 005930 --ez replay true
sleep 8; shot 05-replay
adb shell am start -W -n "$PKG/.chart.ChartActivity" --ez perf true
# 성능 시험은 가짜 봉 만들기 + 6초 스윕이라 오래 걸린다 — 결과 줄이 찍힐 때까지 기다린다(최대 90초)
for _ in $(seq 1 45); do adb logcat -d -s StockChartPerf:I | grep -q "candles=" && break; sleep 2; done
sleep 1; shot 06-perf
adb logcat -d -s StockChartPerf:I > screens/perf.log || true
adb logcat -d '*:E' > screens/errors.log || true
