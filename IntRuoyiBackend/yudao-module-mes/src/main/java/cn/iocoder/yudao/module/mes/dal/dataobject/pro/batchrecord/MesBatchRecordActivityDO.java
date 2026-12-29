package cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord;

import com.baomidou.mybatisplus.annotation.TableName;

/** Non-signing draft saves and simulation events only. */
@TableName("mes_batch_record_activity")
public class MesBatchRecordActivityDO extends MesProBatchRecordExecutionSignatureDO {
}
