package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesProductionMaterialListUpdateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Validated
public class MesProductionMaterialListUpdateService {
    @Resource private MesKingdeeProductionMaterialListMapper materialListMapper;
    @Resource private DataSyncEditHistoryService historyService;

    public List<MesKingdeeProductionMaterialListRespVO> getDetails(String sourceBillNo) {
        var rows = materialListMapper.selectBillForEdit(TenantContextHolder.getRequiredTenantId(), sourceBillNo, false);
        requireRows(rows, sourceBillNo);
        return BeanUtils.toBean(rows, MesKingdeeProductionMaterialListRespVO.class);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(@Valid MesProductionMaterialListUpdateReqVO req) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        String billNo = req.getSourceBillNo();
        var rows = materialListMapper.selectBillForEdit(tenantId, billNo, true);
        requireRows(rows, billNo);
        var expectedIds = ids(rows);
        var requestedIds = req.getDetails().stream().map(MesProductionMaterialListUpdateReqVO.Detail::getId)
                .collect(Collectors.toSet());
        if (requestedIds.size() != req.getDetails().size() || !expectedIds.equals(requestedIds)) {
            throw new ServiceException(400, "单据明细已变化或存在其他单据的明细，请重新打开修改");
        }
        var before = snapshot(rows);
        for (var detail : req.getDetails().stream().sorted(Comparator.comparing(
                MesProductionMaterialListUpdateReqVO.Detail::getId)).toList()) {
            if (materialListMapper.updateEditableFields(tenantId, billNo, detail) != 1) {
                throw new ServiceException(400, "用料清单明细保存失败，请重新打开修改");
            }
        }
        var saved = materialListMapper.selectBillForEdit(tenantId, billNo, false);
        requireRows(saved, billNo);
        if (!expectedIds.equals(ids(saved)) || rows.size() != saved.size()) {
            throw new ServiceException(400, "保存后的单据明细不完整");
        }
        historyService.record("material", billNo, before, snapshot(saved));
    }

    private static void requireRows(List<MesKingdeeProductionMaterialListDO> rows, String billNo) {
        if (rows.isEmpty()) throw new ServiceException(400, "用料清单不存在或不属于当前租户");
        if (rows.stream().anyMatch(row -> !billNo.equals(row.getSourceBillNo()))) {
            throw new IllegalStateException("用料清单查询返回其他单据，停止修改");
        }
    }

    private static Set<Long> ids(List<MesKingdeeProductionMaterialListDO> rows) {
        return rows.stream().map(MesKingdeeProductionMaterialListDO::getId).collect(Collectors.toSet());
    }

    static Map<String, Object> snapshot(List<MesKingdeeProductionMaterialListDO> rows) {
        List<Map<String, Object>> details = rows.stream().sorted(Comparator.comparing(
                MesKingdeeProductionMaterialListDO::getId)).map(row -> {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("id", row.getId());
            detail.put("requiredQuantity", decimal(row.getRequiredQuantity()));
            detail.put("numerator", decimal(row.getNumerator()));
            detail.put("denominator", decimal(row.getDenominator()));
            detail.put("demandTime", row.getDemandTime());
            detail.put("drawingNumber", row.getDrawingNumber());
            return detail;
        }).toList();
        return Map.of("details", details);
    }

    private static BigDecimal decimal(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros();
    }
}
