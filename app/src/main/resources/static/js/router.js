let currentHandler = null;
let initialized = false;

function normalizePath(path) {
  if (!path) return '/';
  return path.startsWith('/') ? path : `/${path}`;
}

export function getCurrentPath() {
  return window.location.pathname || '/';
}

export function refreshRoute() {
  if (typeof currentHandler === 'function') {
    currentHandler(getCurrentPath());
  }
}

export function navigate(path, { replace = false } = {}) {
  const target = normalizePath(path);
  const current = window.location.pathname + window.location.search + window.location.hash;
  if (target !== current) {
    if (replace) {
      window.history.replaceState({}, '', target);
    } else {
      window.history.pushState({}, '', target);
    }
  }
  refreshRoute();
}

export function initRouter(routeHandler) {
  currentHandler = routeHandler;

  if (!initialized) {
    initialized = true;

    window.addEventListener('popstate', () => {
      refreshRoute();
    });

    document.addEventListener('click', (event) => {
      if (event.defaultPrevented || event.button !== 0) return;
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;

      const anchor = event.target.closest('a[data-link]');
      if (!anchor) return;
      if (anchor.target && anchor.target !== '_self') return;

      const href = anchor.getAttribute('href');
      if (!href || href.startsWith('http://') || href.startsWith('https://') || href.startsWith('mailto:')) {
        return;
      }

      event.preventDefault();
      navigate(href);
    });
  }

  refreshRoute();
}
