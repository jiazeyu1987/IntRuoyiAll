package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MesRouteProjectLockMapperTest extends BaseDbUnitTest {
    @Resource
    private MesProRouteVersionMapper versions;

    @Test
    void lockRequiresPublicationOnThisRouteAndSurvivesSupersession() {
        versions.insert(MesProRouteVersionDO.builder().routeId(101L).versionNo("V1")
                .active(true).lifecycleStatus("ACTIVE").sourceRouteVersionId(300L).build());
        versions.insert(MesProRouteVersionDO.builder().routeId(101L).versionNo("V2")
                .active(false).lifecycleStatus("DRAFT").build());
        versions.insert(MesProRouteVersionDO.builder().id(300L).routeId(100L).versionNo("V2")
                .active(true).lifecycleStatus("ACTIVE").publishedTime(LocalDateTime.now()).build());
        assertFalse(versions.hasPublishedVersion(101L));
        assertTrue(versions.hasPublishedVersion(100L));

        versions.updateById(MesProRouteVersionDO.builder().id(300L)
                .active(false).lifecycleStatus("SUPERSEDED").build());
        assertTrue(versions.hasPublishedVersion(100L));
    }
}
