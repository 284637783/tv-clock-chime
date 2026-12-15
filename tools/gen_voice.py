#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""离线生成"中文报时"语音资源。

这台电视没有任何 TTS 引擎（pm query-services -> No services found），
所以语音由本机 Windows SAPI 的中文声音预先生成，随 APK 一起打包，
电视端用 MediaPlayer 直接播放 res/raw 里的 WAV，完全不依赖电视能力。

用法:
    python tools/gen_voice.py            # 生成全部 85 个片段
    python tools/gen_voice.py --sample   # 只生成几个样本用于试听/检查
"""

import os
import shutil
import struct
import subprocess
import sys

import numpy as np
from scipy import signal

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
T_ROOT = 'T:\\'                      # subst 映射后的 ASCII 路径
RAW_DIR = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'raw')
WORK_DIR = os.path.join(T_ROOT, 'build', 'voice')
LIST_PATH = os.path.join(WORK_DIR, 'lines.txt')
OUT_DIR = os.path.join(WORK_DIR, 'wav')

TARGET_RATE = 16000                  # 中文 SAPI 声音的原生采样率
HEAD_PAD_MS = 60                     # 保留的起始静音，防止吃掉起音
TAIL_PAD_MS = 140                    # 保留的结尾余音，听感更自然

CN = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九']


def num2cn(n):
    """0-59 的整数转中文读法。"""
    if n < 10:
        return CN[n]
    if n < 20:
        return '十' + (CN[n % 10] if n % 10 else '')
    return CN[n // 10] + '十' + (CN[n % 10] if n % 10 else '')


def build_records(sample=False):
    """返回 [(资源名, 朗读文本), ...]"""
    records = [('now', '现在')]
    for h in range(24):
        records.append(('h%02d' % h, num2cn(h) + '点'))
    if sample:
        for m in (0, 5, 30, 59):
            records.append(('m%02d' % m, '整' if m == 0 else num2cn(m) + '分'))
    else:
        for m in range(60):
            records.append(('m%02d' % m, '整' if m == 0 else num2cn(m) + '分'))
    return records


def wav_info(path):
    """解析 WAV 头，返回 (采样率, 声道, 位深, 时长毫秒)。"""
    with open(path, 'rb') as f:
        data = f.read(64)
        if len(data) < 44 or data[0:4] != b'RIFF' or data[8:12] != b'WAVE':
            return None
        pos = 12
        rate = channels = bits = 0
        while pos + 8 <= len(data):
            cid = data[pos:pos + 4]
            size = struct.unpack('<I', data[pos + 4:pos + 8])[0]
            body = pos + 8
            if cid == b'fmt ':
                fmt = data[body:body + 16]
                channels = struct.unpack('<H', fmt[2:4])[0]
                rate = struct.unpack('<I', fmt[4:8])[0]
                bits = struct.unpack('<H', fmt[14:16])[0]
            elif cid == b'data':
                if rate:
                    ms = int(size / float(rate * channels * (bits / 8)) * 1000)
                    return (rate, channels, bits, ms)
            pos = body + size + (size & 1)
        return None


def trim_and_resample(src, dst):
    """裁掉 SAPI 输出里的大段静音，并降采样到 16 kHz（中文声音的原生采样率）。

    返回 (采样率, 声道, 位深, 时长毫秒)，失败返回 None。
    """
    import wave
    with wave.open(src, 'rb') as w:
        rate = w.getframerate()
        channels = w.getnchannels()
        bits = w.getsampwidth() * 8
        frames = w.readframes(w.getnframes())
    if bits != 16 or channels != 1:
        return None
    x = np.frombuffer(frames, dtype=np.int16).astype(np.float32)
    if x.size == 0:
        return None

    peak = float(np.max(np.abs(x)))
    thr = max(300.0, peak * 0.02)
    idx = np.where(np.abs(x) > thr)[0]
    if idx.size == 0:
        return None
    head = max(0, int(idx[0]) - int(rate * HEAD_PAD_MS / 1000.0))
    tail = min(x.size, int(idx[-1]) + int(rate * TAIL_PAD_MS / 1000.0))
    x = x[head:tail]

    if rate != TARGET_RATE:
        g = np.gcd(rate, TARGET_RATE)
        x = signal.resample_poly(x, TARGET_RATE // g, rate // g)

    pcm = np.clip(x, -32768, 32767).astype(np.int16)
    with wave.open(dst, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(TARGET_RATE)
        w.writeframes(pcm.tobytes())
    ms = int(len(pcm) / float(TARGET_RATE) * 1000)
    return (TARGET_RATE, 1, 16, ms)


def main():
    sample = '--sample' in sys.argv
    records = build_records(sample)

    os.makedirs(WORK_DIR, exist_ok=True)
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(RAW_DIR, exist_ok=True)

    with open(LIST_PATH, 'w', encoding='utf-8') as f:
        for name, text in records:
            f.write('%s|%s\n' % (name, text))
    print('list -> %s (%d records)' % (LIST_PATH, len(records)))

    script = os.path.join(T_ROOT, 'tools', 'synth_tts.ps1')
    cmd = ['powershell', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', script,
           '-ListPath', LIST_PATH, '-OutDir', OUT_DIR]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8', errors='replace')
    if proc.returncode != 0:
        print('synth failed:', proc.returncode)
        print(proc.stdout[-2000:])
        print(proc.stderr[-2000:])
        return 1

    total = 0
    bad = []
    sizes = []
    for name, _text in records:
        src = os.path.join(OUT_DIR, name + '.wav')
        if not os.path.exists(src):
            bad.append(name + ' (missing)')
            continue
        dst = os.path.join(RAW_DIR, name + '.wav')
        info = trim_and_resample(src, dst)
        if not info:
            bad.append(name + ' (bad wav)')
            continue
        rate, channels, bits, ms = info
        sizes.append(os.path.getsize(dst))
        total += 1
        if name in ('now', 'h00', 'h10', 'h23', 'm00', 'm30', 'm59'):
            print('  %-6s %d Hz / %dch / %dbit / %d ms / %.1f KB'
                  % (name, rate, channels, bits, ms, os.path.getsize(dst) / 1024.0))

    print('generated %d/%d files' % (total, len(records)))
    if sizes:
        print('total raw size: %.2f MB (avg %.1f KB)' % (sum(sizes) / 1048576.0,
                                                        sum(sizes) / float(len(sizes)) / 1024.0))
    if bad:
        print('FAILED: ' + ', '.join(bad))
        return 1
    print('OK -> %s' % RAW_DIR)
    return 0


if __name__ == '__main__':
    sys.exit(main())
