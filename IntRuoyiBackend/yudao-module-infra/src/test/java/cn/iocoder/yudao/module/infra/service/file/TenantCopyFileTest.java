package cn.iocoder.yudao.module.infra.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantCopyFileTest {
    private final FileServiceImpl files = new FileServiceImpl();
    private final FileClient client = mock(FileClient.class);
    private final FileMapper mapper = mock(FileMapper.class);

    private void begin() {
        var configs = mock(FileConfigService.class);
        when(configs.getMasterFileClient()).thenReturn(client);
        ReflectionTestUtils.setField(files, "fileConfigService", configs);
        ReflectionTestUtils.setField(files, "fileMapper", mapper);
        TenantContextHolder.setTenantId(34L);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach void clear() {
        TransactionSynchronizationManager.clear();
        TenantContextHolder.clear();
    }

    @Test void failureDuringInsertRemovesOnlyNewObjectOnRollback() throws Exception {
        begin();
        when(mapper.insert(any(FileDO.class))).thenThrow(new IllegalStateException("insert failed"));
        assertThrows(IllegalStateException.class, () -> files.createTenantCopyFile(new byte[]{1}, "test.pdf", "application/pdf"));
        var key = ArgumentCaptor.forClass(String.class);
        verify(client).upload(any(byte[].class), key.capture(), eq("application/pdf"));
        assertTrue(key.getValue().startsWith("tenant-copy/34/"));
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(client).delete(key.getValue());
    }

    @Test void committedObjectIsNotDeletedAndPathsAreServerOwned() throws Exception {
        assertThrows(IllegalStateException.class, () -> files.createTenantCopyFile(new byte[]{1}, "test.pdf", "application/pdf"));
        begin();
        assertThrows(IllegalArgumentException.class, () -> files.createTenantCopyFile(new byte[]{1}, "../source.pdf", "application/pdf"));
        verifyNoInteractions(client);
        when(mapper.insert(any(FileDO.class))).thenAnswer(call -> {
            call.getArgument(0, FileDO.class).setId(11L);
            return 1;
        });
        assertEquals(11L, files.createTenantCopyFile(new byte[]{1}, "test.pdf", "application/pdf"));
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        verify(client,never()).delete(anyString());
    }
}
