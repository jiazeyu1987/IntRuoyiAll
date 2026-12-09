package cn.iocoder.yudao.module.mes.service.pro.route;

/**
 * 工艺路线候选版本配置快照服务。
 */
public interface MesProRouteCandidateConfigService {

    /** 本次原子保存前后的快照指纹。 */
    record RouteNameSaveReceipt(String previousRouteSnapshotSha256, String routeSnapshotSha256) {}

    /** 仅修改草稿快照中的路线名称，不改变生效路线，返回本次保存的指纹。 */
    RouteNameSaveReceipt saveRouteName(Long candidateRouteVersionId, String expectedRouteSnapshotSha256, String name);

    /**
     * 保存候选版本的配置快照。
     *
     * @param candidateRouteVersionId 候选路线版本编号
     * @param configKey 配置快照键，例如 flowGraph、scheduleConfigs、batchUseConfigs、products
     * @param configSnapshot 配置快照对象
     */
    void saveConfigSnapshot(Long candidateRouteVersionId, String configKey, Object configSnapshot);

    /**
     * 原子保存候选版本的多个配置快照。
     *
     * @param candidateRouteVersionId 候选路线版本编号
     * @param configSnapshots 配置快照键值
     */
    void saveConfigSnapshots(Long candidateRouteVersionId, java.util.Map<String, Object> configSnapshots);

    /** 显式迁移正式生产配置，仅允许补齐缺少生产快照的草稿。 */
    void migrateProductionConfigSnapshots(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                                          java.util.Map<String, Object> configSnapshots);

    /**
     * 原子保存候选版本配置，并拒绝覆盖已变化的候选快照。
     */
    void saveConfigSnapshots(Long candidateRouteVersionId, String expectedRouteSnapshotSha256,
                             java.util.Map<String, Object> configSnapshots);
}
