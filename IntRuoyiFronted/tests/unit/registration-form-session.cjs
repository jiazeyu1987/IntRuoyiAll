// These field and payload tests invoke submit even on closed dialogs.
// Session lifecycle and receipt verification run in registration-interruption.test.cjs.
exports.useInterruptedSubmission = key => ({
  uncertain: { value: false },
  restore: async () => {},
  send: action => action(key.get())
})
