#!/bin/bash
# Otwiera aplikację jak z Docka, zamyka okno i sprawdza, czy proces znika i czy ikona otwiera ją ponownie.
app="$1"; failed=0
windows() { osascript -e 'tell application "System Events" to count windows of process "FreeWave"' 2>&1; }
for i in 1 2 3; do
  open "$app"; sleep 30
  p=$(pgrep -x FreeWave | tr '\n' ' ')
  if [ -n "$p" ]; then kind=notice; else kind=error; failed=1; fi
  echo "::$kind::otwarcie $i: proces ${p:-brak}, okna $(windows)"
  screencapture -x "shot-$i.png"
  if [ "$2" = quit ]; then osascript -e 'tell application "FreeWave" to quit' 2>&1
  else osascript -e 'tell application "System Events" to tell process "FreeWave" to click (first button of window 1 whose subrole is "AXCloseButton")' 2>&1; fi
  sleep 12
  p=$(pgrep -x FreeWave | head -1)
  echo "::notice::zamknięcie $i: proces ${p:-brak}, okna $(windows)"
  if [ -n "$p" ]; then
    echo "::error::Proces został w tle"; failed=1
    sample "$p" 2 -file s.txt >/dev/null 2>&1; J=$(find "$app" -name jstack | head -1); jstack "$p" 2>/dev/null | grep -A6 '^"' | grep -v daemon | head -60
  fi
done
exit $failed
