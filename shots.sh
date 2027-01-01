#!/bin/bash
mkdir -p shots
A=com.spyderrex.solarsystem/.MainActivity
adb shell wm size 1080x1920; adb shell wm density 380
adb install -r app/build/outputs/apk/release/*.apk
shot() { adb exec-out screencap -p > shots/$1.png; }
sc() { adb shell am start -n $A --activity-single-top "$@" >/dev/null; }
adb shell am start -n $A; sleep 30; adb shell cmd statusbar collapse; shot 01_start
sc --es page LIGHT; sleep 5; shot 02_light
adb shell input swipe 1400 900 1400 350 600; sleep 3; shot 03_light; adb shell input swipe 1400 900 1400 350 600; sleep 3; shot 04_light; adb shell input swipe 1400 900 1400 300 600; sleep 3; shot 05_light
sc --es page NONE --es pick neptune; sleep 4; shot 06_target
adb shell input swipe 210 880 300 800 4000 & sleep 3; shot 07_stick; wait; sc
adb shell input swipe 1790 960 1790 960 6000 & sleep 5; shot 08_boost; wait; sc
sc --es ride moon; sleep 1; sc --es ride mars; sleep 6; shot 09_ride
sc --es page ATLAS; sleep 4; shot 10_atlas
sc --es page NONE --es go saturn; sleep 50; shot 11_saturn; sc
adb logcat -d | grep -E "SolTest|E AndroidRuntime|FATAL|OutOfMemory" | tail -90 > shots/log.txt
