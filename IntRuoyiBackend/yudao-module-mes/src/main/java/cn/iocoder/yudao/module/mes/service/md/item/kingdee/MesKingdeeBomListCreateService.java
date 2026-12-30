package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import java.util.UUID;

@Service
@Validated
public class MesKingdeeBomListCreateService {
    @Resource
    private MesKingdeeBomListMapper bomListMapper;

    /** 本地录入使用独立来源，既不生成 ERP 身份，也不替换同步数据。 */
    @Transactional(rollbackFor = Exception.class)
    public Long create(@Valid MesKingdeeBomListCreateReqVO request) {
        String number = request.getBomNumber().trim();
        if (bomListMapper.selectCount(MesKingdeeBomListDO::getBomNumber, number) > 0) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException("该物料清单编号已存在");
        }
        String sourceFid = "LOCAL:" + UUID.randomUUID();
        Long firstId = null;
        for (int index = 0; index < request.getDetails().size(); index++) {
            MesKingdeeBomListDO row = BeanUtils.toBean(request, MesKingdeeBomListDO.class);
            BeanUtils.copyProperties(request.getDetails().get(index), row);
            row.setBomNumber(number);
            row.setSourceFormId("LOCAL_MANUAL");
            row.setSourceFid(sourceFid);
            row.setSourceLineKey(Integer.toString(index + 1));
            row.setLineNo(index + 1);
            row.setDocumentStatus("草稿");
            if (bomListMapper.insert(row) != 1) {
                throw new IllegalStateException("物料清单明细保存失败");
            }
            if (index == 0) firstId = row.getId();
        }
        return firstId;
    }
}
