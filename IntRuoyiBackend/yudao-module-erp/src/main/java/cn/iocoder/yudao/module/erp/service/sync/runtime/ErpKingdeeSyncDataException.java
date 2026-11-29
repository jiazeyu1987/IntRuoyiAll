package cn.iocoder.yudao.module.erp.service.sync.runtime;

/** A data defect in an already identified source entity. Never use for transport or schema failures. */
public final class ErpKingdeeSyncDataException extends IllegalArgumentException {
    public ErpKingdeeSyncDataException(String message) { super(message); }
    public ErpKingdeeSyncDataException(String message, RuntimeException cause) { super(message, cause); }
}
