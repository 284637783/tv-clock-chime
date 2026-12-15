import re, zipfile, sys
apk = r"T:\dist\tvclock-v1.0.apk"
with zipfile.ZipFile(apk) as z:
    dex = z.read("classes.dex")
names = sorted(set(re.findall(rb"Lcom/tvclock/chime/[A-Za-z$]+;", dex)))
print("classes in dex:")
for n in names:
    print("  ", n.decode())
print("dex bytes:", len(dex))
