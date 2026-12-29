// Minimal browser lifecycle boundary for the custom-renderer signature tests.
// Inputs, Vue event handlers and submission callbacks still use the real components.
module.exports = function createSignatureBrowserEnvironment() {
  return {
    window: new EventTarget(),
    document: Object.assign(new EventTarget(), { fullscreenElement: null })
  }
}
