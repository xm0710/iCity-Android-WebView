#!/bin/bash
# iCity 模拟器实测脚本：数据层校验（bash test.sh）通过后，把 icity.apk 装进
# 雷电模拟器 14（或其它 adb 设备）做真机级 UI 实测。
# 用法：bash emu_test.sh     # 等价于 python tests/emu_smoke.py
# 可选环境变量：EMU_SERIAL（默认 127.0.0.1:5555）/ LDPLAYER_HOME / LD_INDEX /
#              EMU_SKIP_START=1（不自动拉起雷电）/ EMU_OUT（截图目录，默认 emu-out/）

PROJ="$(cd "$(dirname "$0")" && pwd -W 2>/dev/null || pwd)"
exec python "$PROJ/tests/emu_smoke.py" "$@"
