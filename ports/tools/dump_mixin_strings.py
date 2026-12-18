import os, re, sys

root = r'C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports'
STR = re.compile(r'"((?:[^"\\]|\\.)*)"')

ports = [p for p in sorted(os.listdir(root)) if os.path.isdir(os.path.join(root, p)) and 'fabric' in p and p != 'fabric-shared']

for port in ports:
    pdir = os.path.join(root, port)
    bg = os.path.join(pdir, 'build.gradle')
    dirs = [os.path.join(pdir, 'src', 'main', 'java')]
    if os.path.exists(bg):
        txt = open(bg, encoding='utf-8', errors='replace').read()
        for m in re.finditer(r"'(\.\./[^']+)'", txt):
            rel = m.group(1).replace('/', os.sep)
            dirs.append(os.path.normpath(os.path.join(pdir, rel, 'src', 'main', 'java')))
    print('=' * 20, port)
    seen = set()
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
                    # 只挑像成员引用的字符串
                    if '(' in lit and lit.endswith((')I', ')V', ')Z', ')D', ')F', ')J', ')L', ')', ')Ljava/lang/String;')):
                        if lit in seen:
                            continue
                        seen.add(lit)
                        print(f'  [{os.path.basename(p)}] {lit}')
