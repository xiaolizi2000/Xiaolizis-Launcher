import importlib.util

spec = importlib.util.spec_from_file_location("mn", r"C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports\tools\mixin_norm2.py")
mn = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mn)

mp = mn.Mappings(mn.TINY['1.20.1'])
print('n2o GuiGraphics =', mp.n2o_cls.get('net/minecraft/client/gui/GuiGraphics'))
print('n2o Font =', mp.n2o_cls.get('net/minecraft/client/gui/Font'))
o = mp.n2o_cls.get('net/minecraft/client/gui/GuiGraphics')
keys = list(mp.m_by_cls.get(o, {}).items())
print('method count for GuiGraphics:', len(keys))
hits = [k for k in keys if k[0][0] == 'drawString']
print('drawString entries:', len(hits))
for k in hits[:4]:
    print('   ', k)
desc = '(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I'
print('official desc =', mp.d2o(desc))
print('lookup =', mp.method('net/minecraft/client/gui/GuiGraphics', 'drawString', desc))
