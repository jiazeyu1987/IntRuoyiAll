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
    private record ObjectKey(long config, String path) {}
    private final Map<Long,ObjectKey> objects = new TreeMap<>();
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
                    boolean bound=verifiedBinding && digest!=null && digest.matches("[a-fA-F0-9]{64}");
                    require(!verifiedBinding || bound,"正式附件缺少有效校验值："+table.label());
                    long id;
                    if (type.equals("@url")) {
                        String url=row.get("ref").toString();
                        if (url.isBlank()) continue;
                        id=includeUrl(table.label()+"."+column,url);
                    } else {
                        id=inspect(table.label(),EdhrRowCopy.number(row,"ref"),null,bound);
                    }
                    if (digest!=null && !digest.isBlank()) {
                        require(!files.containsKey(id) || files.get(id).isEmpty() || files.get(id).equalsIgnoreCase(digest),"文件校验值冲突");
                        files.put(id,digest);
                    } else files.putIfAbsent(id,"");
                }
            });
        }
    }

    long includeUrl(String label,String url) {
        if (urls.containsKey(url)) return urls.get(url);
        var matcher=ADMIN_URL.matcher(url);
        require(matcher.matches(),"文件不是独立的系统附件："+label);
        String path=UriUtils.decode(matcher.group(2),StandardCharsets.UTF_8);
        long id=inspect(label,null,new ObjectKey(Long.parseLong(matcher.group(1)),path),false);
        urls.put(url,id);
        files.putIfAbsent(id,"");
        return id;
    }

    // FileDO is shared. Only a selected tenant business binding may provide a file key.
    // A stored owner must agree; unowned metadata alone is never proof of ownership.
    private long inspect(String label,Long fileId,ObjectKey url,boolean bound) {
        String sql="SELECT f.*, EXISTS(SELECT 1 FROM system_users u WHERE u.tenant_id=? AND u.deleted=0 "
                +"AND CONCAT('',u.id)=f.creator) AS source_uploader FROM infra_file f WHERE f.deleted=0 AND ";
        var matches=url==null ? db.queryForList(sql+"f.id=?",source,fileId)
                : db.queryForList(sql+"f.config_id=? AND f.path=?",source,url.config(),url.path());
        require(matches.size()==1,"附件缺失或不唯一："+label);
        var file=matches.get(0);
        long id=EdhrRowCopy.number(file,"id");
        String path=(String)file.get("path");
        require(path!=null && !path.isBlank() && !path.startsWith("/") && !path.contains("\\")
                && Collections.disjoint(Arrays.asList(path.split("/",-1)),Set.of("",".","..")),"附件路径无效："+label);
        ObjectKey key=new ObjectKey(EdhrRowCopy.number(file,"config_id"),path);
        require(url==null || url.equals(key),"附件路径与登记信息不一致："+label);
        boolean owned=file.get("tenant_id")!=null;
        require(!owned || EdhrRowCopy.number(file,"tenant_id")==source,"附件登记在其他租户："+label);
        boolean copied=path.startsWith("tenant-copy/"+source+"/");
        require(!path.startsWith("tenant-copy/") || copied,"附件目录不属于来源租户："+label);
        Object uploader=file.get("source_uploader");
        require(owned || bound || copied || Boolean.TRUE.equals(uploader) || uploader instanceof Number n && n.intValue()==1,
                "无法证明附件归属："+label+" #"+id);
        objects.put(id,key);
        return id;
    }

    void updateImageLinks(long target) {
        for (var row:db.queryForList("SELECT id,file_id FROM dcc_electronic_signature_image WHERE tenant_id=? AND deleted=0",target)) {
            long file=EdhrRowCopy.number(row,"file_id");
            require(signaturePaths.containsKey(file) && db.update("UPDATE dcc_electronic_signature_image SET file_url=?,storage_path=? WHERE tenant_id=? AND id=?",
                    signatureUrls.get(file),signaturePaths.get(file),target,row.get("id"))==1,"新租户签名图片未独立保存");
        }
    }

    int size() { return files.size(); }
    List<Object> snapshot() { return List.of(urls,files,objects); }

    Map<String,String> copy(FileService service,long target,Map<String,Map<Long,Long>> ids) {
        var newFiles=new HashMap<Long,Long>();
        var newUrls=new HashMap<Long,String>();
        files.forEach((id,digest) -> {
            var file=TenantUtils.execute(source, () -> service.getFile(id));
            require(file!=null && objects.get(id).equals(new ObjectKey(file.getConfigId(),file.getPath())),"附件登记已变化："+id);
            byte[] bytes=TenantUtils.execute(source, () -> service.getFileContent(file.getConfigId(),file.getPath()));
            require(bytes!=null && bytes.length>0 && file.getSize()==bytes.length,"附件长度校验失败："+id);
            String hash=DigestUtil.sha256Hex(bytes);
            require(digest.isEmpty() || hash.equalsIgnoreCase(digest),"附件内容与正式绑定记录不符："+id);
            long newId=TenantUtils.execute(target, () -> service.createTenantCopyFile(bytes,file.getName(),file.getType()));
            require(newId!=id,"附件必须使用独立编号");
            var created=TenantUtils.execute(target, () -> service.getFile(newId));
            require(created!=null && created.getPath()!=null && created.getPath().startsWith("tenant-copy/"+target+"/"),
                    "新附件未存入目标租户目录");
            byte[] copied=TenantUtils.execute(target, () -> service.getFileContent(created.getConfigId(),created.getPath()));
            require(!created.getPath().equals(file.getPath()) && copied!=null && hash.equals(DigestUtil.sha256Hex(copied)),
                    "新附件未独立存储或内容不一致");
            newFiles.put(id,newId);
            newUrls.put(id,"/admin-api/infra/file/"+created.getConfigId()+"/get/"+UriUtils.encodePath(created.getPath(),StandardCharsets.UTF_8));
            signatureUrls.put(newId,newUrls.get(id));
            signaturePaths.put(newId,created.getPath());
        });
        ids.put("infra_file",newFiles);
        Map<String,String> replacements=new HashMap<>();
        urls.forEach((url,id) -> replacements.put(url,Objects.requireNonNull(newUrls.get(id))));
        return replacements;
    }
}
