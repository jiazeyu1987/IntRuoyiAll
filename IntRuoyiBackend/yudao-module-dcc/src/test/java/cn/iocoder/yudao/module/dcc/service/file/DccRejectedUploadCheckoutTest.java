package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileMasterDO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import java.util.List;
import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;

class DccRejectedUploadCheckoutTest {
    private final DccControlledFileQueryServiceImpl service = new DccControlledFileQueryServiceImpl();

    @Test
    void rejectedUploadsCannotCheckoutOrCheckinRegardlessOfDraftVersion() {
        for (String version : new String[]{"草稿", "A/1", "A/1-1"}) {
            var file = DccControlledFileDO.builder().id(20L).masterId(700L)
                    .status("REJECTED").changeType("NEW").versionNo(version).build();
            assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(service,
                    "isEditableWorkingVersion", file, null)), version);
            assertFalse(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(service,
                    "canCheckoutLockedVersion", 99L, file, new DccControlledFileMasterDO())), version);
        }
    }

    @Test
    void workingUploadAndRejectedRevisionKeepTheirExistingEditingRules() {
        var mapper = mock(DccControlledFileMapper.class);
        ReflectionTestUtils.setField(service, "controlledFileMapper", mapper);
        when(mapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of());
        for (var file : new DccControlledFileDO[]{
                DccControlledFileDO.builder().id(20L).masterId(700L).status("WORKING").changeType("NEW").build(),
                DccControlledFileDO.builder().id(21L).masterId(700L).status("REJECTED").changeType("REVISION").build()}) {
            assertTrue(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(service,
                    "isEditableWorkingVersion", file, null)));
        }
    }

    @Test
    void restartUsesRejectedApplicationForBothItsSubmittedBodyAndItsWorkingCopy() {
        var rejected = DccControlledFileDO.builder().id(42L).masterId(700L).status("REJECTED")
                .changeType("NEW").selectedIterationControlledFileId(41L).build();
        var draft = DccControlledFileDO.builder().id(41L).masterId(700L).status("WORKING").changeType("NEW").build();
        var mapper = mock(DccControlledFileMapper.class);
        ReflectionTestUtils.setField(service, "controlledFileMapper", mapper);
        when(mapper.selectListByMasterIdForUpdate(700L)).thenReturn(List.of(rejected));
        assertEquals(42L, DccControlledFileQueryServiceImpl.rejectedUploadApplicationId(draft, List.of(rejected)));
        assertEquals(Boolean.FALSE, ReflectionTestUtils.invokeMethod(service, "isEditableWorkingVersion", draft, null));
        draft.setId(43L);
        assertNull(DccControlledFileQueryServiceImpl.rejectedUploadApplicationId(draft, List.of(rejected)));
        draft.setPredecessorControlledFileId(42L);
        assertEquals(42L, DccControlledFileQueryServiceImpl.rejectedUploadApplicationId(draft, List.of(rejected)));
        assertEquals(Boolean.FALSE, ReflectionTestUtils.invokeMethod(service, "isEditableWorkingVersion", draft, null));
    }
}
