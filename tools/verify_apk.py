# -*- coding: utf-8 -*-
"""检查 APK 结构：条目压缩方式、resources.arsc 是否未压缩且 4 字节对齐、dex 是否存在。"""
import sys
import zipfile

apk = sys.argv[1]
with zipfile.ZipFile(apk, 'r') as z:
    infos = z.infolist()
    names = [i.filename for i in infos]
    print('entries:', len(names))
    print('has classes.dex:', 'classes.dex' in names)
    print('has resources.arsc:', 'resources.arsc' in names)
    print('has AndroidManifest.xml:', 'AndroidManifest.xml' in names)
    for i in infos:
        if i.filename in ('resources.arsc', 'classes.dex'):
            method = 'STORED' if i.compress_type == zipfile.ZIP_STORED else 'DEFLATED'
            print('  %-18s %-8s hdr_offset=%d data_offset=%d align4=%s'
                  % (i.filename, method, i.header_offset, i.header_offset + 30 + len(i.filename) + len(i.extra),
                     'n/a' if i.compress_type == zipfile.ZIP_DEFLATED
                     else ((i.header_offset + 30 + len(i.filename) + len(i.extra)) % 4 == 0)))
    for i in infos:
        if i.filename.endswith('.arsc') and i.compress_type != zipfile.ZIP_STORED:
            print('ERROR: resources.arsc must be uncompressed')
            sys.exit(1)
print('APK_STRUCTURE_OK')
