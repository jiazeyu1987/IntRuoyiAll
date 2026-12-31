package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccQmsFolderDownloadGrantMapper.Folder;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccQmsFolderDownloadGrantService;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.DccProjectConfigurationAuditService;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.*;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.dto.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class DccQmsFileMoveServiceTest {
    private final DriverManagerDataSource source = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1");
    private final JdbcTemplate db = new JdbcTemplate(source);
    private final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(source));
    private final DccQmsFolderDownloadGrantService grants = mock(DccQmsFolderDownloadGrantService.class);
    private final DccProjectAccessService access = mock(DccProjectAccessService.class);
    private final ElectronicSignatureService signatures = mock(ElectronicSignatureService.class);
    private final DccProjectFolderStorageService storage = mock(DccProjectFolderStorageService.class);
    private DccQmsFileMoveService service;

    @BeforeEach void prepare() {
        TenantContextHolder.setTenantId(1L);
        db.execute("CREATE TABLE dcc_controlled_file(id bigint, tenant_id bigint, master_id bigint, directory_id bigint, category_id bigint, file_type_taxonomy_id bigint, file_number varchar, file_name varchar, version_no varchar, dcc_project_code_id bigint, status varchar, controlled_time timestamp, activated_time timestamp, deleted int)");
        db.execute("CREATE TABLE dcc_controlled_file_master(id bigint,tenant_id bigint,dcc_project_code_id bigint,current_active_controlled_file_id bigint,directory_id bigint,category_id bigint,file_type_taxonomy_leaf_id bigint,deleted int)");
        db.execute("CREATE TABLE dcc_project_file_placement(tenant_id bigint,project_code_id bigint,controlled_file_id bigint,project_folder_id bigint,storage_directory_id bigint,deleted int)");
        db.execute("CREATE TABLE system_operate_log(tenant_id bigint,user_id bigint,user_type int,type varchar,sub_type varchar,biz_id bigint,action varchar,success int,extra varchar)");
        for (long id : List.of(101L,102L)) {
            db.update("INSERT INTO dcc_controlled_file VALUES(?,1,?,30,9,11,?,?,'A/1',10,'ACTIVE',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,0)",id,id+100,"N"+id,"文件"+id);
            db.update("INSERT INTO dcc_controlled_file_master VALUES(?,1,10,?,30,9,11,0)",id+100,id);
            db.update("INSERT INTO dcc_project_file_placement VALUES(1,10,?,2,30,0)",id);
        }
        var projects = mock(DccProjectCodeMapper.class);
        var project = DccProjectCodeDO.builder().id(10L).status("ENABLE").libraryScope("QMS").build();
        project.setTenantId(1L);
        when(projects.selectByIdForUpdate(10L)).thenReturn(project);
        var folders = mock(DccFolderTemplateService.class);
        var tree = mock(DccQmsFolderDownloadGrantMapper.class);
        when(tree.folders(1L,10L)).thenReturn(List.of(new Folder(2L,10L,0L,"甲"),new Folder(3L,10L,0L,"乙")));
        var target = new DccProjectFolderDO();
        target.setId(3L);
        when(folders.requireProjectFolderForUpdate(10L,3L)).thenReturn(target);
        when(grants.canManage(7L)).thenReturn(true);
        when(storage.resolveQmsMove(7L,project,target,9L,11L)).thenReturn(new DccDerivedUploadStorage(1L,7L,10L,3L,9L,1L,29L,31L,false));
        var adapter = new DccFolderSignature();
        when(signatures.sign(any())).thenAnswer(inv -> {
            ElectronicSignatureCommand c = inv.getArgument(0);
            assertEquals("MOVE_FILES",c.actionCode());
            var snapshot = adapter.loadAndAuthorize(new SignatureSubjectCommand(7L,c.moduleCode(),c.actionCode(),c.subjectType(),
                    c.subjectId(),c.expectedSubjectVersion(),c.reason()));
            assertFalse(snapshot.canonicalContentJson().contains("test-pin"));
            if (!"test-pin".equals(c.credential())) throw new ServiceException(400,"签名失败");
            return new ElectronicSignatureResult(42L,"VALID",java.time.LocalDateTime.now(),null,
                    "time",c.expectedSubjectVersion(),"content","evidence","algorithm","key");
        });
        service = new DccQmsFileMoveService(projects,access,grants,folders,tree,storage,
                new DccProjectConfigurationAuditService(),db,adapter,signatures);
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    private void move(String pin) {
        tx.executeWithoutResult(status -> service.move(7L,10L,
                new DccQmsFileMoveService.Move(2L,3L,List.of(101L,102L),"整理",pin)));
    }

    @Test void movesOnlySelectedVersionsAndLogsOnce() {
        move("test-pin");
        verify(access).assertProjectEditorOrOwner(7L,10L);
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement WHERE project_folder_id=3 AND storage_directory_id=31",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file WHERE directory_id=31 AND version_no='A/1'",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_master WHERE directory_id=31",Integer.class));
        var log = db.queryForObject("SELECT extra FROM system_operate_log",String.class);
        assertTrue(log.contains("N101") && log.contains("N102") && log.contains("signatureId"));
        assertFalse(log.contains("test-pin"));
        assertThrows(ServiceException.class,()->move("test-pin"));
    }

    @Test void missingRoleMissingEditAndInvalidPinCannotMove() {
        when(grants.canManage(7L)).thenReturn(false);
        assertThrows(ServiceException.class,()->move("test-pin"));
        when(grants.canManage(7L)).thenReturn(true);
        doThrow(new ServiceException(403,"无权编辑")).doNothing().when(access).assertProjectEditorOrOwner(7L,10L);
        assertThrows(ServiceException.class,()->move("test-pin"));
        assertThrows(ServiceException.class,()->move(""));
        verifyNoInteractions(signatures);
        assertThrows(ServiceException.class,()->move("wrong"));
        verifyNoInteractions(storage);
        assertUnchanged();
    }

    @Test void staleSelectionRejectsWholeBatchBeforeSigning() {
        db.update("UPDATE dcc_controlled_file SET status='OBSOLETE' WHERE id=102");
        assertThrows(ServiceException.class,()->move("test-pin"));
        verifyNoInteractions(signatures);
        assertUnchanged();
    }

    @Test void secondFileWriteFailureRollsBackFirst() {
        db.execute("ALTER TABLE dcc_controlled_file ADD CONSTRAINT second_locked CHECK (id<>102 OR directory_id=30)");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->move("test-pin"));
        assertUnchanged();
    }

    private void assertUnchanged() {
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_project_file_placement WHERE project_folder_id=2 AND storage_directory_id=30",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file WHERE directory_id=30",Integer.class));
        assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM dcc_controlled_file_master WHERE directory_id=30",Integer.class));
        assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM system_operate_log",Integer.class));
    }
}
