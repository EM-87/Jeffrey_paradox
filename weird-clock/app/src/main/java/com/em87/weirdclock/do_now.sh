P=com.em87.weirdclock; D=/data/local/tmp; F=$D/finger
rm -f $D/do.done
shot() { screencap $D/$1.raw; echo "$(date +%T) $1"; }
tap() { input tap $1 $2; }
hold() { input swipe $1 $2 $1 $2 $3; }
drag() { input swipe $1 $2 $3 $4 ${5:-400}; }
open() { am force-stop $P; sleep 1; logcat -c; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; am start -n $P/.MainActivity "$@" >/dev/null
  for i in $(seq 1 120); do logcat -d -s ActivityTaskManager:I | grep -q "Displayed $P/.MainActivity" && break; sleep 1; done
  logcat -d -s ActivityTaskManager:I | grep "Displayed $P" | tail -1 | sed 's/.*Displayed/Displayed/'; }
tap 540 1400
sleep 12
shot k1
sleep 20
shot k2
tap 794 2110
sleep 14
shot k3
input keyevent 4
sleep 8
tap 286 2110
sleep 16
shot k4
logcat -d -b crash | grep -A14 "$P" | tail -24
echo listo > $D/do.done
