package cn.iocoder.yudao.module.mes.service.pro.batchrecord;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDossierFileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderDossierFileMapper;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MesReleasedAttachmentFieldProviderTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); TenantContextHolder.clear(); }
    @Test void correctionPreservesOriginalAndRejectsForeignVersions() {
        TenantContextHolder.setTenantId(1L);
        var actor=new LoginUser(); actor.setId(21L); actor.setTenantId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,List.of()));
        var originals=mock(MesProcessPoolActiveOrderDossierFileMapper.class);
        var files=mock(MesReleasedAttachmentFileMapper.class);
        var source=new MesProcessPoolActiveOrderDossierFileDO();
        source.setId(7L); source.setActiveOrderId(10L); source.setCategoryKey("OTHER_FILE"); source.setFileId(70L); source.setFileName("signed.pdf");
        when(originals.selectListByActiveOrderId(10L)).thenReturn(List.of(source));
        var row=new MesReleasedAttachmentFileDO(); row.setId(8L); row.setBatchId(100L); row.setActiveOrderId(10L);
        row.setTenantId(1L);
        row.setSourceAttachmentId(7L); row.setCategoryKey("OTHER_FILE"); row.setActorId(21L);
        when(files.selectById(8L)).thenReturn(row);
        var view=new MesTeamLeaderActiveOrderDetailRespVO().setActiveOrderId(10L);
        var provider=new MesReleasedAttachmentFieldProvider(originals,files);
        var field=provider.fields(100L,view).stream().filter(f->f.identity().equals(MesReleasedAttachmentFieldProvider.identity("OTHER_FILE",7L))).findFirst().orElseThrow();
        var value=Map.of("attachmentVersionId",8L);
        assertDoesNotThrow(()->field.validate().accept(value));
        field.apply().accept(value);
        assertEquals(70L,source.getFileId()); assertEquals("signed.pdf",source.getFileName());
        assertEquals(value,view.getReleasedAttachmentCorrections().get(field.identity()));
        row.setBatchId(101L); assertThrows(RuntimeException.class,()->field.validate().accept(value));
        row.setBatchId(100L); row.setActorId(22L); assertThrows(RuntimeException.class,()->field.validate().accept(value));
        row.setActorId(21L); row.setSourceAttachmentId(0L); assertThrows(RuntimeException.class,()->field.validate().accept(value));
        row.setSourceAttachmentId(7L); row.setTenantId(2L); assertThrows(RuntimeException.class,()->field.validate().accept(value));
        verify(originals,never()).deleteById(anyLong());
        verify(originals,never()).updateById(any(MesProcessPoolActiveOrderDossierFileDO.class));
    }
}
