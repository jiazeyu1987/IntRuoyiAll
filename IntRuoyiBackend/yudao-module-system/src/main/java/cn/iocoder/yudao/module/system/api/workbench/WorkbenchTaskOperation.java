package cn.iocoder.yudao.module.system.api.workbench;

public enum WorkbenchTaskOperation {
    HIDE, RESTORE, DELETE;

    public static WorkbenchTaskOperation parse(String value) {
        if ("hide".equals(value)) return HIDE;
        if ("restore".equals(value)) return RESTORE;
        if ("delete".equals(value)) return DELETE;
        throw WorkbenchFailure.INVALID_QUERY.exception();
    }
}
