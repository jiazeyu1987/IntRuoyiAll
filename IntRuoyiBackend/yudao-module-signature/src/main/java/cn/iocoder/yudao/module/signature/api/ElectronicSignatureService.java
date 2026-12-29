package cn.iocoder.yudao.module.signature.api;

import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;

public interface ElectronicSignatureService {

    ElectronicSignatureResult sign(ElectronicSignatureCommand command);

    /** The business transaction owns the ledger and subject locks. Revalidate the authenticated signer before writing. */
    ElectronicSignatureResult executeAuthenticated(AuthenticatedSignatureRequest request, AuthenticatedSigner signer);

    /** Called only after the business service authorizes the selected signer for this submission.
     * Profile credentials are authenticated by their owning module in the same transaction. */
    ElectronicSignatureResult signAuthorized(ElectronicSignatureCommand command,
                                             AuthorizedSignatureIdentity identity,
                                             Runnable authenticateProfile);

}
