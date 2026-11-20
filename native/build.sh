#!/usr/bin/env bash
#
# 重新编译种子地图的原生库（Windows x86_64）。
#
# 为什么要自己编而不是用现成的 cubiomes 二进制：
#   - 上游发布的是全平台全家桶，单个 Windows dll 就 2.4 MB（含 414 KB 符号表）；
#   - 我们只需要 4 个函数（群系、结构落点、要塞、版本表），链接期 gc 能剔掉一大半；
#   - 群系查找表只留 1.21.5 ~ 1.21.11 那一张，又省 800 KB。
#
# 产物：fabric/src/main/resources/xtweak/native/xtweak_seedmap.dll
#       （约 598 KB；打进 jar 后 deflate 到约 391 KB）
#
# 依赖：MinGW-w64 gcc（含 strip）+ 任意 JDK 的 include 目录（只要 jni.h）。
#       测试环境：gcc 16.2.0 (MinGW-W64 x86_64-ucrt-posix-seh) + zulu25。
#
# 用法：bash native/build.sh
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
CUBIOMES="$ROOT/third_party/cubiomes"
OUT_DIR="$ROOT/fabric/src/main/resources/xtweak/native"

# jni.h 所在 JDK：优先用工程约定的 JDK 25，找不到就退回 JAVA_HOME / PATH 里的 javac。
JDK="${XWEAK_JDK:-}"
if [ -z "$JDK" ]; then
    for cand in "E:/Games/Minecraft/Library/JDK/zulu25" "$HOME/.workbuddy-ai/binaries/java/current"; do
        if [ -f "$cand/include/jni.h" ]; then JDK="$cand"; break; fi
    done
fi
if [ -z "$JDK" ] || [ ! -f "$JDK/include/jni.h" ]; then
    echo "找不到 jni.h。请设置 XWEAK_JDK 指向 JDK 根目录。" >&2
    exit 1
fi

mkdir -p "$OUT_DIR"

CFLAGS=(
    -O2 -DNDEBUG -D_WIN32
    # 每个函数 / 变量独立成段，配合 --gc-sections 把没用到的代码整段丢掉。
    # finders.c 里几十个结构生成器的完整实现全靠这个才不会进产物。
    -ffunction-sections -fdata-sections
    -fno-asynchronous-unwind-tables
    -I"$CUBIOMES"
    -I"$JDK/include" -I"$JDK/include/win32"
)

echo "编译中（JDK: $JDK）..."

gcc "${CFLAGS[@]}" -shared \
    -o "$OUT_DIR/xtweak_seedmap.dll" \
    "$HERE/src/xtweak_seedmap.c" \
    "$CUBIOMES"/*.c \
    "$CUBIOMES"/features/*.c \
    -static-libgcc -static \
    -Wl,--gc-sections

# 剥符号：MinGW 默认会把整张 COFF 符号表留在文件尾部（上游那个 dll 里是 414 KB 明文符号，
# 运行期完全用不到）。--strip-all 之后 dll 从 1.4 MB 降到 598 KB。
strip --strip-all "$OUT_DIR/xtweak_seedmap.dll"

echo "完成：$OUT_DIR/xtweak_seedmap.dll"
ls -la "$OUT_DIR/xtweak_seedmap.dll"
