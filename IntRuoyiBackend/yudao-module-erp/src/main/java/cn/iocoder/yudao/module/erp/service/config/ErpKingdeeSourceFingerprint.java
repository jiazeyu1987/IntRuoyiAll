package cn.iocoder.yudao.module.erp.service.config;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ErpKingdeeSourceFingerprint {
    private final ErpKingdeeConfigService config;
    /** Call with the same tenant source lock used by the executing task and config changes. */
    public String current() {
        var p = config.getEffectiveProperties();
        if (p.getBaseUrl()==null || p.getBaseUrl().isBlank() || p.getAcctId()==null || p.getAcctId().isBlank())
            throw new IllegalStateException("无法确认金蝶来源地址或账套");
        return DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(p.getBaseUrl(),p.getAcctId())));
    }
}
