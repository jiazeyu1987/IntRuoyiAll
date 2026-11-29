package cn.iocoder.yudao.module.mes.service.pro.batchrecordreport;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProBatchRecordNestedMaterialBoundaryTest {

    @Test
    void nestedDocxCellsRetainNumericLeadingNameThroughRecognition() throws Exception {
        byte[] bytes;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XWPFTable outer = document.createTable(3, 1);
            outer.getRow(0).getCell(0).setText("光固工序生产记录");
            outer.getRow(1).getCell(0).setText("☑非关键/特殊工序 □关键/特殊工序");
            var container = outer.getRow(2).getCell(0);
            try (var cursor = container.getParagraphs().get(0).getCTP().newCursor()) {
                XWPFTable nested = container.insertNewTbl(cursor);
                while (nested.getNumberOfRows() > 0) nested.removeRow(0);
                addRow(nested, "物料编码", "物料名称", "批号", "物料编码", "物料名称", "批号");
                addRow(nested, "A003.017.02.002.5001", "外套", "", "A001.02.033.106", "30atm压力表", "");
                addRow(nested, "A004.002.04.1008", "延长管（尼龙编织管）", "", "A001.03.003.1004", "光固胶", "");
                addRow(nested, "A006.001.1001", "旋转接头", "", "", "", "");
            }
            document.write(output);
            bytes = output.toByteArray();
        }

        var tables = new MesProBatchRecordDocParser().parseWord(bytes, "RE-PP-IDPR-01.docx");
        assertTrue(tables.stream().flatMap(t -> t.getRows().stream()).flatMap(List::stream)
                .anyMatch(c -> c.getText().contains("A001.02.033.106\t30atm压力表")),
                "DOCX parser must retain the actual nested cell separator");
        var recognition = new MesProBatchRecordTotalRecognitionExtractor().extract("RE-PP-IDPR-01.docx", tables);
        var inputs = recognition.processes().get(0).inputs();
        assertEquals(5, inputs.size());
        assertEquals("A001.02.033.106", inputs.get(1).code());
        assertEquals("30atm压力表", inputs.get(1).name());
        assertEquals("A006.001.1001", inputs.get(4).code());
    }

    @Test
    void nestedBatchCellsAreNotMaterialNamesOrAdditionalMaterialCodes() throws Exception {
        byte[] bytes;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XWPFTable outer = document.createTable(3, 1);
            outer.getRow(0).getCell(0).setText("TESTONLY边界工序生产记录");
            outer.getRow(1).getCell(0).setText("☑非关键/特殊工序 □关键/特殊工序");
            var container = outer.getRow(2).getCell(0);
            try (var cursor = container.getParagraphs().get(0).getCTP().newCursor()) {
                var nested = container.insertNewTbl(cursor);
                while (nested.getNumberOfRows() > 0) nested.removeRow(0);
                addRow(nested, "物料编码", "物料名称", "批号", "物料编码", "物料名称", "批号");
                addRow(nested, "A001.02.033.106", "30atm压力表", "TEST ONLY",
                        "A001.02.033.10630", "40atm压力表", "A009.01.001");
            }
            document.write(output);
            bytes = output.toByteArray();
        }
        var tables = new MesProBatchRecordDocParser().parseWord(bytes, "RE-PP-TESTONLY-01.docx");
        var result = new MesProBatchRecordTotalRecognitionExtractor().extract("RE-PP-TESTONLY-01.docx", tables);
        assertEquals(List.of(material("A001.02.033.106", "30atm压力表"),
                        material("A001.02.033.10630", "40atm压力表")),
                result.processes().get(0).inputs().stream().map(input -> material(input.code(), input.name())).toList());
        assertTrue(tables.stream().flatMap(t -> t.getRows().stream()).flatMap(List::stream)
                .anyMatch(c -> c.getText().contains("30atm压力表\tTEST ONLY")
                        && c.getText().contains("40atm压力表\tA009.01.001")),
                "batch values must remain available in the parsed source table");
    }

    @Test
    void structuredTextDoesNotTruncateRealLongCodeOrNumericLeadingNames() {
        var inputs = extract("物料编码\t物料名称\t批号\n"
                + "A001.02.033.10630\t40atm压力表\t\nA001.02.034.202\t2号弹簧\t");
        assertEquals(List.of(material("A001.02.033.10630", "40atm压力表"),
                material("A001.02.034.202", "2号弹簧")), inputs);
    }

    @Test
    void compactMaterialTextAndUnnumberedMaterialsKeepExistingMeaning() {
        assertEquals(List.of(material("A001.02.034.202", "弹簧"), material("无编号", "固化剂")),
                extract("物料编码物料名称批号A001.02.034.202弹簧/固化剂"));
        assertEquals(List.of(material("A001.02.034.202", "弹簧"), material("无编号", "固化剂")),
                extract("物料编码\t物料名称\t批号\nA001.02.034.202\t弹簧/\t固化剂\t"));
    }

    private static void addRow(XWPFTable table, String... values) {
        var row = table.createRow();
        while (row.getTableCells().size() < values.length) row.addNewTableCell();
        for (int i = 0; i < values.length; i++) row.getCell(i).setText(values[i]);
    }

    private static List<MesProBatchRecordProcessMaterialExtractor.ProcessMaterial> extract(String text) {
        var table = MesProBatchRecordParsedTable.builder().tableTitle("光固工序生产记录")
                .rows(List.of(List.of(MesProBatchRecordParsedCell.builder().text(text).build()))).build();
        return new MesProBatchRecordProcessMaterialExtractor().extract(List.of(table)).get(0).inputMaterials();
    }

    private static MesProBatchRecordProcessMaterialExtractor.ProcessMaterial material(String code, String name) {
        return new MesProBatchRecordProcessMaterialExtractor.ProcessMaterial(code, name);
    }
}
