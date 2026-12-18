package com.xiaolizi.bridge.mixin;

import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.HashMap;
import java.util.Map;

/** 给玩家挂上 NeoForge 的附件容器（口渴值等就存这里）。 */
@Mixin(Player.class)
public abstract class PlayerAttachmentMixin implements IAttachmentHolder {

    @Unique
    private Map<AttachmentType<?>, Object> xiaolizi$attachments;

    @Unique
    private Map<AttachmentType<?>, Object> xiaolizi$attachments() {
        if (xiaolizi$attachments == null) {
            xiaolizi$attachments = new HashMap<>();
        }
        return xiaolizi$attachments;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getData(AttachmentType<T> type) {
        Map<AttachmentType<?>, Object> map = xiaolizi$attachments();
        Object value = map.get(type);
        if (value == null) {
            value = type.getDefault();
            map.put(type, value);
        }
        return (T) value;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T setData(AttachmentType<T> type, T value) {
        xiaolizi$attachments().put(type, value);
        return value;
    }
}
