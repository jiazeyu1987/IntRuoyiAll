import request from '@/config/axios'

export interface DccRegistrationCertificateReminderConfigRespVO {
  id: number | string
  enabled: boolean
  dailyRunTime: string
  timezone: string
  thresholdDaysJson: string
  thresholdRecipientUserIds: RegistrationCertificateThresholdRecipientUserIds
  rowVersion: number
}

export interface RegistrationCertificateThresholdRecipientUserIds {
  CHANGE_CONFIRMATION?: number[]
  T_30: number[]
  T_8: number[]
  T_2: number[]
  T_1: number[]
  CE_T_18: number[]
  CE_T_12: number[]
  CE_T_3: number[]
}

export interface DccRegistrationCertificateReminderConfigUpdateReqVO {
  ownerCompanyId: number | string
  enabled: boolean
  dailyRunTime: string
  thresholdRecipientUserIds: RegistrationCertificateThresholdRecipientUserIds
  expectedRowVersion: number
}

const REMINDER_CONFIG_URL = '/dcc/registration-certificates/reminder-config'

export const getRegistrationCertificateReminderConfig = async () => {
  return await request.get<DccRegistrationCertificateReminderConfigRespVO>({
    url: REMINDER_CONFIG_URL
  })
}

export const getRegistrationCertificateReminderCompanies = async () => {
  return await request.get<Array<{ id: number | string; name: string }>>({
    url: `${REMINDER_CONFIG_URL}/companies`
  })
}

export const getRegistrationCertificateCompanyReminderConfig = async (
  ownerCompanyId: number | string
) => {
  return await request.get<DccRegistrationCertificateReminderConfigRespVO>({
    url: `${REMINDER_CONFIG_URL}/company`,
    params: { ownerCompanyId }
  })
}

export const updateRegistrationCertificateReminderConfig = async (
  data: DccRegistrationCertificateReminderConfigUpdateReqVO
) => {
  return await request.put<DccRegistrationCertificateReminderConfigRespVO>({
    url: REMINDER_CONFIG_URL,
    data
  })
}

export type DccRegistrationCertificateReminderScheduleUpdateReqVO = Pick<
  DccRegistrationCertificateReminderConfigUpdateReqVO,
  'enabled' | 'dailyRunTime' | 'expectedRowVersion'
>

export const updateRegistrationCertificateReminderSchedule = async (
  data: DccRegistrationCertificateReminderScheduleUpdateReqVO
) => {
  return await request.put<DccRegistrationCertificateReminderConfigRespVO>({
    url: `${REMINDER_CONFIG_URL}/schedule`,
    data
  })
}
