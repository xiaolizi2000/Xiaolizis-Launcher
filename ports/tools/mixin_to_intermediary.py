import os, re, sys, io

TINY = {
 '1.20.1': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.20.1\loom.mappings.1_20_1.layered+hash.2198-v2\mappings.tiny',
 '1.20.4': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.20.4\loom.mappings.1_20_4.layered+hash.2198-v2\mappings.tiny',
 '1.21.1': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.21.1\loom.mappings.1_21_1.layered+hash.2198-v2\mappings.tiny',
 '1.21.11': r'C:\Users\Administrator\.gradle\caches\fabric-loom\1.21.11\loom.mappings.1_21_11.layered+hash.2198-v2\mappings.tiny',
}

def load_classes(path):
    named2inter = {}
    with open(path, 'r', encoding='utf-8', errors='replace') as f:
        header = f.readline().rstrip('\n').split('\t')
        for line in f:
            if not line.startswith('c\t'):
                continue
            parts = line.rstrip('\n').split('\t')
            # c <official> <intermediary> <named>
            if len(parts) >= 4:
                inter, named = parts[2], parts[3]
                if named and inter:
                    named2inter[named] = inter
    return named2inter

STR = re.compile(r'"((?:[^"\\]|\\.)*)"')
CLS = re.compile(r'(?:(?<![A-Za-z0-9_/$])|(?<=L))(net/minecraft/[A-Za-z0-9_/$]+)')

def transform_file(path, mapping, dry):
    with open(path, 'r', encoding='utf-8', errors='surrogateescape') as f:
        src = f.read()
    changes = []

    def repl_lit(m):
        lit = m.group(1)
        if 'net/minecraft/' not in lit:
            return m.group(0)

        def rc(cm):
            name = cm.group(1)
            tgt = mapping.get(name)
            if tgt and tgt != name:
                changes.append((name, tgt))
                return tgt
            return name

        new = CLS.sub(rc, lit)
        return '"' + new + '"'

    out = STR.sub(repl_lit, src)
    if changes and not dry:
        with open(path, 'w', encoding='utf-8', errors='surrogateescape') as f:
            f.write(out)
    return changes

def main():
    version = sys.argv[1]
    port_root = sys.argv[2]
    dry = ('--dry' in sys.argv)
    mapping = load_classes(TINY[version])
    roots = [os.path.join(port_root, 'src', 'main', 'java'),
             os.path.join(os.path.dirname(port_root.rstrip('\\')), 'fabric-120x-shared', 'src', 'main', 'java'),
             os.path.join(os.path.dirname(port_root.rstrip('\\')), 'fabric-shared', 'src', 'main', 'java')]
    total = 0
    for root in roots:
        if not os.path.isdir(root):
            continue
        for dirpath, _, files in os.walk(root):
            if 'mixin' not in dirpath.replace('\\', '/').lower():
                continue
            for fn in files:
                if not fn.endswith('.java'):
                    continue
                p = os.path.join(dirpath, fn)
                ch = transform_file(p, mapping, dry)
                if ch:
                    uniq = sorted(set(ch))
                    print(os.path.relpath(p, port_root), len(ch), 'refs ->', ', '.join(f'{a}=>{b}' for a, b in uniq[:6]) + (' ...' if len(uniq) > 6 else ''))
                    total += len(ch)
    print(('DRY RUN ' if dry else 'APPLIED ') + f'{total} class refs')

main()
