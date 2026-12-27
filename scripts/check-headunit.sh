#!/usr/bin/env bash
# Looks at an Android stereo over ADB and says whether CarPlay can sign in there, and why calls or
# connecting may misbehave. READ-ONLY: it changes no setting, file, app or property on the stereo.
#
#   scripts/check-headunit.sh 192.168.1.50        # the stereo's IP address (port 5555)
#   scripts/check-headunit.sh                     # the one device ADB already sees
#
# The report is also saved to headunit-report.txt in the current folder. It holds no phone names,
# Bluetooth addresses, Wi-Fi names or serial numbers.
#
# `adb root` restarts the stereo's ADB service, which is a (harmless) change, so this script never runs it.
# If the report asks for it, run it yourself and run the script again.
set -u

command -v adb >/dev/null || { echo "adb is missing. Install it with: brew install android-platform-tools" >&2; exit 2; }

target="${1:-}"
if [ -n "$target" ]; then
  case "$target" in *:*) ;; *) target="$target:5555" ;; esac
  case "$target" in *[!0-9A-Za-z.:-]*) echo "Not an address: $target" >&2; exit 2 ;; esac
  adb connect "$target" >/dev/null 2>&1
  ADB=(adb -s "$target")
else
  ADB=(adb)
fi
state=$("${ADB[@]}" get-state 2>&1)
if [ "$state" != "device" ]; then
  echo "The stereo doesn't answer ($state)." >&2
  echo "On the stereo: turn on USB debugging, join the same Wi-Fi as this computer, and accept the debugging question." >&2
  exit 1
fi

sh_() { "${ADB[@]}" shell "$1" 2>/dev/null </dev/null | tr -d '\r'; }
mask() { sed -E 's/([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}/<address>/g'; }
prop() { sh_ "getprop $1"; }

report() {
  local release sdk platform hardware uid enforce android_ok=no chip="" node="" bus addr row
  release=$(prop ro.build.version.release); sdk=$(prop ro.build.version.sdk)
  platform=$(prop ro.board.platform); hardware=$(prop ro.hardware)
  uid=$(sh_ "id -u"); enforce=$(sh_ getenforce)

  echo "== Stereo =="
  echo "Android:        $release (API $sdk)   <- API is the real version; some stereos show a newer name"
  echo "Chip platform:  ${platform:-?} / ${hardware:-?} / board $(prop ro.product.board)"
  echo "Screen:         $(sh_ 'wm size' | tail -1 | sed 's/.*: //') at $(sh_ 'wm density' | tail -1 | sed 's/.*: //') dpi"
  echo "Memory:         $(sh_ 'grep MemTotal /proc/meminfo' | awk '{printf "%d MB", $2/1024}')"
  echo "CPU type:       $(prop ro.product.cpu.abi)"
  echo "ADB runs as:    $([ "$uid" = 0 ] && echo root || echo "an ordinary shell") (debuggable firmware: $(prop ro.debuggable))"
  echo "SELinux:        ${enforce:-unreadable}"

  echo; echo "== Apple authentication chip =="
  node=$(sh_ 'ls -lZ /dev/i2c-* 2>/dev/null || ls -l /dev/i2c-*')
  if [ -z "$node" ]; then
    echo "This stereo lists no /dev/i2c-* device files."
  else
    echo "$node"
  fi
  echo "Stock setting (persist.carplay.i2c.slave_addr): $(prop persist.carplay.i2c.slave_addr)"
  if [ "$uid" = 0 ] && [ -n "$(sh_ 'command -v i2cdetect')" ]; then
    # Bus 6 is where AC8257 boards have it. -r reads one byte; nothing is written to the chip.
    for bus in 6; do
      for _ in 1 2 3 4 5; do   # a sleeping chip misses the first tries
        row=$(sh_ "i2cdetect -y -r $bus 0x10 0x11" | grep '^10:')
        for addr in 10 11; do case " $row " in *" $addr "*) chip="/dev/i2c-$bus address 0x$addr" ;; esac; done
        [ -n "$chip" ] && break
      done
    done
    echo "Chip answered:  ${chip:-no}"
  else
    echo "Chip answered:  not checked (needs ADB as root)"
  fi

  echo; echo "== The stereo's own CarPlay =="
  sh_ 'pm list packages' | grep -iE 'carplay|zlink|zjinnova|autokit|carlink|tlink|easyconn|speedplay' | sort || true
  echo "carplay_manager service: $(sh_ 'service list' | grep -c carplay_manager)"
  sh_ 'dumpsys carplay_manager 2>/dev/null | head -6' | mask

  echo; echo "== Bluetooth =="
  sh_ 'pm list packages' | grep -iE 'bluetooth|btsuite|gocsdk' | sort || true
  echo "Profiles this stereo's Android offers (HeadsetClient = calls, A2dpSink = music):"
  sh_ 'dumpsys bluetooth_manager' | grep -E '^ *(Profile: |[A-Za-z0-9]*(HeadsetClient|A2dpSink)[A-Za-z]*(Service|StateMachine)?:?)' | sed 's/^ */  /' | mask | sort -u | head -20
  echo "Module sockets: $(sh_ 'ls /dev/socket 2>/dev/null' | grep -iE 'zj|gocsdk|bt' | tr '\n' ' ')"

  echo; echo "== Verdict =="
  case "$platform$hardware" in *ac8*|*AC8*) ;; *) echo "- This does not look like an Autochips stereo." ;; esac
  if [ -n "$chip" ]; then
    echo "- The Apple chip is there: $chip."
    case "$chip" in
      */dev/i2c-6*) echo "- In the app: Settings > Connection > Apple chip > Allow access to the chip." ;;
    esac
    [ "$enforce" = Enforcing ] && echo "- SELinux is enforcing, so it may still block the app after that. Send this report."
  elif [ "$uid" != 0 ] && [ "$(prop ro.debuggable)" = 1 ]; then
    echo "- To check the chip, run:  ${ADB[*]} root    then run this script again."
  elif [ "$uid" != 0 ]; then
    echo "- This firmware does not allow ADB as root, so the app probably can't reach the chip either."
  else
    echo "- No Apple chip answered on bus 6. It may be asleep or on another bus: try once more, then send this report."
  fi
}

report | tee headunit-report.txt
echo; echo "Saved to $PWD/headunit-report.txt"
