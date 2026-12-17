package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import lombok.Data;

@Data
public class SpugTestReleaseCapability {
    private boolean available;
    private String reasonCode;

    public static SpugTestReleaseCapability available() {
        SpugTestReleaseCapability result = new SpugTestReleaseCapability();
        result.available = true;
        return result;
    }

    public static SpugTestReleaseCapability unavailable(String reasonCode) {
        SpugTestReleaseCapability result = new SpugTestReleaseCapability();
        result.reasonCode = reasonCode;
        return result;
    }
}
