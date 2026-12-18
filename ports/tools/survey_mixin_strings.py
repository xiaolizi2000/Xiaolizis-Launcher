import os, re, json, glob

root = r'C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports'
STR = re.compile(r'"((?:[^"\\]|\\.)*)"')
NAMED_CLS = re.compile(r'net/minecraft/(?!class_)[A-Za-z0-9_/$]+')
INTER_M = re.compile(r'\b(method|field)_\d+\b')

for port in sorted(os.listdir(root)):
    pdir = os.path.join(root, port)
    if not os.path.isdir(pdir) or 'fabric' not in port:
        continue
    jars = glob.glob(os.path.join(root, 'dist', f'*mc{port.replace("-fabric","")}*fabric*.jar'))
    # scan java sources belonging to this port (port dir + shared dirs it references)
    bg = os.path.join(pdir, 'build.gradle')
    dirs = [os.path.join(pdir, 'src', 'main', 'java')]
    if os.path.exists(bg):
        txt = open(bg, encoding='utf-8', errors='replace').read()
        for m in re.finditer(r"'(\.\./[^']+)'", txt):
            rel = m.group(1).replace('/', os.sep)
            dirs.append(os.path.normpath(os.path.join(pdir, rel, 'src', 'main', 'java')))
    bad = []
    total = 0
    for d in dirs:
        if not os.path.isdir(d):
            continue
        for dp, _, fs in os.walk(d):
            if 'mixin' not in dp.replace('\\', '/').lower():
                continue
            for fn in fs:
                if not fn.endswith('.java'):
                    continue
                p = os.path.join(dp, fn)
                txt = open(p, encoding='utf-8', errors='surrogateescape').read()
                for m in STR.finditer(txt):
                    lit = m.group(1)
                    if 'net/minecraft/' not in lit:
                        continue
                    total += 1
                    if NAMED_CLS.search(lit) and (INTER_M.search(lit) or 'remap' in txt):
                        bad.append((os.path.relpath(p, pdir), lit[:110]))
    print(f'== {port}: 字符串含 net/minecraft {total} 条, 混用可疑 {len(bad)} 条')
    for b in bad[:6]:
        print('   ', b[0], '|', b[1])

