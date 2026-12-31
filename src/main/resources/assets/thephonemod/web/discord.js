(() => {
  if (window !== top || !/(^|\.)discord\.com$/.test(location.hostname)) return;
  const css = `
@media (max-width: 700px) {
  html[data-pl] [class^="base_"] > [class^="bar_"] { display: none !important; }
  [style*="--custom-guild-sidebar-width"] { --custom-guild-sidebar-width: 100vw !important; }
  [class^="base_"]:has(> [class^="content_"]) { display: flex !important; flex-direction: column; }
  [class^="content_"]:has(> [class^="sidebar_"]) { display: flex !important; flex: 1; min-height: 0; }
  [class^="content_"] > [class^="sidebar_"] { display: flex !important; flex-direction: row; flex: 1; }
  [class^="sidebar_"] > [class^="sidebarList_"] { width: auto !important; flex: 1; margin-bottom: 72px; }
  [class^="sidebar_"] > [class^="sidebarResizeHandle_"] { display: none; }
  html[data-pl="list"] [class^="sidebar_"] ~ [class^="page_"] { display: none !important; }
  html[data-pl="page"] [class^="content_"] > [class^="sidebar_"] { display: none !important; }
  [class^="page_"] { flex: 1; min-width: 0 !important; border-radius: 0 !important; }
  [class*="membersWrap_"], [class*="profilePanel"], [class*="nowPlayingColumn_"] { display: none !important; }
  html[data-pl="page"] [class^="page_"] section[class*="title_"] { padding-left: 44px !important; }
  html[data-pl="page"] [class^="page_"] [class*="toolbar_"] [class*="search_"] { display: none !important; }
  html[data-pl="page"] #pl-back { display: flex; }
}
#pl-back { display: none; position: fixed; left: 2px; top: 4px; width: 40px; height: 40px; z-index: 90; align-items: center; justify-content: center; background: none; border: 0; color: #fff; }
.theme-light #pl-back { color: #222; }`;
  const root = () => document.documentElement;
  let path = '', still = 0, side = '';
  const show = to => {
    side = to;
    if (to) root().dataset.pl = to;
    else delete root().dataset.pl;
  };
  const start = () => {
    const s = document.createElement('style');
    s.id = 'pl-css';
    s.textContent = css;
    document.head.append(s);
    const b = document.createElement('button');
    b.id = 'pl-back';
    b.ariaLabel = 'Back';
    b.innerHTML = '<svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M15 5l-7 7 7 7"/></svg>';
    b.onclick = () => show('list');
    document.body.append(b);
    document.addEventListener('click', e => {
      const on = q => e.target.closest && e.target.closest(q);
      if (on('[class*="guilds_"]')) still = Date.now();
      else if (on('[class^="sidebarList_"]') && on('a[href^="/channels/"]')) {
        still = Date.now();
        show('page');
      }
    }, true);
    setInterval(() => {
      // Discord wipes this off the page while it starts, and the page isn't there yet when this file runs
      if (side && root().dataset.pl !== side) show(side);
      if (location.pathname === path) return;
      path = location.pathname;
      if (!path.startsWith('/channels/')) show('');
      else if (!side) show(/^\/channels\/@me\/?$/.test(path) ? 'list' : 'page');
      else if (Date.now() - still > 3000) show(path === '/channels/@me' ? 'list' : 'page');
    }, 200);
  };
  if (document.readyState === 'loading') addEventListener('DOMContentLoaded', start);
  else start();
})();
