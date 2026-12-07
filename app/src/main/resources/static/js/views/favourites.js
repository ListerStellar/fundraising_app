import { getState, isAuthenticated, syncFavouriteLocal } from '../state.js';
import { api } from '../api.js';
import {
  escapeHtml,
  formatCurrency,
  calcProgress,
  aggregateDonationsByCampaign,
  showToast,
  renderLoading,
  renderEmpty,
} from '../ui.js';
import { navigate, refreshRoute } from '../router.js';
import { openAuthModal } from './authModal.js';
import { openDonateModal } from './donations.js';

export async function renderFavouritesView(container) {
  if (!isAuthenticated()) {
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Favourites</h1>
            <p class="page-subtitle">Keep track of the fundraising campaigns you care about.</p>
          </div>
        </div>
        ${renderEmpty({
          title: 'Sign in to view your favourites',
          description: 'Save campaigns you want to follow or support later.',
          actionHtml: '<button type="button" class="btn btn-primary" data-action="sign-in">Sign In</button>',
        })}
      </div>
    `;

    const signInBtn = container.querySelector('[data-action="sign-in"]');
    if (signInBtn) {
      signInBtn.addEventListener('click', () => {
        openAuthModal({ mode: 'login', onSuccess: refreshRoute });
      });
    }
    return;
  }

  const { user } = getState();
  container.innerHTML = renderLoading('Loading your favourite campaigns...');

  let favourites = [];
  let donations = [];
  try {
    [favourites, donations] = await Promise.all([
      api.customers.getFavourites(user.id),
      api.donations.list(),
    ]);
  } catch (err) {
    showToast(err?.message || 'Failed to load favourites', 'error');
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Favourites</h1>
          </div>
        </div>
        ${renderEmpty({
          title: 'Could not load favourites',
          description: err?.message || 'An unexpected error occurred while fetching your saved campaigns.',
          actionHtml: '<button type="button" class="btn btn-secondary" data-action="retry">Try Again</button>',
        })}
      </div>
    `;
    const retryBtn = container.querySelector('[data-action="retry"]');
    if (retryBtn) {
      retryBtn.addEventListener('click', () => renderFavouritesView(container));
    }
    return;
  }

  const progressMap = aggregateDonationsByCampaign(donations || []);
  const count = favourites.length;
  const countLabel = `${count} saved ${count === 1 ? 'campaign' : 'campaigns'}`;

  const cardsHtml = count === 0
    ? renderEmpty({
        title: 'No favourite campaigns yet',
        description: 'Browse active campaigns and click the heart icon to save them to your list.',
        actionHtml: '<a href="/campaigns" data-link class="btn btn-primary">Explore Campaigns</a>',
      })
    : `
      <div class="grid-cards">
        ${favourites.map((c) => renderFavouriteCard(c, progressMap.get(c.id))).join('')}
      </div>
    `;

  container.innerHTML = `
    <div class="stack-lg">
      <div class="page-header">
        <div>
          <h1 class="page-title">Favourites</h1>
          <p class="page-subtitle">${escapeHtml(countLabel)}</p>
        </div>
        <a href="/campaigns" data-link class="btn btn-secondary">Browse Campaigns</a>
      </div>
      ${cardsHtml}
    </div>
  `;

  container.querySelectorAll('[data-campaign-href]').forEach((card) => {
    card.addEventListener('click', (event) => {
      if (event.target.closest('a, button, input, select')) return;
      navigate(card.dataset.campaignHref);
    });
    card.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' && event.key !== ' ') return;
      if (event.target !== card) return;
      event.preventDefault();
      navigate(card.dataset.campaignHref);
    });
  });

  container.querySelectorAll('[data-donate]').forEach((btn) => {
    btn.addEventListener('click', () => {
      const fundraisingId = btn.dataset.donate;
      openDonateModal({ fundraisingId, onSuccess: refreshRoute });
    });
  });

  container.querySelectorAll('[data-remove-fav]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      const fundraisingId = btn.dataset.removeFav;
      btn.disabled = true;
      try {
        await api.customers.removeFavourite(user.id, fundraisingId);
        syncFavouriteLocal(fundraisingId, false);
        showToast('Removed from favourites', 'info');
        await renderFavouritesView(container);
      } catch (err) {
        btn.disabled = false;
        showToast(err?.message || 'Failed to remove favourite', 'error');
      }
    });
  });
}

function renderFavouriteCard(campaign, stats) {
  const raised = stats?.total ?? 0;
  const donationCount = stats?.count ?? 0;
  const { raisedNum, goalNum, percent, clampedPercent } = calcProgress(raised, campaign.goal);
  const roundedPct = Math.round(percent);
  const creator = campaign.creatorUsername ? `@${campaign.creatorUsername}` : 'Unknown creator';
  const desc = campaign.description
    ? escapeHtml(campaign.description)
    : '<span class="text-muted">No description provided.</span>';

  return `
    <article class="card card-hover card-clickable" data-campaign-href="/campaigns/${escapeHtml(campaign.id)}" tabindex="0">
      <div class="card-header row-between">
        <div class="stack-sm">
          <a href="/campaigns/${escapeHtml(campaign.id)}" data-link class="card-title-link" style="font-size: 1.05rem;">
            ${escapeHtml(campaign.name)}
          </a>
          <span class="badge badge-neutral" style="width: fit-content;">${escapeHtml(creator)}</span>
        </div>
        <button
          type="button"
          class="btn btn-icon fav-btn active"
          data-remove-fav="${escapeHtml(campaign.id)}"
          title="Remove from favourites"
          aria-label="Remove ${escapeHtml(campaign.name)} from favourites"
        >♥</button>
      </div>
      <div class="card-body stack" style="flex: 1;">
        <p class="text-muted text-sm">${desc}</p>
        <div class="progress-wrap">
          <div class="progress-track">
            <div class="progress-fill" style="width: ${clampedPercent}%"></div>
          </div>
          <div class="progress-meta">
            <span class="progress-raised">${escapeHtml(formatCurrency(raisedNum))} <span class="progress-goal">of ${escapeHtml(formatCurrency(goalNum))}</span></span>
            <span class="text-sm text-muted">${roundedPct}% · ${donationCount} ${donationCount === 1 ? 'donation' : 'donations'}</span>
          </div>
        </div>
      </div>
      <div class="card-footer row-between">
        <span class="card-cta-hint">View details →</span>
        <button type="button" class="btn btn-primary btn-sm" data-donate="${escapeHtml(campaign.id)}">Donate</button>
      </div>
    </article>
  `;
}
