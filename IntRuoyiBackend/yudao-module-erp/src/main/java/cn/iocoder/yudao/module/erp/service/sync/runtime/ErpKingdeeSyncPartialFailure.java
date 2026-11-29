package cn.iocoder.yudao.module.erp.service.sync.runtime;

/** All valid entities have been attempted; committed entities remain saved, watermark remains unchanged. */
public final class ErpKingdeeSyncPartialFailure extends IllegalStateException {
    private final int failedCount;
    public ErpKingdeeSyncPartialFailure(int failedCount, String firstFailure) {
        super("ERP同步部分失败，失败明细数=" + failedCount
                + "；正常数据已独立提交，失败明细可在运行记录查看，水位未推进；" + firstFailure);
        this.failedCount = failedCount;
    }
    public int getFailedCount() { return failedCount; }
}
