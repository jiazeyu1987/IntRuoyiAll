package cn.iocoder.yudao.module.mes.service.pro.workorder.kingdee;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListDetailRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListGroupRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListRespVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesKingdeeProductionMaterialListMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;

@Service
@Validated
public class MesKingdeeProductionMaterialListQueryServiceImpl
        implements MesKingdeeProductionMaterialListQueryService {

    @Resource
    private MesKingdeeProductionMaterialListMapper productionMaterialListMapper;

    @Override
    public PageResult<MesKingdeeProductionMaterialListRespVO> getPage(
            MesKingdeeProductionMaterialListPageReqVO pageReqVO) {
        return BeanUtils.toBean(productionMaterialListMapper.selectPage(pageReqVO),
                MesKingdeeProductionMaterialListRespVO.class);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<MesKingdeeProductionMaterialListGroupRespVO> getGroupPage(
            MesKingdeeProductionMaterialListPageReqVO pageReqVO) {
        var queryFilters = MesKingdeeProductionMaterialListMapper.groupQueryFilters(pageReqVO);
        var filters = queryFilters.outerFilters();
        if (PageParam.PAGE_SIZE_NONE.equals(pageReqVO.getPageSize())) {
            List<MesKingdeeProductionMaterialListGroupRespVO> list =
                    productionMaterialListMapper.selectGroupList(pageReqVO, filters, queryFilters.billFilters());
            return new PageResult<>(list, (long) list.size());
        }
        var page = MyBatisUtils.<MesKingdeeProductionMaterialListGroupRespVO>buildPage(pageReqVO);
        page.setSearchCount(false);
        IPage<MesKingdeeProductionMaterialListGroupRespVO> result =
                productionMaterialListMapper.selectGroupPage(page, pageReqVO, filters, queryFilters.billFilters());
        if (!result.getRecords().isEmpty()) {
            result.setTotal(((MesKingdeeProductionMaterialListMapper.GroupPageRow) result.getRecords().get(0))
                    .getMatchedBillCount());
        } else if (pageReqVO.getPageNo() > 1) {
            // An out-of-range page has no window-count row. Count only for this case.
            result.setTotal(productionMaterialListMapper.selectGroupCount(pageReqVO, filters, queryFilters.billFilters()));
        } else {
            result.setTotal(0);
        }
        if (!MesKingdeeProductionMaterialListMapper.filtersProductionOrderSummary(filters)
                && !result.getRecords().isEmpty()) {
            // Only the selected page needs display summaries. Sorting and counting
            // use the bill aggregates, so all other bills need no order text work.
            var orders = productionMaterialListMapper.selectGroupProductionOrders(result.getRecords().stream()
                    .map(MesKingdeeProductionMaterialListGroupRespVO::getSourceBillNo).toList());
            Map<String, StringJoiner> summaries = new LinkedHashMap<>();
            Map<String, Long> orderCounts = new LinkedHashMap<>();
            for (var order : orders) {
                summaries.computeIfAbsent(order.getSourceBillNo(), ignored -> new StringJoiner("、"))
                        .add(order.getProductionOrderNo());
                orderCounts.merge(order.getSourceBillNo(), 1L, Long::sum);
            }
            for (var record : result.getRecords()) {
                var summary = summaries.get(record.getSourceBillNo());
                record.setProductionOrderSummary(summary == null ? null : summary.toString());
                record.setProductionOrderCount(orderCounts.getOrDefault(record.getSourceBillNo(), 0L));
            }
        }
        return new PageResult<>(result.getRecords(), result.getTotal());
    }

    @Override
    public List<MesKingdeeProductionMaterialListDetailRespVO> getDetailList(String sourceBillNo) {
        return BeanUtils.toBean(productionMaterialListMapper.selectListBySourceBillNo(sourceBillNo),
                MesKingdeeProductionMaterialListDetailRespVO.class);
    }

}
