package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileDistributionRecipientAckReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileDistributionRecipientSignReqVO;

public interface DccDistributionReceiptService {
    java.util.List<cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccWorkflowDistributionRecipientRespVO> getAssignableRecipients(Long userId, Long controlledFileId, Long distributionId, Long recipientId);
    /** Internal callback only after the exact controlled-version body has been authorized and read successfully. */
    void recordDistributionBodyOpened(Long userId, Long controlledFileId, Long distributionId, Long recipientId);

    void acknowledgeElectronicDistribution(Long userId, Long controlledFileId, Long distributionId,
                                           Long recipientId,
                                           DccControlledFileDistributionRecipientAckReqVO reqVO);

    void createDistributionRecipientSign(Long userId, Long controlledFileId, Long distributionId,
                                         Long recipientId,
                                         DccControlledFileDistributionRecipientSignReqVO reqVO);

}
