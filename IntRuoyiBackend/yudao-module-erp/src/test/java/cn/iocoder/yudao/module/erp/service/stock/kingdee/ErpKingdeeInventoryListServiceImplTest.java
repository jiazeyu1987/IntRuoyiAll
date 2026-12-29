package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.purchase.sync.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ErpKingdeeInventoryListServiceImplTest {
    @Test void refreshUpdatesExistingQuantityAndKeepsItsIdentity() {
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        when(mapper.updateById(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://erp.example.com"); properties.setAcctId("acct");
        properties.setUsername("user"); properties.setPassword("fixture"); properties.setLcid(2052);
        when(config.getEffectiveProperties()).thenReturn(properties);
        var source = new ErpKingdeeInventoryRow();
        source.setStockOrgNumber("O"); source.setWarehouseNumber("W");
        source.setMaterialNumber("P"); source.setLotNumber("L");
        source.setQuantity(new BigDecimal("7")); source.setMaterialName("corrected");
        var second = new ErpKingdeeInventoryRow();
        second.setStockOrgNumber("O"); second.setWarehouseNumber("W");
        second.setMaterialNumber("P"); second.setLotNumber("L");
        second.setQuantity(new BigDecimal("3")); second.setMaterialName("corrected");
        second.setSourceModifyTime(java.time.LocalDateTime.of(2026,11,17,22,0));
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(source,second));
        when(mapper.selectBySourceLine("O|W|P|L")).thenReturn(new ErpKingdeeInventoryListDO().setId(77L));
        var result = service.syncAllWithUpdates();
        assertEquals(1, result.getUpdatedCount()); assertEquals(0, result.getCreatedCount());
        var saved = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper).updateById(saved.capture());
        assertEquals(77L, saved.getValue().getId());
        assertEquals(new BigDecimal("10"), saved.getValue().getQuantity());
        assertEquals(second.getSourceModifyTime(), saved.getValue().getSourceModifyTime());
        assertEquals(new BigDecimal("7"), source.getQuantity());
        assertEquals("corrected", saved.getValue().getMaterialName());
        verify(mapper, never()).insert(any(ErpKingdeeInventoryListDO.class));
    }

    private void configureExecutor(ErpKingdeeInventoryListServiceImpl service) {
        var executor = mock(cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.class);
        var failed = new java.util.concurrent.atomic.AtomicBoolean();
        when(executor.execute(any(), any(), any(), any(), any())).thenAnswer(call -> {
            try {
                return new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.ItemResult<>(true,
                        ((java.util.function.Supplier<?>) call.getArgument(3)).get());
            } catch (cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException error) {
                failed.set(true);
                return new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor.ItemResult<>(false, null);
            }
        });
        when(executor.hasFailures()).thenAnswer(call -> failed.get());
        ReflectionTestUtils.setField(service, "itemExecutor", executor);
    }

    @Test void badGroupIsDiscardedAndLaterGroupCommitsWithoutCleanup() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://erp.example.com"); properties.setAcctId("acct");
        properties.setUsername("user"); properties.setPassword("fixture"); properties.setLcid(2052);
        when(config.getEffectiveProperties()).thenReturn(properties);
        var first = row("A", "2");
        var partial = row("B", "3");
        var bad = row("B", "4"); bad.setSourceReadFailure("bad source quantity");
        var last = row("C", "5");
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(first, partial, bad, last));
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        assertEquals(2, service.syncAllWithUpdates().getCreatedCount());
        var saved = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper, times(2)).insert(saved.capture());
        assertEquals(List.of("A", "C"), saved.getAllValues().stream().map(ErpKingdeeInventoryListDO::getMaterialNumber).toList());
        verify(mapper, never()).selectList();
    }

    @Test void skipExistingAlsoRejectsWholeBadGroup() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://erp.example.com"); properties.setAcctId("acct");
        properties.setUsername("user"); properties.setPassword("fixture"); properties.setLcid(2052);
        when(config.getEffectiveProperties()).thenReturn(properties);
        var first = row("A", "2");
        var partial = row("B", "3");
        var bad = row("B", "4"); bad.setSourceReadFailure("bad source quantity");
        var last = row("C", "5");
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(first, partial, bad, last));
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        assertEquals(2, service.syncAllSkipExisting().getCreatedCount());
        var saved = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper, times(2)).insert(saved.capture());
        assertEquals(List.of("A", "C"), saved.getAllValues().stream().map(ErpKingdeeInventoryListDO::getMaterialNumber).toList());
        verify(mapper, never()).selectList();
    }

    @Test void fatalDatabaseConnectionFailureStopsLaterGroups() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = new ErpKingdeeProperties();
        properties.setBaseUrl("https://erp.example.com"); properties.setAcctId("acct");
        properties.setUsername("user"); properties.setPassword("fixture"); properties.setLcid(2052);
        when(config.getEffectiveProperties()).thenReturn(properties);
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(row("A", "2"), row("B", "3"), row("C", "5")));
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenAnswer(call -> {
            ErpKingdeeInventoryListDO record = call.getArgument(0);
            if ("B".equals(record.getMaterialNumber()))
                throw new org.springframework.dao.DataAccessResourceFailureException("connection lost");
            return 1;
        });
        assertThrows(org.springframework.dao.DataAccessResourceFailureException.class, service::syncAllWithUpdates);
        var saved = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper, times(2)).insert(saved.capture());
        assertEquals(List.of("A", "B"), saved.getAllValues().stream().map(ErpKingdeeInventoryListDO::getMaterialNumber).toList());
        verify(mapper, never()).selectList();
    }

    private ErpKingdeeInventoryRow row(String material, String quantity) {
        var row = new ErpKingdeeInventoryRow();
        row.setStockOrgNumber("O"); row.setWarehouseNumber("W"); row.setMaterialNumber(material);
        row.setLotNumber("L"); row.setUnitName("PCS"); row.setQuantity(new BigDecimal(quantity));
        return row;
    }

    @Test void incrementalRefreshUsesCompleteSnapshotInsteadOfChangedQuantity() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = mock(ErpKingdeeProperties.class);
        when(config.getEffectiveProperties()).thenReturn(properties);
        when(mapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        assertEquals(1, service.syncLotSnapshot(List.of(row("A", "2"), row("A", "7"))));
        verifyNoInteractions(client);
        verify(mapper).selectBySourceLine(anyString());
        var saved = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper).insert(saved.capture());
        assertEquals(new BigDecimal("9"), saved.getValue().getQuantity());
    }

    @Test void noSyncedInventoryStillInitializesAllLotsEvenWhenManualRowsExist() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = mock(ErpKingdeeProperties.class);
        when(config.getEffectiveProperties()).thenReturn(properties);
        when(mapper.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(row("A", "2"), row("B", "7")));
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        assertEquals(2, service.syncLotSnapshot(List.of()));
        verify(mapper).selectCount(any(LambdaQueryWrapper.class));
        verify(client).fetchInventoryRows(properties);
    }

    @Test void rejectedCleanupPreservesAlreadyCommittedResult() {
        var service = new ErpKingdeeInventoryListServiceImpl();
        configureExecutor(service);
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var client = mock(ErpKingdeeInventoryClient.class);
        var config = mock(ErpKingdeeConfigService.class);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "inventoryClient", client);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
        var properties = mock(ErpKingdeeProperties.class);
        when(config.getEffectiveProperties()).thenReturn(properties);
        when(client.fetchInventoryRows(properties)).thenReturn(List.of(row("A", "2")));
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        when(mapper.selectList()).thenThrow(new cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException("cleanup rejected"));
        var result = service.syncAllWithUpdates();
        assertNotNull(result);
        assertEquals(1, result.getCreatedCount());
        assertEquals(0, result.getUpdatedCount());
    }

    @Test void checkpointSkipsOnlyDeletedLotAndKeepsTheOtherLot() {
        var mapper = mock(ErpKingdeeInventoryListMapper.class);
        var service = new ErpKingdeeInventoryListServiceImpl();
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        var deleted = row("P", "4");
        var other = row("P", "5");
        other.setLotNumber("OTHER");
        when(mapper.hasDeletedLot("O", "W", "P", "L")).thenReturn(true);
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);

        var result = service.insertMissingLots(List.of(deleted, other));

        assertEquals(1, result.getCreatedCount());
        assertEquals(1, result.getSkippedCount());
        var saved = org.mockito.ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper).insert(saved.capture());
        assertEquals("OTHER", saved.getValue().getLotNumber());
    }
}
