package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.tenantcopy.LocalEdhrTenantProvisioner;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

@Service
@Profile("local")
@ConditionalOnProperty(name="intruoyi.local-edhr-clone.enabled",havingValue="true")
@RequiredArgsConstructor
public class LocalEdhrCloneService {
    private final LocalEdhrTenantProvisioner provisioner;
    private final JdbcTemplate db;
    private final MesProRouteSnapshotCanonicalizer canonical;
    private final StringRedisTemplate redis;

    public record Request(@Positive long source, @NotBlank String name,
                          @NotBlank @Pattern(regexp="[A-Za-z0-9_.-]{1,64}") String orderCode,
                          @NotBlank @Pattern(regexp="[A-Za-z0-9_.-]{1,100}") String routeCode,
                          @Pattern(regexp="[a-f0-9-]{36}") String previewId) {}
    public record Result(String name, int users, int steps, int inspections, int picks, String previewId, Long tenantId) {}

    @Transactional(isolation=Isolation.REPEATABLE_READ,rollbackFor=Exception.class,timeout=600)
    public Result run(Request request, boolean execute) {
        require(execute==(request.previewId()!=null),"执行必须使用预览凭据");
        var plan=provisioner.inspect(request.source(),request.name(),execute);
        var graph=new EdhrSourceGraph(db,canonical,plan.source(),request.orderCode(),request.routeCode());
        String ticket=execute ? request.previewId() : UUID.randomUUID().toString();
        String key="tenant:local-edhr-clone:"+plan.platform()+":"+plan.operator()+":"+ticket;
        String digest=plan.fingerprint()+":"+graph.fingerprint();
        Long tenantId=null;
        if (!execute) {
            redis.opsForValue().set(key,digest,Duration.ofMinutes(15));
        } else {
            require(digest.equals(redis.opsForValue().getAndDelete(key)),"预览过期、已经使用或来源数据有变，请重新预览");
            var target=provisioner.create(plan);
            graph.copy(target,plan.operator());
            tenantId=target.tenant();
        }
        return new Result(plan.name(),plan.users(),graph.count("mes_pro_route_process"),graph.count("mes_qa_inspection_regulation_item"),
                graph.count("erp_kingdee_production_pick_list_item"),execute?null:ticket,tenantId);
    }
}
