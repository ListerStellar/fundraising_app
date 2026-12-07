const TOKEN_KEY = 'fp_token';
const THEME_KEY = 'fp_theme';

function safeGetStorage(key) {
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

function safeSetStorage(key, value) {
  try {
    window.localStorage.setItem(key, value);
  } catch {
    // Ignore storage errors in restricted environments
  }
}

function safeRemoveStorage(key) {
  try {
    window.localStorage.removeItem(key);
  } catch {
    // Ignore storage errors in restricted environments
  }
}

function normalizeUser(user) {
  if (!user) return null;
  return {
    ...user,
    favouriteFundraisingIds: Array.from(user.favouriteFundraisingIds || []),
  };
}

const initialTheme = safeGetStorage(THEME_KEY) === 'dark' ? 'dark' : 'light';

const state = {
  token: safeGetStorage(TOKEN_KEY) || null,
  user: null,
  theme: initialTheme,
};

const listeners = new Set();

function notify() {
  const snapshot = getState();
  for (const fn of listeners) {
    try {
      fn(snapshot);
    } catch (err) {
      console.error('State listener error:', err);
    }
  }
}

export function getState() {
  return {
    token: state.token,
    user: state.user,
    theme: state.theme,
  };
}

export function isAuthenticated() {
  return Boolean(state.token && state.user);
}

export function isAdmin() {
  return Boolean(state.user && state.user.role === 'ADMIN');
}

export function isFavourited(fundraisingId) {
  if (!state.user || !Array.isArray(state.user.favouriteFundraisingIds)) {
    return false;
  }
  return state.user.favouriteFundraisingIds.some(
    (id) => id === fundraisingId || String(id) === String(fundraisingId),
  );
}

export function setAuth(token, user) {
  state.token = token || null;
  state.user = normalizeUser(user);
  if (state.token) {
    safeSetStorage(TOKEN_KEY, state.token);
  } else {
    safeRemoveStorage(TOKEN_KEY);
  }
  notify();
}

export function updateCurrentUser(user) {
  state.user = normalizeUser(user);
  notify();
}

export function syncFavouriteLocal(fundraisingId, added) {
  if (!state.user) return;
  const current = Array.from(state.user.favouriteFundraisingIds || []);
  const targetStr = String(fundraisingId);
  let next;
  if (added) {
    const exists = current.some((id) => String(id) === targetStr);
    next = exists ? current : [...current, fundraisingId];
  } else {
    next = current.filter((id) => String(id) !== targetStr);
  }
  state.user = {
    ...state.user,
    favouriteFundraisingIds: next,
  };
  notify();
}

export function clearAuth() {
  state.token = null;
  state.user = null;
  safeRemoveStorage(TOKEN_KEY);
  notify();
}

export function setTheme(theme) {
  const normalized = theme === 'dark' ? 'dark' : 'light';
  state.theme = normalized;
  document.documentElement.dataset.theme = normalized;
  safeSetStorage(THEME_KEY, normalized);
  notify();
}

export function toggleTheme() {
  setTheme(state.theme === 'dark' ? 'light' : 'dark');
}

export function subscribe(fn) {
  listeners.add(fn);
  return () => {
    listeners.delete(fn);
  };
}
