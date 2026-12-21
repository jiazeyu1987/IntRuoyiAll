package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.SignatureActionDefinition;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** 独立签名主题，不能借用报工批准或偏差关闭的签名含义。 */
@Component
@RequiredArgsConstructor
public class MesWorkOrderAbnormalSignatureAdapter implements ElectronicSignatureSubjectAdapter {
    static final String MODULE = "MES_WORK_ORDER";
    static final String ACTION = "CLOSE_WORK_ORDER_ABNORMAL";
    static final String SUBJECT = "WORK_ORDER_ABNORMAL";
    private final MesProcessPoolActiveOrderMapper orders;
    private final MesProcessPoolWorkOrderAbnormalMapper abnormalities;

    @Override public String moduleCode() { return MODULE; }

    @Override
    public Set<SignatureActionDefinition> supportedActions() {
        return Set.of(new SignatureActionDefinition(MODULE, ACTION, SUBJECT, ACTION, "签名解除工单异常", "1"));
    }

    @Override
    public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand command) {
        String[] ids = command.subjectId().split(":", -1);
        if (ids.length != 2 || !ACTION.equals(command.actionCode()) || !SUBJECT.equals(command.subjectType())
                || !MODULE.equals(command.moduleCode()) || command.actorId() == null) {
            throw new ServiceException(409, "工单异常签名上下文无效");
        }
        var order = orders.selectByIdForUpdate(Long.valueOf(ids[0]));
        var tenant = TenantContextHolder.getRequiredTenantId();
        if (order == null || !tenant.equals(order.getTenantId()) || !command.actorId().equals(order.getLeaderUserId())
                || !"ACTIVE".equals(order.getActiveStatus()) || !"ACTIVE".equals(order.getBusinessStatus())) {
            throw new ServiceException(409, "仅当前在制订单所属组长可签署异常处置");
        }
        var current = abnormalities.selectLatestOpenForUpdate(tenant, order.getWorkOrderId());
        if (current == null || !Objects.equals(current.getId(), Long.valueOf(ids[1]))
                || !tenant.equals(current.getTenantId()) || !order.getWorkOrderId().equals(current.getWorkOrderId())) {
            throw new ServiceException(409, "工单异常已变更，请刷新");
        }
        return snapshot(order, current, command.reason());
    }

    static SignatureSubjectSnapshot snapshot(MesProcessPoolActiveOrderDO order,
                                             MesProcessPoolWorkOrderAbnormalDO current, String remark) {
        var content = new TreeMap<String, Object>();
        content.put("tenantId", order.getTenantId());
        content.put("activeOrderId", order.getId());
        content.put("version", order.getVersion());
        content.put("workOrderId", order.getWorkOrderId());
        content.put("abnormalId", current.getId());
        content.put("description", current.getAbnormalDescription());
        content.put("reporter", current.getReporterUserId());
        content.put("reportedAt", current.getReportedAt());
        content.put("from", current.getReportStatus());
        content.put("to", MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_CLOSED);
        content.put("closeRemark", remark);
        content.put("closedBy", order.getLeaderUserId());
        String json = JsonUtils.toJsonString(content);
        return new SignatureSubjectSnapshot(SUBJECT, order.getId() + ":" + current.getId(),
                DigestUtil.sha256Hex(json), json, null, null, null, null, null, ACTION, null);
    }
}
