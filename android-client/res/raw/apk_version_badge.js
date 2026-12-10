((version) => {
  const observerKey = '__intRuoyiApkVersionObserver';
  if (window[observerKey]) window[observerKey].disconnect();
  const label = `APK ${version}`;
  const render = () => {
    document.querySelectorAll('[data-testid="release-info-dock"]').forEach((dock) => {
      const existing = dock.querySelector('[data-intruoyi-apk-version]');
      if (existing) {
        if (existing.textContent !== label) existing.textContent = label;
        return;
      }
      const badge = document.createElement('div');
      badge.setAttribute('data-intruoyi-apk-version', '');
      badge.textContent = label;
      badge.title = label;
      badge.style.cssText = 'flex:0 0 100%;min-width:0;text-align:center;font-size:11px;line-height:16px;color:#1677ff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;font-variant-numeric:tabular-nums;';
      dock.appendChild(badge);
    });
  };
  const observer = new MutationObserver(render);
  observer.observe(document.documentElement, { childList: true, subtree: true });
  window[observerKey] = observer;
  render();
})(__APK_VERSION__);
