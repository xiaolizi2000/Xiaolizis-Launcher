package net.neoforged.neoforge.attachment;

public interface IAttachmentHolder {
    <T> T getData(AttachmentType<T> type);

    <T> T setData(AttachmentType<T> type, T value);

    default <T> void syncData(AttachmentType<T> type) {
    }
}

