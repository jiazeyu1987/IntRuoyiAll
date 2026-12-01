import type { LogSource } from './logSourceTypes'
import { systemLogSources } from './sources/system'
import { infraLogSources } from './sources/infra'
import { dccLogSources } from './sources/dcc'
import { mesRecordLogSources } from './sources/mesRecords'
import { mesOrderLogSources } from './sources/mesOrders'
import { commerceLogSources } from './sources/commerce'
export type { LogSource, LogQueryField } from './logSourceTypes'

export const logSources: LogSource[] = [
  ...systemLogSources, ...dccLogSources, ...infraLogSources,
  ...mesRecordLogSources, ...mesOrderLogSources, ...commerceLogSources
]
