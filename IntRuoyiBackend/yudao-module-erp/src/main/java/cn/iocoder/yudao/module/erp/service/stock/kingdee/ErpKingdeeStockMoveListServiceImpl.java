package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.move.ErpKingdeeStockMovePageReqVO;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.move.ErpKingdeeStockMoveRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeStockMoveListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeStockMoveListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeStockMoveListItemMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeStockMoveListMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeProperties;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockMove;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockMoveClient;
import cn.iocoder.yudao.module.erp.service.stock.sync.ErpKingdeeStockMoveSyncResult;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncRunResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Service
@Validated
public class ErpKingdeeStockMoveListServiceImpl implements ErpKingdeeStockMoveListService {

    @Resource
    private ErpKingdeeStockMoveClient stockMoveClient;
    @Resource
    private ErpKingdeeConfigService kingdeeConfigService;
    @Resource
    private ErpKingdeeStockMoveListMapper stockMoveListMapper;
    @Resource
    private ErpKingdeeStockMoveListItemMapper stockMoveListItemMapper;

    @Resource
    private ErpKingdeeSyncItemExecutor syncItemExecutor;

    @Override
    public PageResult<ErpKingdeeStockMoveRespVO> getPage(ErpKingdeeStockMovePageReqVO pageReqVO) {
        PageResult<ErpKingdeeStockMoveListDO> pageResult = stockMoveListMapper.selectPage(pageReqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        List<ErpKingdeeStockMoveListItemDO> itemList = stockMoveListItemMapper.selectListByStockMoveIds(
                convertSet(pageResult.getList(), ErpKingdeeStockMoveListDO::getId));
        Map<Long, List<ErpKingdeeStockMoveListItemDO>> itemMap = convertMultiMap(itemList,
                ErpKingdeeStockMoveListItemDO::getStockMoveId);
        return BeanUtils.toBean(pageResult, ErpKingdeeStockMoveRespVO.class, stockMove -> {
            List<ErpKingdeeStockMoveRespVO.Item> items = BeanUtils.toBean(itemMap.get(stockMove.getId()),
                    ErpKingdeeStockMoveRespVO.Item.class);
            stockMove.setItems(items);
            stockMove.setMaterialNames(CollUtil.join(items, "，",
                    ErpKingdeeStockMoveRespVO.Item::getMaterialName));
        });
    }

    @Override
    public ErpKingdeeStockMoveSyncResult syncAll() {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncMoves(stockMoveClient.fetchStockMoves(properties), false);
    }

    @Override
    public ErpKingdeeStockMoveSyncResult syncAllSkipExisting() {
        return syncAllSkipExisting(null, null);
    }

    @Override
    public ErpKingdeeStockMoveSyncResult syncAllSkipExisting(LocalDateTime windowStart, LocalDateTime windowEnd) {
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncMoves((windowStart == null ? stockMoveClient.fetchStockMoves(properties)
                : stockMoveClient.fetchStockMovesModifiedBetween(properties, windowStart, windowEnd)), true);
    }

    @Override
    public ErpKingdeeStockMoveSyncResult syncModifiedBetween(LocalDateTime windowStart, LocalDateTime windowEnd) {
        if (stockMoveListMapper.selectCount() == 0) {
            return syncAll();
        }
        ErpKingdeeProperties properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        return syncMoves(stockMoveClient.fetchStockMovesModifiedBetween(properties, windowStart, windowEnd), false);
    }

    private ErpKingdeeStockMoveSyncResult syncMoves(List<ErpKingdeeStockMove> stockMoves, boolean skipExisting) {
        LocalDateTime now = LocalDateTime.now();
        ErpKingdeeStockMoveSyncResult result = new ErpKingdeeStockMoveSyncResult();
        for (ErpKingdeeStockMove stockMove : stockMoves) {
            persist(stockMove, now, skipExisting, false, result);
        }
        return result;
    }

    @Resource
    private cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService checkpoints;

    @Override
    public ErpKingdeeStockMoveSyncResult syncCheckpointed(Long runId, LocalDateTime start, LocalDateTime end, boolean skip) {
        var properties = kingdeeConfigService.getEffectiveProperties();
        properties.validateBaseConfig();
        String fingerprint = cn.hutool.crypto.digest.DigestUtil.sha256Hex(JsonUtils.toJsonString(
                java.util.Arrays.asList("STK_TransferDirect:v1", properties.getBaseUrl(), properties.getAcctId(),
                        properties.getUsername(), properties.getLcid(), start, end)));
        var checkpoint = checkpoints.open(runId, fingerprint, skip ? "WINDOW_SKIP" : "FULL_UPDATE");
        var result = new ErpKingdeeStockMoveSyncResult();
        if (Boolean.TRUE.equals(checkpoint.getExhausted())) return result;
        stockMoveClient.streamMoves(properties, start, end, checkpoint.getCursorJson(),
                move -> persist(move, LocalDateTime.now(), skip, true, result));
        checkpoints.finish(runId);
        return result;
    }

    private void persist(ErpKingdeeStockMove stockMove, LocalDateTime now, boolean skipExisting, boolean advance,
                         ErpKingdeeStockMoveSyncResult result) {
        java.util.function.Supplier<Integer> write = () -> {
            ErpKingdeeStockMoveListDO existing = stockMoveListMapper.selectBySource(
                    ErpKingdeeStockMove.FORM_ID, stockMove.getFid());
            if (skipExisting && existing != null) return 2;
            ErpKingdeeStockMoveListDO record = buildRecord(stockMove, now);
            if (existing == null) stockMoveListMapper.insert(record);
            else {
                record.setId(existing.getId());
                stockMoveListMapper.updateById(record);
            }
            upsertItems(record.getId(), stockMove, now);
            return existing == null ? 0 : 1;
        };
        java.util.function.Function<Integer, ErpKingdeeSyncRunResult> counts = kind -> ErpKingdeeSyncRunResult.success(
                null, kind == 0 ? 1 : 0, kind == 1 ? 1 : 0, kind == 2 ? 1 : 0, 0);
        var outcome = advance ? syncItemExecutor.executeAndAdvance(stockMove.getFid(), stockMove.getBillNo(), "persist", write, counts)
                : syncItemExecutor.execute(stockMove.getFid(), stockMove.getBillNo(), "persist", write, counts);
        if (outcome.succeeded()) {
            if (outcome.value() == 0) result.addCreated();
            else if (outcome.value() == 1) result.addUpdated();
            else result.addSkipped();
        }
    }

    private ErpKingdeeStockMoveListDO buildRecord(ErpKingdeeStockMove stockMove, LocalDateTime now) {
        return ErpKingdeeStockMoveListDO.builder()
                .sourceFormId(ErpKingdeeStockMove.FORM_ID)
                .sourceFid(stockMove.getFid())
                .sourceBillNo(stockMove.getBillNo())
                .billDate(stockMove.getBillDate())
                .documentStatus(stockMove.getDocumentStatus())
                .transferDirect(stockMove.getTransferDirect())
                .transferBizType(stockMove.getTransferBizType())
                .remark(stockMove.getRemark())
                .sourceModifyTime(stockMove.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(stockMove))
                .build();
    }

    private void upsertItems(Long stockMoveId, ErpKingdeeStockMove stockMove, LocalDateTime now) {
        // 明细表仅用于 ERP 快照展示；完整替换同时移除 ERP 已删除的分录和已清空的字段。
        stockMoveListItemMapper.deleteByStockMoveId(stockMoveId);
        for (ErpKingdeeStockMove.Line line : stockMove.getLines()) {
            String sourceLineKey = stockMove.getFid() + "|" + line.getEntryId();
            ErpKingdeeStockMoveListItemDO record = buildItemRecord(stockMoveId, stockMove, line, sourceLineKey, now);
            stockMoveListItemMapper.insert(record);
        }
    }

    private ErpKingdeeStockMoveListItemDO buildItemRecord(Long stockMoveId,
                                                          ErpKingdeeStockMove stockMove,
                                                          ErpKingdeeStockMove.Line line,
                                                          String sourceLineKey,
                                                          LocalDateTime now) {
        return ErpKingdeeStockMoveListItemDO.builder()
                .stockMoveId(stockMoveId)
                .sourceFormId(ErpKingdeeStockMove.FORM_ID)
                .sourceFid(stockMove.getFid())
                .sourceEntryId(line.getEntryId())
                .sourceLineKey(sourceLineKey)
                .sourceBillNo(stockMove.getBillNo())
                .materialNumber(line.getMaterialNumber())
                .materialName(line.getMaterialName())
                .materialSpecification(line.getMaterialSpecification())
                .unitName(line.getUnitName())
                .quantity(line.getQuantity())
                .fromWarehouseNumber(line.getFromWarehouseNumber())
                .fromWarehouseName(line.getFromWarehouseName())
                .toWarehouseNumber(line.getToWarehouseNumber())
                .toWarehouseName(line.getToWarehouseName())
                .fromStockLocation(line.getFromStockLocation())
                .toStockLocation(line.getToStockLocation())
                .lotNumber(line.getLotNumber())
                .sourceModifyTime(stockMove.getSourceModifyTime())
                .lastSyncTime(now)
                .rawPayload(JsonUtils.toJsonString(line))
                .build();
    }

}
