package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentCreateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
public class ErpProductionReplenishmentListCreateService {
    public static final String LOCAL_FORM_ID = "LOCAL_MANUAL";
    @Resource
    private ErpKingdeeProductionReplenishmentListMapper productionReplenishmentListMapper;
    @Resource
    private ErpKingdeeProductionReplenishmentListItemMapper productionReplenishmentListItemMapper;

    @Transactional(rollbackFor = Exception.class)
    public Long create(ErpProductionMaterialDocumentCreateReqVO request) {
        ValidationUtils.validate(request);
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        String billNo = request.getSourceBillNo().trim();
        if (productionReplenishmentListMapper.selectCount(ErpKingdeeProductionReplenishmentListDO::getSourceBillNo, billNo) > 0) {
            throw invalidParamException("生产补料单号已存在");
        }
        var record = BeanUtils.toBean(request, ErpKingdeeProductionReplenishmentListDO.class);
        record.setSourceBillNo(billNo);
        record.setSourceFormId(LOCAL_FORM_ID);
        // 同一租户、同一本地单号使用相同来源键，现有唯一索引可拦截并发重复提交。
        record.setSourceFid(UUID.nameUUIDFromBytes(billNo.toUpperCase(Locale.ROOT)
                .getBytes(StandardCharsets.UTF_8)).toString());
        record.setDocumentStatus("A");
        record.setTenantId(tenantId);
        try {
            if (productionReplenishmentListMapper.insert(record) != 1 || record.getId() == null) {
                throw new IllegalStateException("生产补料单保存失败");
            }
        } catch (DuplicateKeyException ex) {
            throw invalidParamException("生产补料单号已存在");
        }
        int lineNo = 0;
        for (var item : request.getItems()) {
            var line = BeanUtils.toBean(item, ErpKingdeeProductionReplenishmentListItemDO.class);
            line.setProductionReplenishmentListId(record.getId());
            line.setSourceFormId(LOCAL_FORM_ID);
            line.setSourceFid(record.getSourceFid());
            line.setSourceBillNo(billNo);
            line.setSourceEntryId(String.valueOf(++lineNo));
            line.setSourceLineKey(LOCAL_FORM_ID + "|" + record.getSourceFid() + "|" + lineNo);
            line.setTenantId(tenantId);
            if (productionReplenishmentListItemMapper.insert(line) != 1) {
                throw new IllegalStateException("生产补料明细保存失败");
            }
        }
        return record.getId();
    }
}
