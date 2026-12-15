# -*- coding: utf-8 -*-
"""把 classes.dex 注入 aapt2 生成的 base.apk，保持原有条目的压缩方式。"""
import sys
import zipfile

apk_in, dex_file, apk_out = sys.argv[1], sys.argv[2], sys.argv[3]

with open(dex_file, 'rb') as f:
    dex = f.read()

with zipfile.ZipFile(apk_in, 'r') as zin:
    names = zin.namelist()
    if 'classes.dex' in names:
        raise SystemExit('classes.dex already present in ' + apk_in)
    with zipfile.ZipFile(apk_out, 'w') as zout:
        for item in zin.infolist():
            data = zin.read(item.filename)
            zi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            zi.compress_type = item.compress_type
            zi.external_attr = item.external_attr
            zi.create_system = item.create_system
            zi.internal_attr = item.internal_attr
            zout.writestr(zi, data)
        zi = zipfile.ZipInfo('classes.dex', date_time=(2024, 1, 1, 0, 0, 0))
        zi.compress_type = zipfile.ZIP_DEFLATED
        zi.external_attr = 0
        zout.writestr(zi, dex)

print('injected classes.dex -> ' + apk_out)
