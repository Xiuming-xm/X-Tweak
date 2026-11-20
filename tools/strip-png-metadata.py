#!/usr/bin/env python3
"""去掉资源里 PNG 的元数据块 —— 像素一个字节都不动。

## 为什么需要这个

2026-10-26 实测：`assets/xtweak/textures/trims/items/**` 那 72 张 16×16 的贴图，
每张 4.4 KB —— 而它们真正的图像数据（IDAT）只有 **64 字节**。剩下 4.3 KB 全是
图像编辑器写进去的元数据：

    iTXt 3669 字节   ← 大头（编辑器 / 导出工具的文本块）
    iCCP  388 字节   ← ICC 色彩配置
    zTXt  196 字节
    bKGD / pHYs / tIME  各几个字节

Minecraft 只读 IHDR / PLTE / tRNS / IDAT / IEND，其余一律不看。而 jar 里的 PNG
**已经是被 deflate 压过的**，外面再包一层 zip 压不动，所以这 4.3 KB 是原样进包的。

全仓 97 张 PNG：347 KB → 46 KB，jar 直接小 300 KB（约 14%），画面上没有任何区别。

## 用法

    python tools/strip-png-metadata.py [--dry-run] [目录…]

默认目录是 `fabric/src/main/resources`。脚本是**幂等**的：已经干净的图会被跳过，
所以可以随时重跑。重新从编辑器导出贴图之后再跑一次即可。

## 保留哪些块

`IHDR` `PLTE` `tRNS` `IDAT` `IEND` —— 这五个是「像素 + 透明度 + 尺寸」的全部信息，
其余（`iTXt` `zTXt` `iCCP` `bKGD` `pHYs` `tIME` `sRGB` `gAMA` `cHRM` `eXIf`）
都是描述性元数据。块内容（含 CRC）**整段照抄**，所以不重算 CRC、不重编码像素。
"""

import os
import struct
import sys

# 像素信息所必需的块；其余一律丢弃
KEEP = {b"IHDR", b"PLTE", b"tRNS", b"IDAT", b"IEND"}

SIGNATURE = b"\x89PNG\r\n\x1a\n"


def strip(data: bytes) -> bytes:
    """返回去掉元数据块后的 PNG；不是合法 PNG 时抛 ValueError。"""
    if data[:8] != SIGNATURE:
        raise ValueError("不是 PNG")

    out = bytearray(SIGNATURE)
    pos = 8

    while pos + 8 <= len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        kind = data[pos + 4:pos + 8]
        end = pos + 12 + length

        if end > len(data):
            raise ValueError("块越界（文件被截断？）")

        if kind in KEEP:
            out += data[pos:end]

        if kind == b"IEND":
            return bytes(out)

        pos = end

    raise ValueError("没有 IEND")


def main(argv):
    dry_run = "--dry-run" in argv
    roots = [a for a in argv if not a.startswith("--")] or ["fabric/src/main/resources"]

    before = 0
    after = 0
    touched = 0
    skipped = 0

    for root in roots:
        for dirpath, _dirnames, filenames in os.walk(root):
            for name in filenames:
                if name.lower().endswith(".png") is False:
                    continue

                path = os.path.join(dirpath, name)
                data = open(path, "rb").read()

                try:
                    clean = strip(data)
                except ValueError as error:
                    print(f"[跳过] {path}: {error}")
                    skipped += 1
                    continue

                before += len(data)
                after += len(clean)

                if len(clean) == len(data):
                    continue

                touched += 1
                print(f"{len(data) - len(clean):>7} 字节  {path}")

                if dry_run is False:
                    # 用 "wb" 原地写：块内容整段照抄，像素不变
                    with open(path, "wb") as handle:
                        handle.write(clean)

    print()
    print(f"{'[试运行] ' if dry_run else ''}改了 {touched} 张，跳过 {skipped} 张")
    print(f"合计 {before} → {after} 字节（省 {before - after}）")

    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
