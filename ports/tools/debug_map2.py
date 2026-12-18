import importlib.util

spec = importlib.util.spec_from_file_location("mn", r"C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports\tools\mixin_norm2.py")
mn = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mn)

mp = mn.Mappings(mn.TINY['1.20.1'])

# 检查若干 intermediary 名字在 1.20.1 里是否存在，并列出可能的候选
def show(owner, name):
    o = mp.n2o_cls.get(owner)
    print(f'--- {owner} -> {o} : {name}')
    hits = [(k, v) for k, v in mp.m_by_cls.get(o, {}).items() if v == name or k[0] == name]
    for k, v in hits:
        print('   ', k, '=>', v)
    if not hits:
        print('    (无)')

show('net/minecraft/client/gui/Gui', 'method_1754')
show('net/minecraft/client/KeyboardHandler', 'method_1466')
show('net/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher', 'render')
show('net/minecraft/client/renderer/GameRenderer', 'bobHurt')
show('net/minecraft/world/entity/Mob', 'method_5958')
