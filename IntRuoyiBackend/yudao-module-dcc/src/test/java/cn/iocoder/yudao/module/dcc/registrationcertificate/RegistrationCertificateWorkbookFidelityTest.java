package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.historicalimport.RegistrationCertificateWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationCertificateWorkbookFidelityTest {
    @Test
    void companyRowsKeepSlashYearTextMergedNamesAndNotes() throws Exception {
        try (var book = new XSSFWorkbook(); var bytes = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("公司证件");
            String[][] rows = {
                    {"序号","公司","证件名称","证件编号","首次批准日期","生效日期","有效期至","地址"},
                    {"1","原公司","营业执照","00123456789012345678","2016年或更早","2026.1.2","/"," 地址一\n地址二 ","保留附注"},
                    {"2",null,"经营许可证",null,null,null,null,null}
            };
            for (int r=0;r<rows.length;r++) {
                var row = sheet.createRow(r);
                for (int c=0;c<rows[r].length;c++) if(rows[r][c]!=null) row.createCell(c).setCellValue(rows[r][c]);
            }
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1,2,1,1));
            book.write(bytes);
            var result = new RegistrationCertificateWorkbook().readCompanyDocuments(new ByteArrayInputStream(bytes.toByteArray()));
            assertEquals(2,result.size());
            var first=result.get(0).values();
            assertEquals("/",first.get("有效期至"));
            assertEquals("2016年或更早",first.get("首次批准日期"));
            assertEquals(" 地址一\n地址二 ",first.get("地址"));
            assertEquals("00123456789012345678",first.get("证件编号"));
            assertEquals("保留附注",first.get("附注1"));
            assertEquals("原公司",result.get(1).values().get("公司"));
        }
    }

    @Test
    void originalWorkbookKeepsAllCertificateRowsAndSlashCells() throws Exception {
        String supplied = System.getProperty("registration.workbook");
        Assumptions.assumeTrue(supplied != null, "Provide the authorized source workbook for the full-file check");
        var reader = new RegistrationCertificateWorkbook();
        java.util.List<RegistrationCertificateWorkbook.Entry> entries;
        try(var input=Files.newInputStream(Path.of(supplied))) { entries=reader.read(input); }
        assertEquals(Map.of("国内注册证",119L,"CE证书",43L,"FDA证书",19L), entries.stream()
                .collect(Collectors.groupingBy(RegistrationCertificateWorkbook.Entry::sheet,Collectors.counting())));
        assertEquals(200,entries.stream().flatMap(e->e.facts().getHistoricalValues().values().stream()).filter("/"::equals).count());
        var row=entries.stream().filter(e->e.sheet().equals("FDA证书")&&e.row()==11).findFirst().orElseThrow();
        assertEquals("870.4450",row.facts().getHistoricalValues().get("法规监管代码"));
        try(var input=Files.newInputStream(Path.of(supplied))) {
            var company=reader.readCompanyDocuments(input);
            assertEquals(37,company.size());
            assertEquals("913100007895295174",company.get(0).values().get("证件编号"));
            assertEquals("/",company.get(0).values().get("有效期至"));
        }
    }
}
