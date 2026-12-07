import { api } from './api.js';
import { getCurrentPath, initRouter, navigate } from './router.js';
import {
  clearAuth,
  getState,
  isAdmin,
  isAuthenticated,
  setTheme,
  subscribe,
  toggleTheme,
  updateCurrentUser,
} from './state.js';
import { escapeHtml, renderEmpty, renderLoading, showToast } from './ui.js';
import { renderAdminView } from './views/admin.js';
import { openAuthModal, renderAuthRoute } from './views/authModal.js';
import { renderCampaignDetailView } from './views/campaignDetail.js';
import { renderCampaignsView } from './views/campaigns.js';
import { renderDonationsView } from './views/donations.js';
import { renderFavouritesView } from './views/favourites.js';
import { renderProfileView } from './views/profile.js';

const headerEl = document.getElementById('app-header');
const mainEl = document.getElementById('app-main');

function normalizeRoutePath(path) {
  if (!path || path === '/') return '/';
  return path.replace(/\/+$/, '') || '/';
}

function isNavActive(currentPath, target) {
  const norm = normalizeRoutePath(currentPath);
  if (target === '/campaigns') {
    return norm === '/' || norm === '/campaigns' || norm.startsWith('/campaigns/');
  }
  return norm === target || norm.startsWith(`${target}/`);
}

function themeIconSvg(theme) {
  if (theme === 'dark') {
    return `
      <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <circle cx="12" cy="12" r="4"></circle>
        <path d="M12 2v2"></path>
        <path d="M12 20v2"></path>
        <path d="m4.93 4.93 1.41 1.41"></path>
        <path d="m17.66 17.66 1.41 1.41"></path>
        <path d="M2 12h2"></path>
        <path d="M20 12h2"></path>
        <path d="m6.34 17.66-1.41 1.41"></path>
        <path d="m19.07 4.93-1.41 1.41"></path>
      </svg>
    `;
  }
  return `
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"></path>
    </svg>
  `;
}

function renderHeader() {
  if (!headerEl) return;

  const { user, theme } = getState();
  const loggedIn = isAuthenticated();
  const admin = isAdmin();
  const currentPath = getCurrentPath();

  const navItems = [
    { href: '/campaigns', label: 'Campaigns' },
    { href: '/donations', label: 'Donations' },
  ];

  if (loggedIn) {
    navItems.push(
      { href: '/favourites', label: 'Favourites' },
      { href: '/profile', label: 'Profile' },
    );
  }

  const navHtml = navItems
    .map(
      (item) => `
      <a href="${item.href}" data-link class="nav-link ${isNavActive(currentPath, item.href) ? 'active' : ''}">
        ${escapeHtml(item.label)}
      </a>
    `,
    )
    .join('');

  const adminNavHtml = admin
    ? `
      <a href="/admin" data-link class="nav-link ${isNavActive(currentPath, '/admin') ? 'active' : ''}">
        Admin <span class="badge badge-admin">Admin</span>
      </a>
    `
    : '';

  const authActionsHtml = loggedIn
    ? `
      <a href="/profile" data-link class="user-pill" title="Signed in as @${escapeHtml(user.username)}">@${escapeHtml(user.username)}</a>
      <button type="button" class="btn btn-secondary btn-sm" data-action="sign-out">Sign Out</button>
    `
    : `
      <button type="button" class="btn btn-ghost btn-sm" data-action="sign-in">Sign In</button>
      <button type="button" class="btn btn-primary btn-sm" data-action="sign-up">Sign Up</button>
    `;

  headerEl.innerHTML = `
    <div class="container header-inner">
      <a href="/" data-link class="brand">
        <span class="brand-mark" aria-hidden="true">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor">
            <path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/>
          </svg>
        </span>
        <span>Fundraising</span>
      </a>

      <nav class="nav-links" aria-label="Primary navigation">
        ${navHtml}
        ${adminNavHtml}
      </nav>

      <div class="header-actions">
        <button
          type="button"
          class="btn btn-ghost btn-icon"
          data-action="toggle-theme"
          aria-label="Switch to ${theme === 'dark' ? 'light' : 'dark'} theme"
          title="Switch to ${theme === 'dark' ? 'light' : 'dark'} theme"
        >
          ${themeIconSvg(theme)}
        </button>
        ${authActionsHtml}
      </div>
    </div>
  `;

  headerEl.querySelector('[data-action="toggle-theme"]')?.addEventListener('click', () => {
    toggleTheme();
  });

  headerEl.querySelector('[data-action="sign-in"]')?.addEventListener('click', () => {
    openAuthModal({ mode: 'login' });
  });

  headerEl.querySelector('[data-action="sign-up"]')?.addEventListener('click', () => {
    openAuthModal({ mode: 'register' });
  });

  headerEl.querySelector('[data-action="sign-out"]')?.addEventListener('click', () => {
    clearAuth();
    showToast('You have been signed out.', 'info');
    navigate('/campaigns');
  });
}

function renderNotFound(container) {
  container.innerHTML = renderEmpty({
    title: 'Page not found',
    description: 'The page you are looking for does not exist or may have moved.',
    actionHtml: '<a href="/campaigns" data-link class="btn btn-primary">Browse Campaigns</a>',
  });
}

async function handleRoute(rawPath) {
  const path = normalizeRoutePath(rawPath);
  renderHeader();

  if (!mainEl) return;

  if (path === '/' || path === '/campaigns') {
    await renderCampaignsView(mainEl);
    return;
  }

  const campaignMatch = path.match(/^\/campaigns\/([^/]+)$/);
  if (campaignMatch) {
    await renderCampaignDetailView(mainEl, decodeURIComponent(campaignMatch[1]));
    return;
  }

  if (path === '/donations') {
    await renderDonationsView(mainEl);
    return;
  }

  if (path === '/favourites') {
    await renderFavouritesView(mainEl);
    return;
  }

  if (path === '/profile') {
    await renderProfileView(mainEl);
    return;
  }

  if (path === '/admin') {
    await renderAdminView(mainEl);
    return;
  }

  if (path === '/login') {
    renderAuthRoute(mainEl, 'login');
    return;
  }

  if (path === '/register') {
    renderAuthRoute(mainEl, 'register');
    return;
  }

  renderNotFound(mainEl);
}

async function boot() {
  setTheme(getState().theme);

  if (mainEl) {
    mainEl.innerHTML = renderLoading('Loading application...');
  }

  if (getState().token) {
    try {
      const me = await api.auth.me();
      updateCurrentUser(me);
    } catch {
      clearAuth();
    }
  }

  subscribe(renderHeader);
  renderHeader();
  initRouter(handleRoute);
}

boot();
