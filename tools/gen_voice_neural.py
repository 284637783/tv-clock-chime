#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""用神经 TTS 生成"中文报时"语音资源（高质量，体积小）。

电视本身没有 TTS 引擎，语音必须随 APK 一起打包。
本脚本通过 mcode-tools 的 batch_text_to_audio 批量生成 MP3：
    now.mp3   现在
    h00..h23  零点…二十三点
    m00..m59  整、一分…五十九分
播"现在十点三十分" = now + h10 + m30 三段首尾相接。

离线兜底方案见 tools/gen_voice.py（Windows SAPI 中文声音，WAV 格式）。

用法:
    python tools/gen_voice_neural.py
"""

import json
import os
import subprocess
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
RAW_DIR = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'raw')
WORK_DIR = os.path.join(ROOT, 'build', 'voice_neural')

VOICE_ID = 'female-shaonv'
SPEED = 0.95

CN = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九']


def num2cn(n):
    if n < 10:
        return CN[n]
    if n < 20:
        return '十' + (CN[n % 10] if n % 10 else '')
    return CN[n // 10] + '十' + (CN[n % 10] if n % 10 else '')


def build_records():
    records = [('now', '现在时间')]
    # 24 小时制的小时：零点…二十三点
    for h in range(24):
        records.append(('h%02d' % h, num2cn(h) + '点'))
    # 12 小时制的小时：一点…十二点
    for h in range(1, 13):
        records.append(('h12_%02d' % h, num2cn(h) + '点'))
    # 12 小时制的时段词
    records.append(('am', '上午'))
    records.append(('pm', '下午'))
    records.append(('night', '晚上'))
    # 分钟：整、一分…五十九分
    for m in range(60):
        records.append(('m%02d' % m, '整' if m == 0 else num2cn(m) + '分'))
    return records


def parse_json(text):
    """从命令输出里取出 JSON（有些命令输出是多行格式）。"""
    text = text.strip()
    try:
        return json.loads(text)
    except ValueError:
        start = text.find('{')
        end = text.rfind('}')
        if start >= 0 and end > start:
            return json.loads(text[start:end + 1])
        raise


def run(cmd):
    p = subprocess.run(cmd, capture_output=True, text=True,
                       encoding='utf-8', errors='replace')
    return p.returncode, p.stdout, p.stderr


def call_tts(batch):
    """batch: [(name, text)] -> {name: node_id}"""
    reqs = [{'text': text, 'voice_id': VOICE_ID, 'speed': SPEED,
             'output_file': name + '.mp3'} for name, text in batch]
    args_path = os.path.join(WORK_DIR, 'tts_args.json')
    with open(args_path, 'w', encoding='utf-8') as f:
        json.dump({'requests': reqs}, f, ensure_ascii=False)
    rc, out, err = run(['cmd', '/c', 'mcode-tools', 'connector', 'call',
                         'connector__matrix__batch_text_to_audio',
                         '--args-file', args_path])
    if rc != 0:
        raise RuntimeError('tts call failed rc=%d %s %s' % (rc, out[-500:], err[-500:]))
    data = parse_json(out)
    if data.get('code') != 0:
        raise RuntimeError('tts error: %s' % out[-500:])
    items = data.get('success_items') or []
    if len(items) != len(batch):
        raise RuntimeError('expected %d items, got %d: %s'
                           % (len(batch), len(items), json.dumps(data.get('failed_items'), ensure_ascii=False)))
    return dict(zip([name for name, _ in batch], [it['node_id'] for it in items]))


def download(node_id, dst):
    rc, out, err = run(['cmd', '/c', 'mcode-tools', 'get_asset_url', node_id])
    if rc != 0:
        raise RuntimeError('get_asset_url failed: %s %s' % (out[-300:], err[-300:]))
    url = parse_json(out)['download_url']
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
    with urllib.request.urlopen(req, timeout=120) as resp, open(dst, 'wb') as f:
        f.write(resp.read())


def main():
    os.makedirs(WORK_DIR, exist_ok=True)
    os.makedirs(RAW_DIR, exist_ok=True)
    records = build_records()
    done = {}
    for i in range(0, len(records), 10):
        batch = records[i:i + 10]
        mapping = call_tts(batch)
        for name, text in batch:
            node = mapping[name]
            dst = os.path.join(RAW_DIR, name + '.mp3')
            download(node, dst)
            size = os.path.getsize(dst)
            if size < 2000:
                raise RuntimeError('%s too small: %d bytes' % (name, size))
            done[name] = size
        print('batch %d/%d done (%d files)' % (i // 10 + 1, (len(records) + 9) // 10, len(done)))

    total = sum(done.values())
    print('generated %d files, total %.2f MB (avg %.1f KB)'
          % (len(done), total / 1048576.0, total / float(len(done)) / 1024.0))
    missing = [n for n, _ in records if n not in done]
    if missing:
        print('MISSING: %s' % missing)
        return 1
    print('OK -> %s' % RAW_DIR)
    return 0


if __name__ == '__main__':
    sys.exit(main())

