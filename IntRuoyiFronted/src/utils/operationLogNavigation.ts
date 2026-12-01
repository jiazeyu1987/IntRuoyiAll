const retiredLogPaths: Record<string, string> = {
  '/system/log/login-log': 'login',
  '/system/login-log': 'login',
  '/system/sms/sms-log': 'sms',
  '/system/mail/mail-log': 'mail',
  '/system/notify/notify-message': 'notify',
  '/infra/api-log/api-access-log': 'api-access',
  '/infra/api-log/api-error-log': 'api-error',
  '/infra/job-log': 'job',
  '/pay/notify': 'payment',
  '/dcc/controlled-file/logs': 'dcc',
  '/mes/pro/feedback/edhr-field-audit': 'field',
  '/mes/pro/feedback/edhr-field-audit/detail': 'field-detail',
  '/mes/pro/feedback/edhr-operation-audit': 'edhr-operation',
  '/mes/pro/feedback/edhr-form-fill-log': 'form-fill'
}

/** Migrate saved links without dropping their business filters or URL fragment. */
export const operationLogDestination = (
  path: string, query: Record<string, unknown>, hash = ''
) => {
  const certificate = path.match(/^\/dcc\/basic-data\/registration-certificate\/history\/([^/]+)\/?$/)
  if (certificate) return { path: '/system/log/operate-log', query: { ...query, certificateId: decodeURIComponent(certificate[1]), logSource: 'certificate-history' }, hash, replace: true }
  const source = retiredLogPaths[path.replace(/\/+$/, '')]
  if (!source) return undefined
  return { path: '/system/log/operate-log', query: { ...query, logSource: source }, hash, replace: true }
}
