import importlib.util
spec = importlib.util.spec_from_file_location("mn", r"C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports\tools\mixin_norm2.py")
mn = importlib.util.module_from_spec(spec); spec.loader.exec_module(mn)
mp = mn.Mappings(mn.TINY['1.20.1'])

for cls in ['net/minecraft/world/level/block/entity/BlockEntity',
            'com/mojang/blaze3d/vertex/PoseStack',
            'net/minecraft/client/renderer/MultiBufferSource',
            'net/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher',
            'net/minecraft/client/renderer/GameRenderer']:
    print(cls, '->', mp.n2i_cls.get(cls), '| official', mp.n2o_cls.get(cls))
