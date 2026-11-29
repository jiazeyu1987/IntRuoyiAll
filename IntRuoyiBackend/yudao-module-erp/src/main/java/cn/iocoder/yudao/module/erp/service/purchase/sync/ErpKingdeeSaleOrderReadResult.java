package cn.iocoder.yudao.module.erp.service.purchase.sync;

import java.util.List;

/** Batch reads keep rejected documents separate from complete, importable orders. */
public record ErpKingdeeSaleOrderReadResult(List<ErpKingdeeSaleOrder> orders, List<Failure> failures) {
    public ErpKingdeeSaleOrderReadResult {
        orders = List.copyOf(orders);
        failures = List.copyOf(failures);
    }

    public record Failure(String fid, String billNo, RuntimeException cause) {}
}
