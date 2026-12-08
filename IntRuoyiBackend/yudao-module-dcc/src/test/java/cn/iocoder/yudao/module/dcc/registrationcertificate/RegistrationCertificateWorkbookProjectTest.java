package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.historicalimport.RegistrationCertificateWorkbookImportService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.migration.DccRegistrationCertificateMigrationService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RegistrationCertificateWorkbookProjectTest {
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @ParameterizedTest
    @CsvSource({"DOMESTIC,false", "DOMESTIC,true", "CE,false", "CE,true", "FDA,false", "FDA,true"})
    void optionalProjectIsPersistedAsSystemIdentityWithoutProduct(String type, boolean selected) throws Exception {
        TenantContextHolder.setTenantId(11L);
        var jdbc = mock(JdbcTemplate.class);
        var migration = mock(DccRegistrationCertificateMigrationService.class);
        var validator = mock(DccRegistrationCertificatePrerequisiteValidator.class);
        when(jdbc.queryForList(contains("mdm_enterprise"), eq(Long.class), eq(11L), eq("Company"))).thenReturn(List.of(21L));
        if (selected) {
            when(jdbc.queryForList(contains("dcc_project_code"), eq(Long.class), eq(11L), eq("P-001"))).thenReturn(List.of(31L));
            when(validator.validateProjectCode(11L, 41L, 31L, null)).thenReturn(
                    DccProjectCodeDO.builder().id(31L).projectCode("P-001").build());
        }
        when(migration.commitWorkbookRows(eq(11L), eq(41L), anyString(), anyString(), anyList()))
                .thenReturn(new DccRegistrationCertificateMigrationService.Result(1,0,1));
        var service = new RegistrationCertificateWorkbookImportService(jdbc, migration, validator);
        service.importFile(workbook(type, selected ? "P-001" : null), 41L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DccRegistrationCertificateMigrationService.WorkbookRow>> rows = ArgumentCaptor.forClass(List.class);
        verify(migration).commitWorkbookRows(eq(11L), eq(41L), anyString(), anyString(), rows.capture());
        var row = rows.getValue().get(0);
        assertNull(row.command().productMasterId());
        assertNull(row.facts().getProjectProducts());
        assertEquals(selected ? 31L : null, row.command().projectCodeId());
        assertEquals(selected ? List.of(31L) : List.of(), row.facts().getProjectCodeIds());
        if (!selected) verifyNoInteractions(validator);
    }

    @ParameterizedTest
    @CsvSource({"DOMESTIC,0", "DOMESTIC,2", "CE,0", "CE,2", "FDA,0", "FDA,2"})
    void missingOrAmbiguousProjectAbortsBeforeCommit(String type, int matches) throws Exception {
        TenantContextHolder.setTenantId(11L);
        var jdbc = mock(JdbcTemplate.class);
        var migration = mock(DccRegistrationCertificateMigrationService.class);
        var validator = mock(DccRegistrationCertificatePrerequisiteValidator.class);
        when(jdbc.queryForList(contains("mdm_enterprise"), eq(Long.class), eq(11L), eq("Company"))).thenReturn(List.of(21L));
        when(jdbc.queryForList(contains("dcc_project_code"), eq(Long.class), eq(11L), eq("P-001")))
                .thenReturn(matches == 0 ? List.of() : List.of(31L,32L));
        var service = new RegistrationCertificateWorkbookImportService(jdbc, migration, validator);
        assertTrue(assertThrows(ServiceException.class, () -> service.importFile(workbook(type,"P-001"),41L))
                .getMessage().contains("项目代码须唯一匹配"));
        verifyNoInteractions(migration, validator);
    }

    private static MockMultipartFile workbook(String type, String project) throws Exception {
        try (var book = new XSSFWorkbook(); var bytes = new ByteArrayOutputStream()) {
            var domestic = book.createSheet("国内注册证");
            set(domestic,0,0,"公司名称","项目代码","产品名称","注册证号","首次获证日期","生效日期","有效期至","类别","备注");
            var ce = book.createSheet("CE证书");
            set(ce,0,0,"No","公司名称 Company Name","Product Name (English)","Trademark","Product Name (Chinese)","MDR Certificate");
            set(ce,0,11,"MDD Certificate"); set(ce,0,18,"CE Marker"); set(ce,0,19,"项目代码");
            set(ce,1,5,"Class");set(ce,1,7,"Certificate No","Issue Date","Expiry Date","EMDN Code","Class");
            set(ce,2,12,"Certificate No","Initial Issue Date","Expiry Date","Extension Letter No","Issue Date","Expiry Date");
            var fda = book.createSheet("FDA证书");
            set(fda,0,0,"K holder","No.","K number","Listing number","Product name in EN","Product name in CN","Product code","Class","Regulation number","Cleared /exempt listing date","File No.","Listing status","Remark","项目代码");
            if ("DOMESTIC".equals(type)) set(domestic,1,0,"Company",project,"Product","CERT-1","2020-01-01","2020-01-02","2030-01-01","II");
            if ("CE".equals(type)) { set(ce,3,0,"1","Company","Product EN",null,"Product");set(ce,3,19,project); }
            if ("FDA".equals(type)) { set(fda,1,0,"Company","1","K1",null,"Product EN","Product");set(fda,1,13,project); }
            book.write(bytes);
            return new MockMultipartFile("file","certificates.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",bytes.toByteArray());
        }
    }

    private static void set(org.apache.poi.ss.usermodel.Sheet sheet, int row, int col, String... values) {
        var target=sheet.getRow(row);if(target==null)target=sheet.createRow(row);
        for(int i=0;i<values.length;i++)if(values[i]!=null)target.createCell(col+i).setCellValue(values[i]);
    }
}
