package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementStatisticsMapper.Order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

public final class ReplacementStatistics {
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private ReplacementStatistics() {}

    public enum Basis {
        JOINED, COMPLETED, PRODUCTION, MARKET, BILL;

        LocalDateTime time(Order o) {
            return switch (this) {
                case JOINED -> o.getJoined();
                case COMPLETED -> o.getCompleted();
                case PRODUCTION -> o.getProduction();
                case MARKET -> o.getMarket();
                case BILL -> throw new IllegalArgumentException("单据日期须逐行判断");
            };
        }
    }

    public record Reference(String id, String code, String joined, String completed, String production, String market) {
        static Reference of(Order o) {
            return new Reference(o.getActiveOrderId().toString(), o.getCode(), display(o.getJoined()),
                    display(o.getCompleted()), display(o.getProduction()), display(o.getMarket()));
        }
    }

    public record Document(boolean supplement, Long header, Long item, String bill) {}
    public record Material(Long processId, String process, String input, String actual, String name) {}
    public record Entry(Order order, Material material, Document source, String lot, String number,
                        BigDecimal quantity, String unit) {}
    public record Line(String orderCode, String includedAt, String bill, String date, String lot, String number,
                       boolean supplement, String quantity, boolean shared, boolean preview) {}
    public record Summary(String process, String input, String inputName, String actual, String actualName, String unit,
                          long orderCount, long lotCount, String picked, String supplied, List<Line> lines) {}
    public record Result(int orders, int sources, List<Summary> rows) {}

    public record Period(Basis basis, LocalDateTime start, LocalDateTime end) {
        boolean includes(Order order) {
            return basis == Basis.BILL || contains(basis.time(order));
        }

        boolean includes(Document source, LocalDateTime date) {
            if (basis != Basis.BILL) return true;
            if (date == null) throw invalidParamException("单据 {} 缺少单据日期，无法判断统计范围", source.bill());
            if (date.toLocalTime().equals(LocalTime.MIDNIGHT) && start.toLocalDate().equals(date.toLocalDate())
                    && !start.toLocalTime().equals(LocalTime.MIDNIGHT) && !start.isAfter(end)) {
                throw invalidParamException("单据 {} 只记录到日期，无法判断当天先后。请从当天零点起统计，或改按订单节点统计", source.bill());
            }
            return contains(date);
        }

        private boolean contains(LocalDateTime value) {
            return value != null && !value.isBefore(start) && !value.isAfter(end);
        }
    }

    // 同一分录可供不同工艺输入引用。每组只计一次，同单同批的不同分录仍分别保留。
    private record Group(Long processId, String input, String actual, String unit) {}

    static Result summarize(List<Entry> entries, Period period, Map<Document, LocalDateTime> dates,
                            Map<String, String> inputNames) {
        var groups = new LinkedHashMap<Group, Map<Document, Entry>>();
        var references = new HashMap<Document, Integer>();
        var orders = new HashSet<Long>();
        for (var row : entries) {
            if (!period.includes(row.order()) || !period.includes(row.source(), dates.get(row.source()))) continue;
            var m = row.material();
            var key = new Group(m.processId(), m.input(), m.actual(), row.unit());
            var before = groups.computeIfAbsent(key, ignored -> new LinkedHashMap<>()).putIfAbsent(row.source(), row);
            if (before != null) {
                if (!before.equals(row)) throw invalidParamException("单据 {} 同一分录的映射信息不一致", row.source().bill());
                continue;
            }
            orders.add(row.order().getActiveOrderId());
            references.merge(row.source(), 1, Integer::sum);
        }
        List<Summary> rows = new ArrayList<>();
        for (var group : groups.entrySet()) {
            var values = group.getValue().values();
            var m = values.iterator().next().material();
            var lines = values.stream().map(r -> new Line(r.order().getCode(),
                    period.basis() == Basis.BILL ? billTime(dates.get(r.source())) : display(period.basis().time(r.order())),
                    r.source().bill(),
                    billTime(dates.get(r.source())), r.lot(), r.number(), r.source().supplement(),
                    amount(r.quantity()), references.get(r.source()) > 1, r.order().getReceiptId() == null)).toList();
            rows.add(new Summary(m.process(), m.input(), inputNames.get(m.input()), m.actual(), m.name(),
                    group.getKey().unit(), values.stream().map(e -> e.order().getActiveOrderId()).distinct().count(),
                    values.stream().map(Entry::number).filter(Objects::nonNull).distinct().count(),
                    sum(values, false), sum(values, true), lines));
        }
        return new Result(orders.size(), references.size(), rows);
    }

    private static String sum(Collection<Entry> values, boolean supplement) {
        var amounts = values.stream().filter(r -> r.source().supplement() == supplement)
                .map(Entry::quantity).toList();
        if (amounts.stream().anyMatch(Objects::isNull)) return null;
        return amount(amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static String amount(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private static String billTime(LocalDateTime date) {
        return date != null && date.toLocalTime().equals(LocalTime.MIDNIGHT)
                ? date.toLocalDate().toString() : display(date);
    }

    private static String display(LocalDateTime value) {
        return value == null ? null : value.format(DISPLAY);
    }
}
