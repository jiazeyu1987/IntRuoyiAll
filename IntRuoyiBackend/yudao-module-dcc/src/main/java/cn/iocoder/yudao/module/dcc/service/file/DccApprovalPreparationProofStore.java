package cn.iocoder.yudao.module.dcc.service.file;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccApprovalPreparationProofMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;

/** Server-issued receipts survive restarts and are shared by instances without a signing secret. */
@Service
public class DccApprovalPreparationProofStore {
    private static final SecureRandom RANDOM = new SecureRandom();
    @Resource private DccApprovalPreparationProofMapper mapper;

    public String issue(String type, String payload) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        if (mapper.insert(TenantContextHolder.getRequiredTenantId(), type, DigestUtil.sha256Hex(token), payload) != 1) {
            throw new IllegalStateException("DCC_APPROVAL_PREPARATION_PROOF_NOT_SAVED");
        }
        return token;
    }

    public boolean matches(String type, String payload, String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return false;
        String saved = mapper.selectPayload(TenantContextHolder.getRequiredTenantId(), type, DigestUtil.sha256Hex(token));
        return saved != null && JsonUtils.parseObject(saved, Map.class).equals(JsonUtils.parseObject(payload, Map.class));
    }
}
