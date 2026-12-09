/** Match only formally persisted inspection submission events, including grouped submissions. */
export const matchesPqcSourceEvent = (
  submission: { submittedEventId?: number; submittedEventIds?: number[] },
  sourceEventId: number | string
): boolean => [submission.submittedEventId, ...(submission.submittedEventIds ?? [])]
  .some((id) => id !== undefined && String(id) === String(sourceEventId))
