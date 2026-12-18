"""把 mixin 注解里的成员引用改写成 intermediary（运行时）命名。

用法:
  python mixin_norm2.py <versionKey> <portDir> [--dry]

versionKey: 1.20.1 / 1.20.4 / 1.21.1 / 1.21.11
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
        self.n2i_cls, self.i2n_cls, self.n2o_cls, self.o2n_cls = {}, {}, {}, {}
        self.m_by_cls = defaultdict(dict)   # official cls -> {(named, official desc): inter}
        self.f_by_cls = defaultdict(dict)
        self.m_global = defaultdict(set)    # (named, official desc) -> set(inter)
        self.f_global = defaultdict(set)    # named -> set(inter)
        cur = None
        with open(path, encoding='utf-8', errors='replace') as f:
            f.readline()
            for line in f:
                p = line.strip('\n').lstrip('\t').split('\t')
                if not p:
                    continue
                if p[0] == 'c' and len(p) >= 4:
                    cur = p[1]
                    official, inter, named = p[1], p[2], p[3]
                    self.n2i_cls[named] = inter
                    self.i2n_cls[inter] = named
                    self.n2o_cls[named] = official
                    self.o2n_cls[official] = named
                elif p[0] == 'm' and len(p) >= 5 and cur:
                    desc, inter, named = p[1], p[3], p[4]
                    self.m_by_cls[cur][(named, desc)] = inter
                    self.m_global[(named, desc)].add(inter)
                elif p[0] == 'f' and len(p) >= 5 and cur:
                    desc, inter, named = p[1], p[3], p[4]
                    self.f_by_cls[cur][(named, desc)] = inter
                    self.f_global[named].add(inter)

    def d2o(self, desc):
        return re.sub(r'L([A-Za-z0-9_/$]+);', lambda m: 'L' + self.n2o_cls.get(m.group(1), m.group(1)) + ';', desc)

    def d2i(self, desc):
        return re.sub(r'L([A-Za-z0-9_/$]+);', lambda m: 'L' + self.n2i_cls.get(m.group(1), m.group(1)) + ';', desc)

    def method(self, owner_named, name, desc):
        odesc = self.d2o(desc)
        if owner_named:
            o = self.n2o_cls.get(owner_named)
            if o and (name, odesc) in self.m_by_cls.get(o, {}):
                return self.m_by_cls[o][(name, odesc)]
        s = self.m_global.get((name, odesc))
        return next(iter(s)) if s and len(s) == 1 else None

    def field(self, owner_named, name):
        if owner_named:
            o = self.n2o_cls.get(owner_named)
            cands = [v for (n, d), v in self.f_by_cls.get(o, {}).items() if n == name]
            if len(set(cands)) == 1:
                return cands[0]
        s = self.f_global.get(name)
        return next(iter(s)) if s and len(s) == 1 else None


REF = re.compile(r'^(?:(L)([A-Za-z0-9_/$]+);)?([A-Za-z0-9_$<>]+)(\(([^)]*)\)(.*))?$')


def norm_ref(ref, mp, owner):
    m = REF.match(ref.strip())
    if not m:
        return ref, None
    _l, own, name, has_args, args, ret = m.groups()
    owner_named = own.replace('/', '.') if own else owner
    if has_args is not None:
        desc = '(' + args + ')' + ret
        new_name = mp.method(owner_named, name, desc)
        if new_name is None:
            return ref, ('miss-method', owner_named, name, desc)
        new_desc = mp.d2i(desc)
        if own:
            return 'L' + mp.n2i_cls.get(own, own) + ';' + new_name + new_desc, ('ok', name, new_name)
        return new_name + new_desc, ('ok', name, new_name)
    else:
        new_name = mp.field(owner_named, name)
        if new_name is None:
            o = mp.n2o_cls.get(owner_named)
            cands = {v for (n, d), v in mp.m_by_cls.get(o, {}).items() if n == name}
            if len(cands) == 1:
                new_name = next(iter(cands))
        if new_name is None:
            return ref, ('miss-plain', owner_named, name, '')
        if own:
            return 'L' + mp.n2i_cls.get(own, own) + ';' + new_name, ('ok', name, new_name)
        return new_name, ('ok', name, new_name)


ANNOT = re.compile(r'(method|field|target)\s*=\s*"([^"]*)"')
MIXIN = re.compile(r'@Mixin\(([^)]*)\)')
IMPORT = re.compile(r'import\s+net\.minecraft\.([A-Za-z0-9_.]+);')


def owner_of(src):
    imports = {'net.minecraft.' + p: 'net/minecraft/' + p.replace('.', '/') for p in IMPORT.findall(src)}
    m = MIXIN.search(src)
    if not m:
        return None
    arg = m.group(1).split(',')[0].strip()
    arg = re.sub(r'\.class$', '', arg)
    if arg in imports:
        return imports[arg]
    for k in imports:
        if k.endswith('.' + arg):
            return imports[k]
    return arg.replace('.', '/')


def process_file(path, mp, dry, report):
    src = open(path, encoding='utf-8', errors='surrogateescape').read()
    owner = owner_of(src)
    changed = []

    def repl(m):
        key, val = m.group(1), m.group(2)
        new, info = norm_ref(val, mp, owner)
        if info and info[0].startswith('miss'):
            report.append((os.path.basename(path), val, info))
            return m.group(0)
        if new != val:
            changed.append((val, new))
        return f'{key} = "{new}"'

    out = ANNOT.sub(repl, src)
    if changed and not dry:
        open(path, 'w', encoding='utf-8', errors='surrogateescape').write(out)
    return changed


def main():
    version, port = sys.argv[1], sys.argv[2]
    dry = '--dry' in sys.argv
    mp = Mappings(TINY[version])
    dirs = [os.path.join(port, 'src', 'main', 'java')]
    bg = os.path.join(port, 'build.gradle')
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
                if not fn.endswith('.java'):
                    continue
                p = os.path.join(dp, fn)
                for a, b in process_file(p, mp, dry, report):
                    print(f'  {os.path.relpath(p, port)}: {a}  ->  {b}')
                    total += 1
    print(('DRY ' if dry else 'APPLIED ') + f'{total} refs')
    if report:
        print('--- 未能解析（保持原样）---')
        for r in report:
            print('  ', r)


if __name__ == '__main__':
    main()


