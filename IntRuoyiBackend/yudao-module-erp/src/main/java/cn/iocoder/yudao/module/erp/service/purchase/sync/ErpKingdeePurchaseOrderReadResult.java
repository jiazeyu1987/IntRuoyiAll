package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.util.List;

/** Batch reads keep rejected documents separate from complete, importable orders. */
public record ErpKingdeePurchaseOrderReadResult(List<ErpKingdeePurchaseOrder> orders, List<Failure> failures) {
    public ErpKingdeePurchaseOrderReadResult {
        orders = List.copyOf(orders);
        failures = List.copyOf(failures);
    }

    public record Failure(String fid, String billNo, RuntimeException cause) {}
}
