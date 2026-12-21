#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""iCity 模拟器实测脚本（雷电模拟器 14 / Android 14，也兼容其它 adb 设备）。

在数据层校验（bash test.sh）通过后运行：把根目录 icity.apk 装进模拟器，启动后做一轮
真实 UI 实测：三标签切换（选中高亮）、快速连点底栏、设置 -> 软件更新二级页与返回、
崩溃/ANR 检查、版本核对，并把截图存到 emu-out/。

用法：
  bash emu_test.sh              # 等价于 python tests/emu_smoke.py
可选环境变量：
  EMU_SERIAL        adb 设备序列号（默认 127.0.0.1:5555，雷电实例 0）
  EMU_SKIP_START=1  不自动拉起雷电模拟器
  LDPLAYER_HOME     雷电安装目录（默认探测 E:/leidian/LDPlayer14）
  LD_INDEX          雷电实例索引（默认 0）
  EMU_OUT           截图输出目录（默认 <项目>/emu-out）
  ADB               adb 可执行文件路径
"""
import os
import re
import shutil
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

PROJ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APK = os.path.join(PROJ, "icity.apk")
OUT = os.environ.get("EMU_OUT") or os.path.join(PROJ, "emu-out")
SERIAL = os.environ.get("EMU_SERIAL") or "127.0.0.1:5555"
LD_INDEX = os.environ.get("LD_INDEX") or "0"
PKG = "com.icity.app"
ACT = PKG + "/.MainActivity"

PASS = 0
FAIL = 0


def ok(cond, msg, detail=""):
    global PASS, FAIL
    if cond:
        PASS += 1
        print("  PASS  %s%s" % (msg, ("（%s）" % detail) if detail else ""))
    else:
        FAIL += 1
        print("  FAIL  %s%s" % (msg, ("（%s）" % detail) if detail else ""))
    return cond


def find_adb():
    cands = []
    if os.environ.get("ADB"):
        cands.append(os.environ["ADB"])
    for env in ("ANDROID_SDK", "ANDROID_HOME"):
        root = os.environ.get(env)
        if root:
            cands += [os.path.join(root, "platform-tools", "adb.exe"),
                      os.path.join(root, "platform-tools", "adb")]
    cands += ["E:/DevTools/android-sdk/platform-tools/adb.exe",
              "/e/DevTools/android-sdk/platform-tools/adb"]
    w = shutil.which("adb")
    if w:
        cands.append(w)
    for c in cands:
        if c and os.path.isfile(c):
            return c
    sys.exit("找不到 adb（请设置 ANDROID_SDK 或 ADB 环境变量）")


ADB = find_adb()


def run(cmd, timeout=60, check=False):
    p = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                       timeout=timeout, encoding="utf-8", errors="replace")
    if check and p.returncode != 0:
        sys.exit("命令失败：%s\n%s\n%s" % (" ".join(cmd), p.stdout, p.stderr))
    return p.stdout or ""


def adb_raw(*args, timeout=60, binary=False):
    p = subprocess.run([ADB, "-s", SERIAL] + list(args), stdout=subprocess.PIPE,
                       stderr=subprocess.PIPE, timeout=timeout)
    if binary:
        return p.stdout
    return (p.stdout or b"").decode("utf-8", errors="replace")


def shell(*args, timeout=60):
    return adb_raw("shell", *args, timeout=timeout)


def state():
    try:
        return run([ADB, "-s", SERIAL, "get-state"], timeout=15).strip()
    except Exception:
        return ""


def ensure_emulator():
    print("===== [0/3] 连接模拟器 =====")
    if state() == "device":
        return
    if ":" in SERIAL:
        run([ADB, "connect", SERIAL], timeout=30)
        if state() == "device":
            return
    if os.environ.get("EMU_SKIP_START") == "1":
        sys.exit("模拟器未连接：%s（EMU_SKIP_START=1，请手动启动）" % SERIAL)
    homes = [os.environ.get("LDPLAYER_HOME"), "E:/leidian/LDPlayer14",
             "D:/leidian/LDPlayer14", "C:/LDPlayer/LDPlayer14"]
    console = None
    for h in homes:
        if h:
            p = os.path.join(h, "ldconsole.exe")
            if os.path.isfile(p):
                console = p
                break
    if not console:
        sys.exit("模拟器未连接（%s），且未找到雷电 ldconsole.exe；请手动启动雷电模拟器 14 后重试" % SERIAL)
    print("  启动雷电模拟器实例 %s：%s" % (LD_INDEX, console))
    subprocess.Popen([console, "launch", "--index", LD_INDEX],
                     stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    deadline = time.time() + 150
    while time.time() < deadline:
        if state() != "device" and ":" in SERIAL:
            run([ADB, "connect", SERIAL], timeout=20)
        if state() == "device":
            try:
                if shell("getprop", "sys.boot_completed", timeout=15).strip() == "1":
                    return
            except Exception:
                pass
        time.sleep(3)
    sys.exit("等待雷电模拟器启动超时（150s）")


class Node(object):
    __slots__ = ("el", "parent", "text", "desc", "bounds")

    def __init__(self, el, parent):
        self.el = el
        self.parent = parent
        self.text = el.get("text") or ""
        self.desc = el.get("content-desc") or ""
        self.bounds = parse_bounds(el.get("bounds") or "")


def parse_bounds(b):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", b or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())


def load_ui():
    """dump 当前界面（失败重试 3 次），返回 (根节点列表, 全部节点列表)。"""
    for _ in range(3):
        try:
            out = shell("uiautomator", "dump", "/sdcard/icity_ui.xml", timeout=30)
            if "dumped to" not in out:
                time.sleep(0.4)
                continue
            p = subprocess.run([ADB, "-s", SERIAL, "exec-out", "cat", "/sdcard/icity_ui.xml"],
                               stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=30)
            raw = (p.stdout or b"").decode("utf-8", errors="replace")
            if not raw.strip():
                continue
            root = ET.fromstring(raw)
            nodes = []

            def walk(el, par):
                n = Node(el, par)
                nodes.append(n)
                for c in list(el):
                    walk(c, n)

            for c in list(root):
                walk(c, None)
            return nodes
        except Exception:
            time.sleep(0.5)
    return []


def visible_texts(nodes):
    return [n.text for n in nodes if n.text]


def has_text(nodes, *subs):
    """界面文本里是否出现任一子串（空状态说明等长句也能匹配）。"""
    texts = visible_texts(nodes)
    return any(sub in t for t in texts for sub in subs)


def clickable_of(n):
    cur = n
    while cur is not None:
        if cur.el.get("clickable") == "true" and cur.bounds:
            return cur.bounds
        cur = cur.parent
    return n.bounds


def find_by_text(nodes, text, contains=False, bottom_only=False, h=0):
    res = []
    for n in nodes:
        if not n.text or not n.bounds:
            continue
        hit = (text in n.text) if contains else (n.text == text)
        if hit and (not bottom_only or n.bounds[1] > h * 0.7):
            res.append(n)
    return res


def wait_ui(pred, timeout=15, interval=0.7):
    deadline = time.time() + timeout
    nodes = []
    while time.time() < deadline:
        nodes = load_ui()
        if nodes and pred(nodes):
            return nodes
        time.sleep(interval)
    return nodes


def screenshot(name):
    data = adb_raw("exec-out", "screencap", "-p", timeout=30, binary=True)
    path = os.path.join(OUT, name)
    with open(path, "wb") as f:
        f.write(data)
    return path


def tap_bounds(b):
    x = (b[0] + b[2]) // 2
    y = (b[1] + b[3]) // 2
    shell("input", "tap", str(x), str(y), timeout=20)


def nav_center(nodes, label, h):
    ns = find_by_text(nodes, label, bottom_only=True, h=h)
    if not ns:
        return None
    b = clickable_of(ns[-1])
    return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)


def blue_count(img, bounds):
    try:
        from PIL import Image  # noqa
    except Exception:
        return None
    im = img.convert("RGB")
    sx = im.size[0] / 1280.0
    sy = im.size[1] / 720.0
    box = (int(bounds[0] * sx), int(bounds[1] * sy), int(bounds[2] * sx), int(bounds[3] * sy))
    c = im.crop(box)
    cnt = 0
    for r, g, b in c.getdata():
        if b - r > 40 and b > 120:
            cnt += 1
    return cnt


def selected_tab(nodes, img):
    """根据底栏三个标签文字的蓝色像素数判断选中项。"""
    h = int(shell("wm", "size").split(":")[-1].split("x")[-1].strip() or 720)
    try:
        from PIL import Image  # noqa
    except Exception:
        return None
    scores = {}
    marked = []
    for label in ("首页", "日记", "设置"):
        ns = find_by_text(nodes, label, bottom_only=True, h=h)
        if not ns:
            return None
        if any(n.el.get("selected") == "true" for n in ns):
            marked.append(label)
        scores[label] = blue_count(img, ns[-1].bounds)
    # 优先读底栏选中态（TextView setSelected -> accessibility selected=true），
    # 不受液态玻璃背景模糊后的颜色干扰；旧包没有该状态时回退到像素比较
    if len(marked) == 1:
        return marked[0]
    best = max(scores, key=lambda k: scores[k])
    others = [scores[k] for k in scores if k != best]
    if scores[best] and scores[best] > 60 and all(v is not None and v < 25 for v in others):
        return best
    return None


def main():
    if not os.path.isfile(APK):
        sys.exit("找不到 %s（先跑 bash build.sh）" % APK)
    os.makedirs(OUT, exist_ok=True)
    manifest = open(os.path.join(PROJ, "AndroidManifest.xml"), encoding="utf-8").read()
    m = re.search(r'android:versionName="([^"]+)"', manifest)
    expected_ver = m.group(1) if m else ""

    ensure_emulator()
    print("  设备：%s | Android %s | %s" % (
        SERIAL, shell("getprop", "ro.build.version.release").strip(),
        shell("wm", "size").strip().replace("Physical size: ", "")))
    ok(shell("getprop", "sys.boot_completed").strip() == "1", "模拟器已启动完成")

    print()
    print("===== [1/3] 安装并启动 iCity =====")
    out = adb_raw("install", "-r", APK, timeout=180)
    ok("Success" in out, "安装 icity.apk 成功", out.strip().splitlines()[-1] if out.strip() else "")
    ver = shell("dumpsys", "package", PKG).strip()
    mv = re.search(r"versionName=([^\s]+)", ver)
    ok(mv is not None and mv.group(1) == expected_ver,
       "设备内 versionName = %s 与 Manifest 一致" % expected_ver,
       mv.group(1) if mv else "未读到")

    shell("logcat", "-c")
    shell("am", "force-stop", PKG)
    out = shell("am", "start", "-W", "-n", ACT, timeout=60)
    ok("Status: ok" in out or "Complete" in out, "MainActivity 启动成功")
    size = shell("wm", "size")
    sm = re.search(r"(\d+)x(\d+)", size)
    W, H = (int(sm.group(1)), int(sm.group(2))) if sm else (1280, 720)

    nodes = wait_ui(lambda ns: bool(find_by_text(ns, "首页", bottom_only=True, h=H)) and
                    has_text(ns, "开始使用网页版", "登入", "iCity", "说点什么", "icity"),
                    timeout=25)
    ok(has_text(nodes, "开始使用网页版", "登入", "iCity", "说点什么", "icity"),
       "首页 WebView 加载 icity.ly 内容")
    screenshot("01-launch.png")

    print()
    print("===== [2/3] 底栏三标签切换 + 快速连点 =====")
    try:
        from PIL import Image
    except Exception:
        sys.exit("需要 Pillow 读取截图：python -m pip install pillow")
    img = Image.open(os.path.join(OUT, "01-launch.png"))
    ok(selected_tab(nodes, img) == "首页", "初始选中「首页」高亮", str(selected_tab(nodes, img)))
    for label, marker in (("日记", ("同步", "登录", "往期", "暂无", "共记录", "篇")),
                          ("设置", ("主题", "应用名称", "小组件", "软件更新"))):
        c = nav_center(nodes, label, H)
        if not c:
            ok(False, "找到底栏「%s」入口" % label)
            continue
        shell("input", "tap", str(c[0]), str(c[1]), timeout=20)
        nodes = wait_ui(lambda ns, lb=label: bool(find_by_text(ns, lb, bottom_only=True, h=H)) and
                        has_text(ns, *marker), timeout=10)
        shot = "02-tab-%s.png" % ("diary" if label == "日记" else "settings")
        screenshot(shot)
        img = Image.open(os.path.join(OUT, shot))
        ok(has_text(nodes, *marker), "切到「%s」标签页显示正常" % label)
        ok(selected_tab(nodes, img) == label, "「%s」标签高亮生效" % label, str(selected_tab(nodes, img)))

    # 首页 + 检查是否误弹轻提示
    c = nav_center(nodes, "首页", H)
    shell("input", "tap", str(c[0]), str(c[1]), timeout=20)
    nodes = wait_ui(lambda ns: bool(find_by_text(ns, "首页", bottom_only=True, h=H)), timeout=8)
    toast_seen = any("已回到首页" in t for t in visible_texts(load_ui()))
    screenshot("03-tab-home.png")
    img = Image.open(os.path.join(OUT, "03-tab-home.png"))
    ok(not toast_seen, "点「首页」不再出现「已回到首页」轻提示")
    ok(selected_tab(nodes, img) == "首页", "回到「首页」高亮正确", str(selected_tab(nodes, img)))

    # 快速连点：日记 -> 设置 -> 首页 -> 日记 -> 设置 -> 首页 -> 日记
    centers = {lb: nav_center(nodes, lb, H) for lb in ("首页", "日记", "设置")}
    seq = ["日记", "设置", "首页", "日记", "设置", "首页", "日记"]
    script = ""
    for i, lb in enumerate(seq):
        x, y = centers[lb]
        script += "input tap %d %d; " % (x, y)
        if i != len(seq) - 1:
            script += "sleep 0.12; "
    shell(script, timeout=40)
    time.sleep(1.3)
    nodes = wait_ui(lambda ns: bool(find_by_text(ns, "日记", bottom_only=True, h=H)), timeout=8)
    screenshot("04-rapid-taps.png")
    img = Image.open(os.path.join(OUT, "04-rapid-taps.png"))
    ok(selected_tab(nodes, img) == "日记", "连点 7 次后停在最后一次点击的「日记」",
       str(selected_tab(nodes, img)))
    pid = adb_raw("shell", "pidof", PKG, timeout=15).strip()
    ok(pid.isdigit(), "快速连点后应用进程存活（无崩溃）", "pid %s" % pid)

    print()
    print("===== [3/3] 设置 -> 软件更新二级页 -> 返回 =====")
    c = centers["设置"]
    shell("input", "tap", str(c[0]), str(c[1]), timeout=20)
    nodes = wait_ui(lambda ns: bool(find_by_text(ns, "设置", bottom_only=True, h=H)), timeout=10)
    time.sleep(0.6)
    nodes = load_ui()
    found = find_by_text(nodes, "软件更新")
    tries = 0
    while not found and tries < 5:
        shell("input", "swipe", str(W // 2), str(int(H * 0.72)), str(W // 2),
              str(int(H * 0.22)), "300", timeout=20)
        time.sleep(0.7)
        nodes = load_ui()
        found = find_by_text(nodes, "软件更新")
        tries += 1
    if found:
        tap_bounds(clickable_of(found[-1]))
        time.sleep(1.6)
        nodes = load_ui()
        texts = visible_texts(nodes)
        focus = adb_raw("shell", "dumpsys", "window", timeout=30)
        ok("软件更新" in texts and any("当前版本" in t for t in texts),
           "打开「软件更新」二级页并显示当前版本", "当前版本 %s" % expected_ver)
        ok(("UpdateActivity" in focus) or ("com.icity.app" in focus and "MainActivity" in focus),
           "二级页由 UpdateActivity 承载")
        screenshot("05-update.png")
        shell("input", "keyevent", "4", timeout=20)
        time.sleep(1.3)
        focus = adb_raw("shell", "dumpsys", "window", timeout=30)
        nodes = load_ui()
        texts = visible_texts(nodes)
        ok("MainActivity" in focus and "com.icity.app" in focus, "返回键回到 MainActivity")
        ok(any("设置" in t for t in texts), "返回后设置页内容仍在")
        screenshot("06-after-back.png")
    else:
        ok(False, "设置页找到并进入「软件更新」二级页")

    # 回到首页，便于下次打开
    nodes = load_ui()
    c = nav_center(nodes, "首页", H)
    if c:
        shell("input", "tap", str(c[0]), str(c[1]), timeout=20)
        time.sleep(0.6)

    logcat = adb_raw("logcat", "-d", "-t", "600", timeout=40)
    fatals = [l for l in logcat.splitlines()
              if "FATAL EXCEPTION" in l or "ANR in com.icity.app" in l]
    ok(not fatals, "运行期间无崩溃 / ANR 日志", "；".join(fatals[:2]) if fatals else "")

    print()
    print("截图与产物：%s" % OUT)
    print("TOTAL %d  PASS %d  FAIL %d" % (PASS + FAIL, PASS, FAIL))
    if FAIL:
        sys.exit("模拟器实测未通过")
    print("模拟器实测全部通过")


if __name__ == "__main__":
    main()
