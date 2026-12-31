package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesPqcProjectNotificationMapper.Report;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Physical H2 commits and rollbacks, isolated from application databases. */
class MesPqcProjectNotificationAfterCommitTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate production;
    private MesPqcProjectNotificationMapper mapper;
    private NotifyMessageSendApi messages;
    private MesPqcProjectNotificationAfterCommit delivery;
    private ListAppender<ILoggingEvent> errors;
    private Logger logger;
    private final Report report = new Report(20L, "XM01", "MO101", "B001", "王明", "粗洗工序",
            LocalDateTime.of(2026, 12, 30, 9, 7, 5), new BigDecimal("40"));

    @BeforeEach
    void setUp() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:pqc_notification_" + UUID.randomUUID()
                + ";DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE production_event (id BIGINT PRIMARY KEY, pending BOOLEAN NOT NULL)");
        jdbc.execute("CREATE TABLE delivered_message (user_id BIGINT PRIMARY KEY)");
        var manager = new DataSourceTransactionManager(source);
        production = new TransactionTemplate(manager);
        mapper = mock(MesPqcProjectNotificationMapper.class);
        messages = mock(NotifyMessageSendApi.class);
        var service = new MesPqcProjectNotificationService(mock(DccProjectCodeMapper.class), mapper, messages);
        delivery = new MesPqcProjectNotificationAfterCommit(service, manager);
        TenantContextHolder.setTenantId(7L);
        logger = (Logger) LoggerFactory.getLogger(MesPqcProjectNotificationAfterCommit.class);
        errors = new ListAppender<>();
        errors.start();
        logger.addAppender(errors);
    }

    @AfterEach
    void tearDown() throws java.sql.SQLException {
        logger.detachAppender(errors);
        errors.stop();
        TenantContextHolder.clear();
        try (var connection = jdbc.getDataSource().getConnection();
             var statement = connection.createStatement()) {
            statement.execute("SHUTDOWN");
        }
    }

    private void eligible() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenAnswer(call -> {
            assertEquals(7L, TenantContextHolder.getTenantId());
            assertFalse(TenantContextHolder.isIgnore());
            // A separate connection proves this query runs after physical production commit.
            try (var connection = jdbc.getDataSource().getConnection();
                 var statement = connection.createStatement();
                 var rows = statement.executeQuery("SELECT pending FROM production_event WHERE id=300")) {
                assertTrue(rows.next(), "notification must see committed production event");
                return rows.getBoolean(1) ? report : null;
            }
        });
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of(51L, 52L));
        when(messages.sendSingleMessageIdempotentlyToAdmin(any())).thenAnswer(call -> {
            var request = (cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserIdempotentReqDTO)
                    call.getArgument(0);
            jdbc.update("INSERT INTO delivered_message VALUES (?)", request.getUserId());
            return request.getUserId();
        });
    }

    private void reportProduction() {
        production.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO production_event VALUES (300,TRUE)");
            delivery.schedule(101L, 300L);
            verifyNoInteractions(mapper, messages);
        });
    }

    @Test
    void sendsOnlyAfterPhysicalCommitAndCommitsMessagesInSeparateTransaction() {
        eligible();
        reportProduction();
        assertEquals(1, count("production_event"));
        assertEquals(2, count("delivered_message"));
        assertTrue(errors.list.isEmpty());
    }

    @Test
    void outerRollbackNeverReadsNotificationTablesOrSends() {
        assertThrows(IllegalStateException.class, () -> production.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO production_event VALUES (300,TRUE)");
            delivery.schedule(101L, 300L);
            throw new IllegalStateException("production failed after event creation");
        }));
        assertEquals(0, count("production_event"));
        verifyNoInteractions(mapper, messages);
        assertTrue(errors.list.isEmpty());
    }

    @Test
    void rollbackOnlySkipsNotificationEvenWhenProductionCallbackReturnsNormally() {
        production.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO production_event VALUES (300,TRUE)");
            delivery.schedule(101L, 300L);
            status.setRollbackOnly();
        });
        assertEquals(0, count("production_event"));
        verifyNoInteractions(mapper, messages);
    }

    @ParameterizedTest
    @ValueSource(strings = {"recipient-table", "template", "report-data", "send", "null-receipt", "zero-receipt"})
    void notificationFailuresPreserveCommittedProductionAndLogEvidence(String failure) {
        eligible();
        switch (failure) {
            case "recipient-table" -> when(mapper.selectRecipients(7L, 20L)).thenAnswer(call ->
                    jdbc.queryForList("SELECT user_id FROM mes_pqc_project_recipient", Long.class));
            case "template" -> doThrow(new IllegalStateException("MES_PQC_PROJECT_REPORTED template missing"))
                    .when(messages).sendSingleMessageIdempotentlyToAdmin(any());
            case "report-data" -> doReturn(
                    new Report(20L, "XM01", "MO101", "B001", null, report.processName(),
                            report.submittedAt(), report.productionQuantity()))
                    .when(mapper).selectFirstReport(7L, 101L, 300L);
            case "send" -> doThrow(new IllegalStateException("notification transport failed"))
                    .when(messages).sendSingleMessageIdempotentlyToAdmin(any());
            case "null-receipt" -> doReturn(null).when(messages).sendSingleMessageIdempotentlyToAdmin(any());
            case "zero-receipt" -> doReturn(0L).when(messages).sendSingleMessageIdempotentlyToAdmin(any());
            default -> fail("Unknown failure");
        }
        assertDoesNotThrow(this::reportProduction);
        assertEquals(1, count("production_event"));
        assertEquals(0, count("delivered_message"));
        assertEquals(1, errors.list.size());
        var error = errors.list.get(0);
        assertTrue(error.getFormattedMessage().contains("tenantId=7, activeOrderId=101, eventId=300"));
        assertNotNull(error.getThrowableProxy());
    }

    @Test
    void secondRecipientFailureRollsBackOnlyNotificationTransaction() {
        eligible();
        doAnswer(call -> {
            jdbc.update("INSERT INTO delivered_message VALUES (51)");
            return 81L;
        }).doThrow(new IllegalStateException("second recipient failed"))
                .when(messages).sendSingleMessageIdempotentlyToAdmin(any());
        assertDoesNotThrow(this::reportProduction);
        assertEquals(1, count("production_event"));
        assertEquals(0, count("delivered_message"));
        assertEquals(1, errors.list.size());
    }

    @Test
    void readsFinalPendingStateAndRestoresCallbackTenantAndIgnoreFlag() {
        eligible();
        production.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO production_event VALUES (300,TRUE)");
            delivery.schedule(101L, 300L);
            jdbc.update("UPDATE production_event SET pending=FALSE WHERE id=300");
            TenantContextHolder.setTenantId(8L);
            TenantContextHolder.setIgnore(true);
        });
        verify(mapper).selectFirstReport(7L, 101L, 300L);
        verify(mapper, never()).selectRecipients(any(), any());
        verifyNoInteractions(messages);
        assertEquals(8L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        assertTrue(errors.list.isEmpty());
    }

    @Test
    void noRecipientsKeepsProductionWithoutBroadcasting() {
        eligible();
        when(mapper.selectRecipients(7L, 20L)).thenReturn(List.of());
        reportProduction();
        verifyNoInteractions(messages);
        assertEquals(1, count("production_event"));
        assertTrue(errors.list.isEmpty());
    }

    @Test
    void failedDeliveryRestoresTenantContextAndDoesNotChangeCommittedResult() {
        when(mapper.selectFirstReport(7L, 101L, 300L)).thenAnswer(call -> {
            assertEquals(7L, TenantContextHolder.getTenantId());
            assertFalse(TenantContextHolder.isIgnore());
            throw new IllegalStateException("notification query failed");
        });
        assertDoesNotThrow(() -> production.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO production_event VALUES (300,TRUE)");
            delivery.schedule(101L, 300L);
            TenantContextHolder.setTenantId(8L);
            TenantContextHolder.setIgnore(true);
        }));
        assertEquals(1, count("production_event"));
        assertEquals(8L, TenantContextHolder.getTenantId());
        assertTrue(TenantContextHolder.isIgnore());
        assertEquals(1, errors.list.size());
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
