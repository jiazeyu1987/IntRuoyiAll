package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListUpdateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.LinkedHashMap;
import java.util.Map;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@Validated
public class MesKingdeeBomListEditService {
    @Resource
    private MesKingdeeBomListMapper bomListMapper;
    @Resource
    private DataSyncEditHistoryService historyService;

    public MesKingdeeBomListRespVO get(Long id) {
        return BeanUtils.toBean(requireRow(id, TenantContextHolder.getRequiredTenantId(), false), MesKingdeeBomListRespVO.class);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        requireRow(id, tenantId, true);
        if (bomListMapper.deleteTenantRow(id, tenantId) != 1) {
            throw new IllegalStateException("物料清单删除失败");
        }
        // MyBatis 逻辑删除保留原行与来源标识，修改历史独立保留。
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(@Valid MesKingdeeBomListUpdateReqVO request) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var row = requireRow(request.getId(), tenantId, true);
        var key = MesKingdeeBomListRespVO.historyKey(row.getSourceFid(), row.getSourceLineKey());
        var before = snapshot(row);
        if (bomListMapper.updateBusiness(request.getId(), tenantId, request) != 1) {
            throw new IllegalStateException("物料清单保存失败");
        }
        var after = snapshot(requireRow(request.getId(), tenantId, false));
        historyService.record("bom", key, before, after);
    }

    private MesKingdeeBomListDO requireRow(Long id, Long tenantId, boolean lock) {
        var row = bomListMapper.selectTenantRow(id, tenantId, lock);
        if (row == null) throw invalidParamException("物料清单不存在或不属于当前租户");
        return row;
    }

    private Map<String, Object> snapshot(MesKingdeeBomListDO row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("childMaterialCode", row.getChildMaterialCode());
        values.put("childMaterialName", row.getChildMaterialName());
        values.put("childMaterialSpecification", row.getChildMaterialSpecification());
        values.put("childUnitName", row.getChildUnitName());
        values.put("numerator", row.getNumerator());
        values.put("denominator", row.getDenominator());
        return values;
    }
}
