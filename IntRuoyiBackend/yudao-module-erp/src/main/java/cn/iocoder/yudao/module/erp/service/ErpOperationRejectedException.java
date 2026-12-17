package cn.iocoder.yudao.module.erp.service;

/** Only for business rejections whose message is safe to display. Never pass through a dependency's message. */
public final class ErpOperationRejectedException extends IllegalStateException {
    public ErpOperationRejectedException(String message) {
        super(message);
    }

    public ErpOperationRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
