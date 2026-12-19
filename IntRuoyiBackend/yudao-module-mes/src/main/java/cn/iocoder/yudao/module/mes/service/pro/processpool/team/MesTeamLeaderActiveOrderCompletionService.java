package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

public interface MesTeamLeaderActiveOrderCompletionService {

    MesOrderExceptionView completionExceptions(Long leaderUserId, Long activeOrderId);

    MesTeamLeaderActiveOrderCompletionResult complete(
            Long leaderUserId, MesTeamLeaderActiveOrderCompletionCommand command);

    MesTeamLeaderActiveOrderCompletionResult completeForRelease(
            Long leaderUserId, Long activeOrderId, String releaseIdempotencyKey, Boolean confirmNoReplenishmentInfo, Boolean confirmIncompleteProgress);
}
