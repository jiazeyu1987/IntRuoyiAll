package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementLotNumberMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.ReplacementLotNumberMapper.Source;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.SplittableRandom;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 仅登记批号对照，不更改 ERP 原行。草稿试算不占用正式号码。 */
@Service
@RequiredArgsConstructor
public class ReplacementLotRegistry {
    private final ReplacementLotNumberMapper mapper;

    public String preview(Source source, Set<String> excluded) {
        return resolve(source, excluded, false);
    }

    // 同一来源可在多个订单中同时读取。独立短事务使并发竞争后能读到已提交的胜出号码。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public String issue(Source source, Set<String> excluded) {
        return resolve(source, excluded, true);
    }

    private String resolve(Source source, Set<String> excluded, boolean persist) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        String known = mapper.find(tenant, source);
        if (known != null) return known;
        var candidates = new Candidates(source);
        String first = candidates.current();
        String number = first;
        do {
            if (!number.equals(source.lot()) && !excluded.contains(number) && !mapper.occupied(tenant, number)) {
                if (!persist) return number;
                mapper.reserve(tenant, source, number);
                String saved = mapper.find(tenant, source);
                if (saved != null) return saved;
            }
            number = candidates.next();
        } while (!number.equals(first));
        // 最后一个号码可能刚好由相同来源的并发请求占用。
        if (persist) {
            String winner = mapper.find(tenant, source);
            if (winner != null) return winner;
        }
        throw invalidParamException("原批号 {} 对应格式的等长映射批号已用完", source.lot());
    }

    /** 同一关系从同一候选值开始。冲突时按位进位，完整遍历可用编号，保留数字、字母大小写和分隔符位置。 */
    private static final class Candidates {
        private final int[] value;
        private final int[] base;
        private final int[] radix;

        Candidates(Source source) {
            value = source.lot().codePoints().toArray();
            base = new int[value.length];
            radix = new int[value.length];
            var random = new SplittableRandom(source.hashCode());
            boolean variable = false;
            for (int i = 0; i < value.length; i++) {
                int c = value[i];
                if (Character.isDigit(c)) {
                    base[i] = '0';
                    radix[i] = 10;
                } else if (Character.isLetter(c)) {
                    base[i] = Character.isLowerCase(c) ? 'a' : 'A';
                    radix[i] = 26;
                } else {
                    continue;
                }
                variable = true;
                value[i] = base[i] + random.nextInt(radix[i]);
            }
            // 纯符号原批号也需要一个不同的等长号码。
            if (!variable) {
                int last = value.length - 1;
                base[last] = 'A';
                radix[last] = 26;
                value[last] = base[last] + random.nextInt(radix[last]);
            }
        }

        String current() {
            return new String(value, 0, value.length);
        }

        String next() {
            for (int i = value.length - 1; i >= 0; i--) {
                if (radix[i] == 0) continue;
                if (++value[i] < base[i] + radix[i]) break;
                value[i] = base[i];
            }
            return current();
        }
    }
}
