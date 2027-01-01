#!/bin/bash
mkdir -p shots
A=com.spyderrex.solarsystem/.MainActivity
adb shell wm size 1080x1920; adb shell wm density 380
adb install -r app/build/outputs/apk/release/*.apk
shot() { adb exec-out screencap -p > shots/$1.png; }
sc() { adb shell am start -n $A --activity-single-top "$@" >/dev/null; }
adb shell am start -n $A; sleep 30; adb shell cmd statusbar collapse; shot 01_start
adb shell input tap 590 265; sleep 3; shot 02_cardclosed
sc --es page LIGHT; sleep 5
for k in 3 4 5 6 7 8; do adb shell input swipe 1400 950 1400 330 2500; sleep 3; shot 0${k}_light; done
sc --es page NONE --es pick neptune; sleep 3; adb shell input tap 1234 950; sleep 3; shot 09_targetclosed; sc
adb logcat -d | grep -E "SolTest|E AndroidRuntime|FATAL|OutOfMemory" | tail -90 > shots/log.txt
