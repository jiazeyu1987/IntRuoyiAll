package cn.iocoder.yudao.module.mes.service.pro.productionrelease.manager;

import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleasePageReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MesProductionReleaseTraceContractTest {

    @Test
    void completedTraceIncludesReleasedArchivedAndRejectedTerminalBatches() throws Exception {
        String source = Files.readString(sourcePath(
                "yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/batchrecord/"
                        + "MesProEdhrBatchExecutionMapper.java"), StandardCharsets.UTF_8);
        int start = source.indexOf("if (Boolean.TRUE.equals(reqVO.getCompletedTraceOnly()))");
        int end = source.indexOf("queryWrapper.notIn", start);
        String traceFilter = source.substring(start, end);

        assertTrue(traceFilter.contains("exists(releasedTransactionExistsSql())"));
        assertTrue(traceFilter.contains("BATCH_STATUS_ARCHIVED"));
        assertTrue(traceFilter.contains("BATCH_STATUS_REJECTED"));

        // The history filter now runs in SQL before pagination, not in a Java result predicate.
        var mapper = org.mockito.Mockito.mock(MesProEdhrReleaseTransactionMapper.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        var request = new MesProEdhrReleasePageReqVO();
        request.setCompletedTraceOnly(true);
        var query = mapper.buildReleaseListQuery(request, true);
        String predicate = query.getSqlSegment();
        assertTrue(predicate.contains("rt.release_status =") && predicate.contains(" OR b.status IN"), predicate);
        assertTrue(query.getParamNameValuePairs().values().containsAll(List.of("RELEASED", 40, 50, 60)));
    }

    private static Path sourcePath(String moduleRelativePath) {
        List<Path> candidates = new ArrayList<>();
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 8 && current != null; i++, current = current.getParent()) {
            candidates.add(current.resolve(moduleRelativePath));
            candidates.add(current.resolve("IntRuoyiBackend").resolve(moduleRelativePath));
        }
        return candidates.stream()
                .filter(Files::isRegularFile)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("source path not found: " + moduleRelativePath));
    }
}
