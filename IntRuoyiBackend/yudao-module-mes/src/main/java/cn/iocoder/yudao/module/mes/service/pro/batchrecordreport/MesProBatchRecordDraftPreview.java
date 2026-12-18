package cn.iocoder.yudao.module.mes.service.pro.batchrecordreport;

import java.util.List;

/** 只读预览；确认时由服务器重新解析和比对，不接受客户端传回的绑定或差异。 */
public record MesProBatchRecordDraftPreview(
        String snapshotToken, String currentVersionNo, String targetVersionNo,
        String routeName, String activeRouteVersionNo, String candidateVersionNo,
        List<Table> tables, List<Change> changes, List<String> blockers) {

    public record Table(Integer index, String title, List<List<Cell>> rows) {
        static Table from(MesProBatchRecordParsedTable table) {
            return new Table(table.getSourceTableIndex(), table.getTableTitle(), table.getRows().stream()
                    .map(row -> row.stream().map(cell -> new Cell(cell.getText(), cell.getRowSpan(),
                            cell.getColSpan(), cell.isFillable())).toList()).toList());
        }
    }

    public record Cell(String text, int rowSpan, int colSpan, boolean fillable) {}

    public record Change(String item, String before, String after, String type) {
        static Change compare(String item, String before, String after) {
            return new Change(item, before, after, java.util.Objects.equals(before, after) ? "UNCHANGED"
                    : before == null ? "ADDED" : after == null ? "REMOVED" : "CHANGED");
        }
    }
}
