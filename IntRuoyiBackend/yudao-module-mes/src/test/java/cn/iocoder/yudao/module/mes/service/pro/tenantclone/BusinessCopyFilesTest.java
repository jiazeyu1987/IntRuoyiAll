package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BusinessCopyFilesTest {
    private final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()
            +";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa",""));
    private final byte[] content={1,2,3};
    private final ErpTenantCopyTable signature=ErpTenantCopyTable.of("dcc_electronic_signature_image","签名","file_id","infra_file");
    private final ErpTenantCopyTable cover=ErpTenantCopyTable.of("showroom_product_revision","展品","cover_image","@url");

    @BeforeEach void prepare() {
        db.execute("CREATE TABLE system_users(id bigint,tenant_id bigint,deleted int)");
        db.execute("CREATE TABLE infra_file(id bigint primary key,config_id bigint,path varchar,creator varchar,deleted int)");
        db.execute("CREATE TABLE dcc_electronic_signature_image(tenant_id bigint,deleted int,file_id bigint,sha256 varchar)");
        db.execute("CREATE TABLE showroom_product_revision(tenant_id bigint,deleted int,cover_image varchar)");
        db.update("INSERT INTO infra_file VALUES(11,2,'signature.png',null,0),(12,2,'a b.png','50',0)");
        db.update("INSERT INTO dcc_electronic_signature_image VALUES(7,0,11,?),(8,0,99,null)",DigestUtil.sha256Hex(content));
        db.update("INSERT INTO showroom_product_revision VALUES(7,0,'/admin-api/infra/file/2/get/a%20b.png')");
    }

    @Test void sharedMetadataWithVerifiedBusinessBindingCopiesToIndependentDirectory() throws Exception {
        var plan=new BusinessCopyFiles(db,7,List.of(signature));
        assertEquals(1,plan.size());
        assertTrue(JsonUtils.toJsonString(plan.snapshot()).contains("signature.png"));
        var service=mock(FileService.class);
        var original=FileDO.builder().id(11L).name("signature.png").type("image/png").size(3L).path("signature.png").configId(2L).build();
        var created=FileDO.builder().id(22L).path("tenant-copy/8/unique/signature.png").configId(3L).build();
        when(service.getFile(11L)).thenReturn(original);
        when(service.getFileContent(2L,original.getPath())).thenReturn(content);
        when(service.createTenantCopyFile(content,original.getName(),original.getType())).thenReturn(22L);
        when(service.getFile(22L)).thenReturn(created);
        when(service.getFileContent(3L,created.getPath())).thenReturn(content);
        Map<String,Map<Long,Long>> ids=new HashMap<>();
        plan.copy(service,8,ids);
        assertEquals(Map.of(11L,22L),ids.get("infra_file"));
        created.setPath("tenant-copy/9/another.png");
        assertThrows(ErpOperationRejectedException.class,()->plan.copy(service,8,new HashMap<>()));
        when(service.getFileContent(2L,original.getPath())).thenReturn(new byte[]{3,2,1});
        assertTrue(assertThrows(ErpOperationRejectedException.class,()->plan.copy(service,8,new HashMap<>())).getMessage().contains("内容"));
    }

    @Test void requiresExactUrlAndSourceEvidenceAndRejectsAmbiguity() {
        db.update("INSERT INTO system_users VALUES(50,8,0)");
        assertThrows(ErpOperationRejectedException.class,()->new BusinessCopyFiles(db,7,List.of(cover)));
        db.update("UPDATE system_users SET tenant_id=7");
        assertEquals(1,new BusinessCopyFiles(db,7,List.of(cover)).size());
        db.update("INSERT INTO infra_file VALUES(13,2,'a b.png','50',0)");
        assertThrows(ErpOperationRejectedException.class,()->new BusinessCopyFiles(db,7,List.of(cover)));
    }

    @Test void snapshotSopSharesOneCopyWithTheCurrentFileAndRequiresSourceOwnership() {
        db.update("INSERT INTO system_users VALUES(50,7,0)");
        var plan=new BusinessCopyFiles(db,7,List.of(cover));
        String url="/admin-api/infra/file/2/get/a%20b.png";
        assertEquals(12L,plan.includeUrl("SOP",url));
        assertEquals(1,plan.size());
        assertThrows(ErpOperationRejectedException.class,()->plan.includeUrl("SOP","https://external.invalid/file.pdf"));
        assertThrows(ErpOperationRejectedException.class,()->plan.includeUrl("SOP","/admin-api/infra/file/2/get/signature.png"));
    }

    @Test void rejectsWrongExplicitOwnerAndMissingDigest() {
        db.execute("ALTER TABLE infra_file ADD COLUMN tenant_id bigint");
        db.update("UPDATE infra_file SET tenant_id=8");
        assertThrows(ErpOperationRejectedException.class,()->new BusinessCopyFiles(db,7,List.of(signature)));
        db.update("UPDATE infra_file SET tenant_id=7");
        db.update("UPDATE dcc_electronic_signature_image SET sha256=null");
        assertThrows(ErpOperationRejectedException.class,()->new BusinessCopyFiles(db,7,List.of(signature)));
    }
}
