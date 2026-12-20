package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.util.UriUtils;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Accept references only from the selected business rows. No arbitrary paths, external HTTP or client file IDs. */
final class BusinessCopyFiles {
    private static final Pattern ADMIN_URL = Pattern.compile("/admin-api/infra/file/([0-9]+)/get/(.+)");
    private final Map<String,Long> urls = new TreeMap<>();
    private final Map<Long,String> files = new TreeMap<>();
    private final Map<Long,String> signatureUrls = new HashMap<>();
    private final Map<Long,String> signaturePaths = new HashMap<>();
    private final JdbcTemplate db;
    private final long source;

    BusinessCopyFiles(JdbcTemplate db, long source, List<ErpTenantCopyTable> tables) {
        this.db=db;
        this.source=source;
        for (var table : tables) {
            String from=" FROM "+table.table()+" s WHERE s.tenant_id=? AND s.deleted=0 AND "+table.predicate();
            table.references().forEach((column, type) -> {
                if (!type.equals("infra_file") && !type.equals("@url")) return;
                boolean verifiedBinding=Set.of("dcc_registration_certificate_file","dcc_electronic_signature_image").contains(table.table());
                String sha=verifiedBinding ? "s.sha256" : "NULL";
                var rows=db.queryForList("SELECT DISTINCT s."+column+" AS ref,"+sha+" AS digest"+from+" AND s."+column+" IS NOT NULL",source);
                for (var row : rows) {
                    String digest=(String)row.get("digest");
                    long id;
                    if (type.equals("@url")) {
                        String url=row.get("ref").toString();
                        if (url.isBlank()) continue;
                        var matcher=ADMIN_URL.matcher(url);
                        require(matcher.matches(),"文件不是独立的系统附件："+table.label()+"."+column);
                        String path=UriUtils.decode(matcher.group(2),StandardCharsets.UTF_8);
                        var ids=db.queryForList("SELECT id FROM infra_file WHERE deleted=0 AND config_id=? AND path=? AND tenant_id=?",
                                Long.class, Long.valueOf(matcher.group(1)),path,source);
                        require(ids.size()==1,"无法确认文件归属："+table.label()+"."+column);
                        id=ids.get(0);
                        urls.put(url,id);
                    } else {
                        id=EdhrRowCopy.number(row,"ref");
                        // infra_file is @TenantIgnore. Legacy certificate uploads have no tenant column;
                        // require both the formal source version binding above and its exact content hash.
                        boolean bound=verifiedBinding && digest!=null && digest.matches("[a-fA-F0-9]{64}");
                        require(!verifiedBinding || bound,"正式附件缺少有效校验值："+table.label());
                        require(db.queryForObject("SELECT COUNT(*) FROM infra_file WHERE id=? AND deleted=0 AND (tenant_id=? OR (tenant_id IS NULL AND ?))",
                                Integer.class,id,source,bound)==1,"文件缺失或无法证明归属："+table.label()+" #"+id);
                    }
                    if (digest!=null && !digest.isBlank()) {
                        require(!files.containsKey(id) || files.get(id).isEmpty() || files.get(id).equalsIgnoreCase(digest),"文件校验值冲突");
                        files.put(id,digest);
                    } else files.putIfAbsent(id,"");
                }
            });
        }
    }

    void updateImageLinks(long target) {
        for (var row:db.queryForList("SELECT id,file_id FROM dcc_electronic_signature_image WHERE tenant_id=? AND deleted=0",target)) {
            long file=EdhrRowCopy.number(row,"file_id");
            require(signaturePaths.containsKey(file) && db.update("UPDATE dcc_electronic_signature_image SET file_url=?,storage_path=? WHERE tenant_id=? AND id=?",
                    signatureUrls.get(file),signaturePaths.get(file),target,row.get("id"))==1,"新租户签名图片未独立保存");
        }
    }

    int size() { return files.size(); }
    List<Object> snapshot() { return List.of(urls,files); }

    Map<String,String> copy(FileService service,long target,Map<String,Map<Long,Long>> ids) {
        var newFiles=new HashMap<Long,Long>();
        var newUrls=new HashMap<Long,String>();
        files.forEach((id,digest) -> {
            var file=TenantUtils.execute(source, () -> service.getFile(id));
            byte[] bytes=TenantUtils.execute(source, () -> service.getFileContent(file.getConfigId(),file.getPath()));
            require(bytes!=null && bytes.length>0 && file.getSize()==bytes.length,"附件长度校验失败："+id);
            String hash=DigestUtil.sha256Hex(bytes);
            require(digest.isEmpty() || hash.equalsIgnoreCase(digest),"附件内容与正式绑定记录不符："+id);
            TenantUtils.execute(target, () -> {
                long newId=service.createTenantCopyFile(bytes,file.getName(),file.getType());
                require(newId!=id,"附件必须使用独立编号");
                db.update("UPDATE infra_file SET tenant_id=? WHERE id=? AND tenant_id IS NULL",target,newId);
                require(db.queryForObject("SELECT COUNT(*) FROM infra_file WHERE id=? AND tenant_id=? AND deleted=0",Integer.class,newId,target)==1,
                        "新附件归属不正确");
                var created=service.getFile(newId);
                require(!created.getPath().equals(file.getPath()) && hash.equals(DigestUtil.sha256Hex(service.getFileContent(created.getConfigId(),created.getPath()))),
                        "新附件未独立存储或内容不一致");
                newFiles.put(id,newId);
                newUrls.put(id,"/admin-api/infra/file/"+created.getConfigId()+"/get/"+UriUtils.encodePath(created.getPath(),StandardCharsets.UTF_8));
                signatureUrls.put(newId,newUrls.get(id));
                signaturePaths.put(newId,created.getPath());
                return newId;
            });
        });
        ids.put("infra_file",newFiles);
        Map<String,String> replacements=new HashMap<>();
        urls.forEach((url,id) -> replacements.put(url,Objects.requireNonNull(newUrls.get(id))));
        return replacements;
    }
}