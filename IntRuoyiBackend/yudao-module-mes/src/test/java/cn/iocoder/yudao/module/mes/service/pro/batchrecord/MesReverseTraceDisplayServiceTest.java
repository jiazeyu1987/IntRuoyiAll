package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesReverseTraceDisplayServiceTest {
    private final MesProcessPoolTeamEmployeeProfileMapper employees = mock(MesProcessPoolTeamEmployeeProfileMapper.class);
    private final AdminUserApi users = mock(AdminUserApi.class);
    private final MesReverseTraceDisplayService service = new MesReverseTraceDisplayService();
    MesReverseTraceDisplayServiceTest() {
        ReflectionTestUtils.setField(service, "employeeMapper", employees);
        ReflectionTestUtils.setField(service, "userApi", users);
    }

    @Test void separatesIdentityNamespacesAndPreservesQueryValues() {
        when(employees.selectById(7L)).thenReturn(new MesProcessPoolTeamEmployeeProfileDO().setEmployeeName("操作员张三"));
        when(users.getUser(7L)).thenReturn(new AdminUserRespDTO().setNickname("签名人李四"));
        CatalogItem employee = person("MES_EMPLOYEE_PROFILE");
        CatalogItem signer = person("SYSTEM_USER");
        CatalogItem device = new CatalogItem().setCategory(Category.EQUIPMENT)
                .setEvidenceKey("EQUIPMENT:PRODUCTION:deviceId:8").setSavedValue("8")
                .setSourceContext(Map.of("deviceName", "气密测试仪"));
        CatalogItem pqc = new CatalogItem().setCategory(Category.EQUIPMENT)
                .setEvidenceKey("EQUIPMENT:PQC:selectedEquipmentId:8").setSavedValue("8")
                .setSourceContext(Map.of("selectedEquipmentName", "检验仪"));
        service.describe(new CatalogResponse().setItems(List.of(employee, signer, device, pqc)));
        assertEquals("操作员张三", employee.getDisplayValue());
        assertEquals("签名人李四", signer.getDisplayValue());
        assertEquals("气密测试仪", device.getDisplayValue());
        assertEquals("检验仪", pqc.getDisplayValue());
        assertEquals("7", employee.getSavedValue());
        assertEquals("7", signer.getSavedValue());
        assertEquals("8", device.getSavedValue());
    }

    @Test void missingNameIsReportedInsteadOfDisplayingAnId() {
        assertThrows(ServiceException.class,
                () -> service.describe(new CatalogResponse().setItems(List.of(person("MES_EMPLOYEE_PROFILE")))));
    }

    @Test void systemUserIdIsNeverLookedUpAsAnEmployeeProfile() {
        when(users.getUser(9908100467L)).thenReturn(new AdminUserRespDTO().setNickname("生产操作员"));
        var actor = person("SYSTEM_USER").setSavedValue("9908100467")
                .setEvidenceKey("PERSON:SYSTEM_USER:actualEmployeeId:9908100467");
        service.describe(new CatalogResponse().setItems(List.of(actor)));
        assertEquals("生产操作员", actor.getDisplayValue());
        verifyNoInteractions(employees);
    }

    @Test void unknownIdentityDomainIsRejectedWithoutTryingOtherTables() {
        assertThrows(ServiceException.class,
                () -> service.describe(new CatalogResponse().setItems(List.of(person("UNKNOWN")))));
        verifyNoInteractions(employees, users);
    }

    private CatalogItem person(String namespace) {
        return new CatalogItem().setCategory(Category.PERSON).setSavedValue("7")
                .setEvidenceKey("PERSON:" + namespace + ":actor:7");
    }
}
