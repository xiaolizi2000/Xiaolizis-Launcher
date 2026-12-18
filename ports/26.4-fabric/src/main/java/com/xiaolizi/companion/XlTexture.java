package com.xiaolizi.companion;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/**
 * 26.4 把 XlTexture 整个换成了 renderpearl 贴图：这里用 TextureProvider 包一层，
 * 对外仍然保持「Id + 可改像素 + 可上传」的老用法，所以界面里的 blit(id) 不用动。
 */
public final class XlTexture implements TextureProvider<XlTexture.State, TextureHandle> {

    /** 交给贴图管理器的中间产物：一张还没上显卡的像素图。 */
    public static final class State implements TextureProvider.IntermediaryResources {
        final NativeImage image;

        State(NativeImage image) { this.image = image; }

        @Override
        public void close() {
        }
    }

    private final Identifier id;
    private volatile NativeImage pixels;
    private volatile TextureHandle handle;

    private XlTexture(Identifier id, NativeImage pixels) {
        this.id = id;
        this.pixels = pixels;
    }

    /** 由解好的像素图建贴图并直接注册进贴图管理器。 */
    public static XlTexture ofImage(Identifier id, NativeImage image) {
        XlTexture texture = new XlTexture(id, image);
        Minecraft.getInstance().getTextureManager().registerProvider(id, texture);
        return texture;
    }

    /** 先建一张空贴图，之后靠 setPixels/upload 写入。 */
    public static XlTexture blank(Identifier id, int width, int height, boolean linear) {
        return ofImage(id, new NativeImage(Math.max(1, width), Math.max(1, height), false));
    }

    public Identifier id() { return id; }

    public NativeImage getPixels() { return pixels; }

    /** 换一张像素缓冲；尺寸变了就重新注册一张。 */
    public void setPixels(NativeImage image) {
        if (image == null) return;
        NativeImage old = pixels;
        pixels = image;
        TextureHandle current = handle;
        if (current == null) {
            Minecraft.getInstance().getTextureManager().release(id);
            Minecraft.getInstance().getTextureManager().registerProvider(id, this);
        } else if (image.getWidth() != current.textureView().getWidth(0)
                || image.getHeight() != current.textureView().getHeight(0)) {
            Minecraft.getInstance().getTextureManager().release(id);
            handle = null;
            Minecraft.getInstance().getTextureManager().registerProvider(id, this);
        }
        if (old != null && old != image) old.close();
    }

    /** 把当前像素缓冲推给显卡。 */
    public void upload() {
        NativeImage image = pixels;
        TextureHandle current = handle;
        if (image == null || current == null) return;
        try {
            image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), current.textureView().texture());
        } catch (Throwable ignored) {
        }
    }

    public void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int w, int h) {
        drawUV(g, x, y, x + w, y + h, 0f, 1f, 0f, 1f);
    }

    public void drawUV(net.minecraft.client.gui.GuiGraphicsExtractor g, int x0, int y0, int x1, int y1,
                       float u0, float u1, float v0, float v1) {
        TextureHandle current = handle;
        if (g == null || current == null) return;
        g.blit(current.textureView(), current.sampler(), x0, y0, x1 - x0, y1 - y0, u0, u1, v0, v1);
    }

    public void close() {
        try {
            Minecraft.getInstance().getTextureManager().release(id);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ TextureProvider

    @Override
    public State prepareState(net.minecraft.server.packs.resources.ResourceManager resourceManager, Identifier id) {
        return new State(pixels);
    }

    @Override
    public State missingState() {
        NativeImage image = pixels;
        if (image == null || image.isClosed()) {
            image = new NativeImage(1, 1, false);
        }
        return new State(image);
    }

    @Override
    public TextureHandle createTexture(State state, Identifier id) {
        TextureResources resources = TextureResources.from2dImage(() -> id.toString(), state.image);
        this.handle = resources;
        return resources;
    }

    @Override
    public void dumpContents(Identifier id, java.nio.file.Path path, TextureHandle textureHandle) {
    }

    @Override
    public void releaseTexture(TextureHandle textureHandle) {
        try {
            if (textureHandle instanceof AutoCloseable closeable) closeable.close();
        } catch (Throwable ignored) {
        }
    }
}
