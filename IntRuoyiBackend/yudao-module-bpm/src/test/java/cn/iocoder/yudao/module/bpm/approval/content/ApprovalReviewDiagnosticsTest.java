package cn.iocoder.yudao.module.bpm.approval.content;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskReviewCommand;
import cn.iocoder.yudao.module.bpm.approval.core.ApprovalModuleCode;
import cn.iocoder.yudao.module.bpm.dal.dataobject.approval.BpmApprovalReviewPrepareDO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.UUID;
import java.util.List;
import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;

class ApprovalReviewDiagnosticsTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger(ApprovalReviewDiagnostics.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final String key = UUID.randomUUID().toString();
    private final String prepare = UUID.randomUUID().toString();

    @BeforeEach void attach() {
        TenantContextHolder.setTenantId(7L);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach void detach() {
        logger.detachAppender(appender);
        appender.stop();
        TenantContextHolder.clear();
    }

    @Test void failurePreservesCauseAndLocationsWithoutMessagesOrSensitiveCommandData() {
        var sql = new SQLException("password=secret-sql-value", "40001", 1213);
        var original = new IllegalStateException("PIN=888888 body=private-business-content", sql);
        var command = new ApprovalTaskReviewCommand().setIdempotencyKey(key).setPrepareId(prepare)
                .setSourceTaskId("617").setSignaturePassword("private-credential").setReason("private-opinion");
        var thrown = assertThrows(IllegalStateException.class, () ->
                ApprovalReviewDiagnostics.observe("REVIEW_REQUEST", 9L, command, diagnostic -> {
                    diagnostic.stage("DOMAIN_DECISION");
                    throw original;
                }));
        assertSame(original, thrown);
        String text = logs();
        for (String expected : new String[]{"key=" + key, "prepareId=" + prepare, "tenantId=7", "actorId=9",
                "taskId=617", "event=FAILED stage=DOMAIN_DECISION", "stageMs=", "elapsedMs=",
                "java.sql.SQLException", "sqlState=40001", "vendorCode=1213", "ApprovalReviewDiagnosticsTest.java:"}) {
            assertTrue(text.contains(expected), expected);
        }
        for (String secret : new String[]{"secret-sql-value", "888888", "private-business-content", "private-credential", "private-opinion"}) {
            assertFalse(text.contains(secret), secret);
        }
        assertTrue(appender.list.stream().allMatch(event -> event.getThrowableProxy() == null));
    }

    @Test void methodReturnIsNotReportedAsCommitBeforePhysicalTransactionCompletes() {
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source()));
        tx.execute(status -> {
            ApprovalReviewDiagnostics.observe("REVIEW_TRANSACTION", 9L, key, prepare, "617", diagnostic -> {
                diagnostic.observeTransaction();
                diagnostic.references(57L, 58L, 6000L, 7000L);
                diagnostic.stage("INSERT_RECEIPT");
                return true;
            });
            assertTrue(logs().contains("event=METHOD_RETURN"));
            assertFalse(logs().contains("outcome=COMMITTED"));
            return null;
        });
        assertTrue(logs().contains("event=TRANSACTION_COMPLETED stage=INSERT_RECEIPT outcome=COMMITTED"));
        assertTrue(logs().contains("batchId=57 releaseId=58 signatureId=6000 receiptId=7000"));
    }

    @Test void thrownFailureRecordsActualRollbackAndFailedStage() {
        var tx = new TransactionTemplate(new DataSourceTransactionManager(source()));
        assertThrows(IllegalStateException.class, () -> tx.execute(status ->
                ApprovalReviewDiagnostics.observe("REVIEW_TRANSACTION", 9L, key, prepare, "617", diagnostic -> {
                    diagnostic.observeTransaction();
                    diagnostic.stage("APPEND_RECEIPT_AUDIT");
                    throw new IllegalStateException("sensitive-error-message");
                })));
        assertTrue(logs().contains("event=FAILED stage=APPEND_RECEIPT_AUDIT"));
        assertTrue(logs().contains("event=TRANSACTION_COMPLETED stage=APPEND_RECEIPT_AUDIT outcome=ROLLED_BACK"));
        assertFalse(logs().contains("outcome=COMMITTED"));
        assertFalse(logs().contains("sensitive-error-message"));
    }

    @Test void commitFailureIsCaughtOutsideExecutorAndNeverReportedAsCommitted() {
        var manager = new DataSourceTransactionManager(source()) {
            @Override protected void doCommit(DefaultTransactionStatus status) {
                throw new TransactionSystemException("sensitive-commit-message", new SQLException("secret", "08006", 0));
            }
        };
        var tx = new TransactionTemplate(manager);
        assertThrows(TransactionSystemException.class, () ->
                ApprovalReviewDiagnostics.observe("REVIEW_REQUEST", 9L, key, prepare, "617", outer -> {
                    outer.stage("EXECUTE_TRANSACTION");
                    return tx.execute(status -> ApprovalReviewDiagnostics.observe("REVIEW_TRANSACTION", 9L, key, prepare, "617", inner -> {
                        inner.observeTransaction();
                        return true;
                    }));
                }));
        assertTrue(logs().contains("event=FAILED stage=EXECUTE_TRANSACTION"));
        assertTrue(logs().contains("outcome=UNKNOWN"));
        assertTrue(logs().contains("sqlState=08006"));
        assertFalse(logs().contains("outcome=COMMITTED"));
        assertFalse(logs().contains("sensitive-commit-message"));
    }

    @Test void receiptAbsenceRemainsExplicitlyUnconfirmedAndInvalidIdentifiersAreNotLogged() {
        var result = ApprovalReviewDiagnostics.observe("RECEIPT_QUERY", 9L, "token=credential\nforged", "secret-prepare", "private-task", diagnostic -> {
            diagnostic.outcome("NOT_FOUND_UNCONFIRMED");
            return null;
        });
        assertNull(result);
        assertTrue(logs().contains("outcome=NOT_FOUND_UNCONFIRMED"));
        assertTrue(logs().contains("key=INVALID prepareId=INVALID taskId=INVALID"));
        assertFalse(logs().contains("credential"));
        assertFalse(logs().contains("secret-prepare"));
        assertFalse(logs().contains("private-task"));
    }

    @Test void nestedScopesShareRequestAttemptButLaterRetryDoesNotInheritItAfterFailure() {
        assertThrows(IllegalStateException.class, () -> ApprovalReviewDiagnostics.observe("REVIEW_REQUEST", 9L, key, prepare, "617", outer ->
                ApprovalReviewDiagnostics.observe("REVIEW_TRANSACTION", 9L, key, prepare, "617", inner -> {
                    throw new IllegalStateException("private-message");
                })));
        var attempts = appender.list.stream().map(ILoggingEvent::getFormattedMessage)
                .map(line -> line.split(" attemptId=")[1].split(" ")[0]).distinct().toList();
        assertEquals(1, attempts.size());
        appender.list.clear();
        ApprovalReviewDiagnostics.observe("REVIEW_REQUEST", 9L, key, prepare, "617", diagnostic -> true);
        assertFalse(logs().contains("attemptId=" + attempts.get(0)));
    }

    @Test void previewLinksTheSavedPrepareAndSeparatesStorageFailureFromContentFailure() {
        var resolver = mock(ApprovalContentResolver.class);
        var prepares = mock(ApprovalReviewPrepareService.class);
        when(resolver.moduleCode()).thenReturn(ApprovalModuleCode.EDHR);
        var service = new ApprovalReviewPreviewService(new ApprovalContentResolverRegistry(List.of(resolver)), prepares);
        var content = mock(PreparedApprovalContent.class);
        when(resolver.prepare(9L, "EDHR_WORK_TASK", "82", null)).thenReturn(content);
        var row = new BpmApprovalReviewPrepareDO();
        row.setPrepareId(prepare);
        row.setExpiresAt(java.time.LocalDateTime.of(2026, 12, 20, 1, 0));
        var failure = new IllegalStateException("private-storage-data");
        when(prepares.insert(9L, content)).thenReturn(row).thenThrow(failure);
        assertEquals(prepare, service.preview(9L, ApprovalModuleCode.EDHR, "EDHR_WORK_TASK", "82", null).prepareId());
        assertTrue(logs().contains("event=PREVIEW_CREATED stage=PERSIST_PREVIEW createdPrepareId=" + prepare));
        appender.list.clear();
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> service.preview(9L, ApprovalModuleCode.EDHR, "EDHR_WORK_TASK", "82", null)));
        assertTrue(logs().contains("taskId=82 event=FAILED stage=PERSIST_PREVIEW"));
        assertFalse(logs().contains("PREVIEW_CREATED"));
        assertFalse(logs().contains("private-storage-data"));
    }

    @Test void failureCheckpointsBelongOnlyToTheirOwnStageAndSpan() {
        assertThrows(IllegalStateException.class, () -> ApprovalReviewDiagnostics.observe("OUTER", 9L, key, prepare, "82", outer -> {
            ApprovalReviewDiagnostics.checkpoint("PREVIOUS_STAGE");
            outer.stage("RESOLVE_CONTENT");
            return ApprovalReviewDiagnostics.observe("INNER", 9L, null, null, "82", inner -> {
                ApprovalReviewDiagnostics.checkpoint("SCHEMA_TOO_FEW_ITEMS", "$.items[2].pickListSources");
                throw new IllegalStateException("sensitive");
            });
        }));
        assertTrue(logs().contains("check=SCHEMA_TOO_FEW_ITEMS field=$.items[2].pickListSources"));
        assertEquals(1, appender.list.stream().filter(e -> e.getFormattedMessage().contains(" check=")).count());
        assertFalse(logs().contains("PREVIOUS_STAGE"));
        assertThrows(IllegalArgumentException.class, () -> ApprovalReviewDiagnostics.observe("RETRY", 9L, key, prepare, "82", retry -> {
            ApprovalReviewDiagnostics.checkpoint("secret\nforged", "$.secret\nforged");
            retry.previewCreated("secret-prepare");
            throw new IllegalArgumentException("secret");
        }));
        assertFalse(logs().contains("secret"));
        assertTrue(logs().contains("check=INVALID"));
        assertTrue(logs().contains("createdPrepareId=INVALID"));
    }

    private DriverManagerDataSource source() {
        return new DriverManagerDataSource("jdbc:h2:mem:approval_diag_" + UUID.randomUUID(), "sa", "");
    }

    private String logs() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage).reduce("", (a, b) -> a + "\n" + b);
    }
}
