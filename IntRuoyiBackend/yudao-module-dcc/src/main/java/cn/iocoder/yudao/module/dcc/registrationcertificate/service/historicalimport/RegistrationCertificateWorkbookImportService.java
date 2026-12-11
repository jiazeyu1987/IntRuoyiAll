package cn.iocoder.yudao.module.dcc.registrationcertificate.service.historicalimport;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.migration.DccRegistrationCertificateMigrationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.migration.DccRegistrationCertificateMigrationService.RowCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.migration.DccRegistrationCertificateMigrationService.WorkbookRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

@Service
@RequiredArgsConstructor
public class RegistrationCertificateWorkbookImportService {
    private final JdbcTemplate jdbc;
    private final DccRegistrationCertificateMigrationService migration;
    private final cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator validator;

    public record ImportResult(Map<String,Integer> sheetCounts, int inserted, int existing,
                               int restored, int companyInserted, int companyExisting) {}

    @org.springframework.transaction.annotation.Transactional(rollbackFor = Exception.class)
    public ImportResult importFile(MultipartFile file, Long actor) throws IOException {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024)
            throw invalidParamException("请选择不超过 10 MB 的注册证 Excel 文件");
        byte[] bytes = file.getBytes();
        List<RegistrationCertificateWorkbook.Entry> entries;
        List<RegistrationCertificateWorkbook.CompanyDocument> companyDocuments;
        try {
            entries = new RegistrationCertificateWorkbook().read(new ByteArrayInputStream(bytes));
            companyDocuments = new RegistrationCertificateWorkbook().readCompanyDocuments(new ByteArrayInputStream(bytes));
        } catch (IOException | org.apache.poi.UnsupportedFileFormatException | org.apache.poi.ooxml.POIXMLException ex) {
            throw invalidParamException("无法读取工作簿，请上传有效的 .xlsx 文件：" + ex.getMessage());
        }
        long tenant = TenantContextHolder.getRequiredTenantId();
        Map<String,Long> companies = new HashMap<>();
        Map<String,Integer> counts = new LinkedHashMap<>();
        List<WorkbookRow> rows = new ArrayList<>();
        for (var entry : entries) {
            Long owner = companies.computeIfAbsent(entry.company(), name -> {
                var ids = jdbc.queryForList("SELECT id FROM mdm_enterprise WHERE tenant_id=? AND deleted=0 AND status='ENABLE' AND type='OWNED_COMPANY' AND name=?",
                        Long.class, tenant, name);
                if (ids.size()!=1) throw invalidParamException(entry.sheet()+" 第"+entry.row()+"行：所属公司须唯一匹配已启用的自有企业："+name);
                return ids.get(0);
            });
            var f = entry.facts();
            Long projectId = null;
            if (f.getProjectCode() != null && !f.getProjectCode().isBlank()) {
                var ids = jdbc.queryForList("SELECT id FROM dcc_project_code WHERE tenant_id=? AND deleted=0 AND status='ENABLE' AND library_scope='PROJECT' AND project_code=?",
                        Long.class, tenant, f.getProjectCode().trim());
                if (ids.size() != 1) throw invalidParamException(entry.sheet()+" 第"+entry.row()+"行：项目代码须唯一匹配已启用的系统项目："+f.getProjectCode());
                projectId = ids.get(0);
                var project = validator.validateProjectCode(tenant, actor, projectId, null);
                f.setProjectCode(project.getProjectCode());
            }
            f.setProjectCodeIds(projectId == null ? List.of() : List.of(projectId));
            if (entry.product().length()>255 || tooLong(f.getCertificateNo(),128) || tooLong(f.getClassification(),64)
                    || tooLong(f.getRemark(),1024)) throw invalidParamException(entry.sheet()+" 第"+entry.row()+"行：字段长度超出注册证限制");
            var command = new RowCommand(entry.row(), owner, null, projectId, entry.product(),
                    "DOMESTIC".equals(f.getCertificateType()) ? entry.company() : null, f.getCertificateNo(),
                    f.getFirstObtainedDate(), f.getApprovalDate(), f.getEffectiveDate(), f.getExpiryDate(),
                    f.getClassification(), null, null, null, null, null, null, null, null,
                    List.of(), List.of("NO_ATTACHMENT_POLICY","HISTORICAL_WORKBOOK"));
            rows.add(new WorkbookRow(command,f));
            counts.merge(entry.sheet(),1,Integer::sum);
        }
        String hash = HexFormat.of().withUpperCase().formatHex(org.apache.commons.codec.digest.DigestUtils.sha256(bytes));
        var result = migration.commitWorkbookRows(tenant, actor, hash, UUID.randomUUID().toString(), rows);
        int companyInserted = 0;
        String filename = file.getOriginalFilename();
        if (filename == null || filename.length() > 255) throw invalidParamException("文件名为空或超过255字符");
        for (var document : companyDocuments) {
            var existing = jdbc.queryForList("SELECT values_json FROM dcc_registration_workbook_company_document WHERE tenant_id=? AND source_hash=? AND source_row=?",
                    String.class, tenant, hash, document.row());
            String json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(document.values());
            if (!existing.isEmpty()) {
                if (!cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(existing.get(0))
                        .equals(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(json)))
                    throw invalidParamException("公司证件 第" + document.row() + "行：已有原始记录与文件不一致，导入已取消");
                continue;
            }
            jdbc.update("INSERT INTO dcc_registration_workbook_company_document (tenant_id,source_hash,source_filename,source_row,values_json,imported_by) VALUES (?,?,?,?,?,?)",
                    tenant,hash,filename,document.row(),json,actor);
            companyInserted++;
        }
        counts.put("公司证件", companyDocuments.size());
        return new ImportResult(counts,result.committedCount(),result.replayedCount(),result.restoredCount(),
                companyInserted,companyDocuments.size()-companyInserted);
    }

    public record CompanyDocumentView(long id, String sourceFilename, String sourceHash, int sourceRow,
                                      com.fasterxml.jackson.databind.JsonNode values) {}

    public cn.iocoder.yudao.framework.common.pojo.PageResult<CompanyDocumentView> companyDocuments(int pageNo, int pageSize) {
        if (pageNo < 1 || pageNo > 100000 || pageSize < 1 || pageSize > 100)
            throw invalidParamException("分页参数无效");
        long tenant = TenantContextHolder.getRequiredTenantId();
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dcc_registration_workbook_company_document WHERE tenant_id=?", Long.class, tenant);
        var list = jdbc.query("SELECT id,source_filename,source_hash,source_row,values_json FROM dcc_registration_workbook_company_document WHERE tenant_id=? ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs,n) -> new CompanyDocumentView(rs.getLong("id"),rs.getString("source_filename"),rs.getString("source_hash"),
                        rs.getInt("source_row"), cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree(rs.getString("values_json"))),
                tenant,pageSize,(pageNo-1)*pageSize);
        return new cn.iocoder.yudao.framework.common.pojo.PageResult<>(list,total);
    }

    private static boolean tooLong(String value,int max) {
        return value!=null && value.length()>max;
    }
}
