package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureAuthenticationFacade;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProBatchRecordExecutionErrorCodeConstants.PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID;

@Service
public class MesSystemSignatureAuthenticator {
    @Resource
    private ElectronicSignatureAuthenticationFacade authentication;

    // Credential failures commit independently. Call before locking the signer row.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AuthenticatedSigner authenticate(Long actorId, String credential, String requestKey) {
        if (actorId == null || !actorId.equals(SecurityFrameworkUtils.getLoginUserId())) {
            throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_NOT_AUTHORIZED);
        }
        if (StrUtil.isBlank(credential)) throw exception(PRO_BATCH_RECORD_EXECUTION_SIGNATURE_PASSWORD_INVALID);
        return authentication.authenticate(new SignatureAuthenticationRequest(TenantContextHolder.getRequiredTenantId(),
                AuthorizedSignatureIdentity.SYSTEM_USER, actorId, actorId, DigestUtil.sha256Hex(requestKey), credential));
    }
}
