package cn.iocoder.yudao.module.mes.approval.content;

/** Signed dossier policies. V3 is reserved for a verified, explicitly missing pick list. */
public final class EdhrReleaseContentVersions {
    public static final String ACTIVE_V2 = "approval-content-active-order-v2";
    public static final String MISSING_PICK_V3 = "approval-content-active-order-v3";

    private EdhrReleaseContentVersions() {
    }

    public static boolean hasSignedDossier(String version) {
        return ACTIVE_V2.equals(version) || MISSING_PICK_V3.equals(version);
    }
}
