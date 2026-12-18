package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamMaintenanceAuditDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamDeviceDO;

import java.util.List;

public interface MesTeamLeaderRuntimeConfigService {
    record StaleEmployeeScope(Long id, Long employeeUserId) {}
    List<StaleEmployeeScope> listStaleEmployeeScopes(Long leaderUserId);
    void disableStaleEmployeeScope(Long leaderUserId, Long scopeId);

    List<MesTeamFormalUserCandidateBO> searchFormalUserCandidates(Long leaderUserId, String keyword);

    List<MesProcessPoolTeamEmployeeProfileDO> listEmployeeProfiles(Long leaderUserId, Boolean enabled);

    Long createTemporaryEmployee(MesTeamTemporaryEmployeeCreateReqBO reqBO);

    Long linkFormalEmployee(MesTeamFormalEmployeeLinkReqBO reqBO);

    void renameEmployee(MesTeamEmployeeDisplayNameUpdateReqBO reqBO);

    void updateEmployeeEnabled(MesTeamEmployeeStatusUpdateReqBO reqBO);

    void deleteEmployee(Long leaderUserId, Long employeeProfileId);

    void resetTemporaryEmployeeSignaturePin(Long leaderUserId, Long employeeProfileId, String signaturePin);

    void resetTemporaryEmployeeSignaturePassword(MesTeamTempSignaturePasswordResetReqBO reqBO);

    List<MesProcessPoolTeamMaintenanceAuditDO> listEmployeeAuditRecords(Long leaderUserId, Long employeeProfileId);

    Long createEmployee(MesTeamEmployeeProfileSaveReqBO reqBO);

    Long createDevice(MesTeamDeviceSaveReqBO reqBO);

    record ExecutionDeviceLink(Long deviceId, boolean created) {}

    ExecutionDeviceLink linkMachinery(Long machineryId, String code, String name, Long operatorId);

    List<MesProcessPoolTeamDeviceDO> listDevices(Long leaderUserId, Boolean enabled);

    void updateDeviceStatus(MesTeamDeviceStatusUpdateReqBO reqBO);

    Long bindDeviceToProcess(MesTeamProcessDeviceBindingSaveReqBO reqBO);

    Long saveDeviceParameterRule(MesTeamDeviceParameterRuleSaveReqBO reqBO);

    Long saveProcessDefectReason(MesTeamProcessDefectReasonSaveReqBO reqBO);
}
