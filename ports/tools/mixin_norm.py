"""把 mixin 注解里的成员引用改写成 intermediary（运行时）命名。

用法:
  python mixin_norm.py <versionKey> <portDir> [--dry]

versionKey: 1.20.1 / 1.20.4 / 1.21.1 / 1.21.11
只处理 portDir 下（含 build.gradle 里 ../ 共享源）mixin 包内的 java 文件。
"""
import os, re, sys
from collections import defaultdict

TINY = {
    '1.20.1': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.20.1\loom.mappings.1_20_1.layered+hash.2198-v2\mappings.tiny',
    '1.20.4': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.20.4\loom.mappings.1_20_4.layered+hash.2198-v2\mappings.tiny',
    '1.21.1': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.21.1\loom.mappings.1_21_1.layered+hash.2198-v2\mappings.tiny',
    '1.21.11': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.21.11\loom.mappings.1_21_11.layered+hash.2198-v2\mappings.tiny',
}

class Mappings:
    def __init__(self, path):
        self.n2i_cls = {}
        self.i2n_cls = {}
        self.n2o_cls = {}
        self.o2n_cls = {}
        self.methods_by_name = defaultdict(set)     # named name -> set of inter names
        self.methods_by_key = defaultdict(set)      # (named name, desc official) -> inter names
        self.fields_by_name = defaultdict(set)
        self.fields_by_key = defaultdict(set)
        cur_cls = None
        with open(path, encoding='utf-8', errors='replace') as f:
            f.readline()
            for line in f:
                parts = line.rstrip('\n').split('\t')
                if not parts:
                    continue
                tag = parts[0]
                if tag == 'c' and len(parts) >= 4:
                    official, inter, named = parts[1], parts[2], parts[3]
                    if inter and named:
                        self.n2i_cls[named] = inter
                        self.i2n_cls[inter] = named
                    if official and named:
                        self.n2o_cls[named] = official
                        self.o2n_cls[official] = named
                elif tag == 'm' and len(parts) >= 5:
                    desc, official, inter, named = parts[1], parts[2], parts[3], parts[4]
                    if named and inter:
                        self.methods_by_name[named].add(inter)
                        self.methods_by_key[(named, desc)].add(inter)
                elif tag == 'f' and len(parts) >= 5:
                    desc, official, inter, named = parts[1], parts[2], parts[3], parts[4]
                    if named and inter:
                        self.fields_by_name[named].add(inter)
                        self.fields_by_key[(named, desc)].add(inter)

    def desc_named_to_official(self, desc):
        def rc(m):
            cls = m.group(1)
            return 'L' + self.n2o_cls.get(cls, cls) + ';'
        return re.sub(r'L([A-Za-z0-9_/$]+);', rc, desc)

    def desc_named_to_inter(self, desc):
        def rc(m):
            cls = m.group(1)
            return 'L' + self.n2i_cls.get(cls, cls) + ';'
        return re.sub(r'L([A-Za-z0-9_/$]+);', rc, desc)

    def method(self, name, desc):
        if desc is None:
            s = self.methods_by_name.get(name)
            return next(iter(s)) if s and len(s) == 1 else None
        odesc = self.desc_named_to_official(desc)
        s = self.methods_by_key.get((name, odesc))
        if s and len(s) == 1:
            return next(iter(s))
        return None

    def field(self, name):
        s = self.fields_by_name.get(name)
        return next(iter(s)) if s and len(s) == 1 else None


REF = re.compile(r'^(?:(L)([A-Za-z0-9_/$]+);)?([A-Za-z0-9_$<>]+)(\(([^)]*)\)(.*))?$')

def norm_ref(ref, mp):
    m = REF.match(ref.strip())
    if not m:
        return ref, None
    self_cls, owner, name, has_args, args, ret = m.groups()
    if has_args:
        desc = '(' + args + ')' + ret
        new_name = mp.method(name, desc)
        if new_name is None:
            new_name = name if name.startswith(('method_', 'field_')) else None
        if new_name is None:
            return ref, ('miss-method', name, desc)
        new_desc = mp.desc_named_to_inter(desc)
        if owner:
            return 'L' + mp.n2i_cls.get(owner, owner) + ';' + new_name + new_desc, ('ok', name, new_name)
        return new_name + new_desc, ('ok', name, new_name)
    else:
        new_name = mp.field(name) or mp.method(name, None)
        if new_name is None:
            new_name = name if name.startswith(('method_', 'field_')) else None
        if new_name is None:
            return ref, ('miss-plain', name, '')
        if owner:
            return 'L' + mp.n2i_cls.get(owner, owner) + ';' + new_name, ('ok', name, new_name)
        return new_name, ('ok', name, new_name)

ANNOT = re.compile(r'(method|field|target|value)\s*=\s*"([^"]*)"')

def process_file(path, mp, dry, report):
    src = open(path, encoding='utf-8', errors='surrogateescape').read()
    changed = []
    def repl(m):
        key, val = m.group(1), m.group(2)
        if 'net/minecraft' not in val and not re.search(r'[A-Za-z]', val):
            return m.group(0)
        if key == 'value' and ('/' in val or val.startswith('L')):
            pass
        if '(' not in val and '/' not in val:
            # 纯名字，可能是 @At(value="HEAD") 之类
            if val.upper() in ('HEAD', 'RETURN', 'TAIL', 'INVOKE', 'FIELD', 'NEW', 'CONSTANT', 'JUMP'):
                return m.group(0)
        new, info = norm_ref(val, mp)
        if info and info[0].startswith('miss'):
            report.append((os.path.basename(path), val, info))
            return m.group(0)
        if new != val:
            changed.append((val, new))
        return f'{key} = "{new}"'
    out = ANNOT.sub(repl, src)
    # remap = false -> 保留（我们全部走 intermediary）
    if changed and not dry:
        open(path, 'w', encoding='utf-8', errors='surrogateescape').write(out)
    return changed

def main():
    version, port = sys.argv[1], sys.argv[2]
    dry = '--dry' in sys.argv
    mp = Mappings(TINY[version])
    bg = os.path.join(port, 'build.gradle')
    dirs = [os.path.join(port, 'src', 'main', 'java')]
    if os.path.exists(bg):
        txt = open(bg, encoding='utf-8', errors='replace').read()
        for m in re.finditer(r"'(\.\./[^']+)'", txt):
            dirs.append(os.path.normpath(os.path.join(port, m.group(1), 'src', 'main', 'java')))
    report, total = [], 0
    for d in dirs:
        if not os.path.isdir(d):
            continue
        for dp, _, fs in os.walk(d):
            if 'mixin' not in dp.replace('\\', '/').lower():
                continue
            for fn in fs:
                if fn.endswith('.java'):
                    p = os.path.join(dp, fn)
                    ch = process_file(p, mp, dry, report)
                    for a, b in ch:
                        print(f'  {os.path.relpath(p, port)}: {a}  ->  {b}')
                        total += 1
    print(('DRY ' if dry else 'APPLIED ') + f'{total} refs')
    if report:
        print('--- 未能解析（保持原样）---')
        for r in report:
            print('  ', r)

main()
