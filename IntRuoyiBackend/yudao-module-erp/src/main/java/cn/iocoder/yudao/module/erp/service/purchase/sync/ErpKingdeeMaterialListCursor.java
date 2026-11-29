package cn.iocoder.yudao.module.erp.service.purchase.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;

/** Seek comparisons use the ERP fields and collation used by ORDER BY. */
public record ErpKingdeeMaterialListCursor(String billNo, String orderNo, Integer lineNo, String childCode) {
    public ErpKingdeeMaterialListCursor {
        if (billNo == null || billNo.isBlank() || orderNo == null || orderNo.isBlank()
                || childCode == null || childCode.isBlank() || lineNo == null || lineNo <= 0)
            throw new IllegalArgumentException("Invalid material list cursor");
    }
    public static ErpKingdeeMaterialListCursor of(ErpKingdeeProductionMaterialList row) {
        return new ErpKingdeeMaterialListCursor(row.getBillNo(), row.getProductionOrderNo(),
                row.getProductionOrderLineNo(), row.getChildMaterialCode());
    }
    public static ErpKingdeeMaterialListCursor parse(String json) {
        JsonNode n = JsonUtils.parseTree(json);
        if (n == null || !n.isArray() || n.size() != 4 || !n.get(0).isTextual()
                || !n.get(1).isTextual() || !n.get(2).isIntegralNumber()
                || !n.get(2).canConvertToInt() || !n.get(3).isTextual())
            throw new IllegalArgumentException("Cursor requires exactly four typed elements");
        return new ErpKingdeeMaterialListCursor(n.get(0).textValue(), n.get(1).textValue(),
                n.get(2).intValue(), n.get(3).textValue());
    }
    public String toJson() { return JsonUtils.toJsonString(Arrays.asList(billNo, orderNo, lineNo, childCode)); }
    private static String quote(String s) { return "'" + s.replace("'", "''") + "'"; }
    public String filterAfter() {
        String b = quote(billNo), o = quote(orderNo), c = quote(childCode);
        return "((FBillNo > " + b + ") or (FBillNo = " + b + " and FMoBillNo > " + o
                + ") or (FBillNo = " + b + " and FMoBillNo = " + o + " and FMoEntrySeq > " + lineNo
                + ") or (FBillNo = " + b + " and FMoBillNo = " + o + " and FMoEntrySeq = " + lineNo
                + " and FMaterialID2.FNumber > " + c + "))";
    }
}
