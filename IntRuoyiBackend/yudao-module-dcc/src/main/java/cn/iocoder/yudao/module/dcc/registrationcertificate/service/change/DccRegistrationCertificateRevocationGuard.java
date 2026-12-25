package cn.iocoder.yudao.module.dcc.registrationcertificate.service.change;

import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/** Called inside the same transaction as the revocation. The credential never enters the change command. */
@Component
public class DccRegistrationCertificateRevocationGuard {
    private final SignatureAuthenticationApi authentication;
    private final AdminUserApi users;

    public DccRegistrationCertificateRevocationGuard(
            @Qualifier("systemSignatureAuthenticationService") SignatureAuthenticationApi authentication,
            AdminUserApi users) {
        this.authentication = authentication;
        this.users = users;
    }

    public void verify(Long actorId, String pin) {
        if (actorId == null || !actorId.equals(getLoginUserId())) {
            throw invalidParamException("请由当前登录用户本人确认撤销");
        }
        if (pin == null || !pin.matches("[0-9]{6}")) {
            throw invalidParamException("请输入本人六位 PIN 码");
        }
        // credentialType locks this tenant's account until the enclosing transaction finishes.
        if (!"PIN".equals(authentication.credentialType(actorId))) {
            throw invalidParamException("撤销必须验证本人 PIN 码，请先在个人设置中启用 PIN 签名");
        }
        users.reauthenticateForSignature(actorId, pin);
    }
}
