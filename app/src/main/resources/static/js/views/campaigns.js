import {
    getState,
    isAuthenticated,
    isAdmin,
    isFavourited,
    syncFavouriteLocal,
} from '../state.js';
import { api } from '../api.js';
import {
    escapeHtml,
    formatCurrency,
    calcProgress,
    aggregateDonationsByCampaign,
    showToast,
    openModal,
    closeModal,
    applyFormErrors,
    renderLoading,
    renderEmpty,
} from '../ui.js';
import { navigate, refreshRoute } from '../router.js';
import { requireAuth } from './authModal.js';
import { openDonateModal } from './donations.js';

function truncateText(text, maxLen = 140) {
    if (!text) return '';
    return text.length > maxLen ? `${text.slice(0, maxLen).trimEnd()}…` : text;
}

function getFavouriteCount(campaign) {
    return Array.isArray(campaign.favouriteCustomerIds)
        ? campaign.favouriteCustomerIds.length
        : 0;
}

export async function renderCampaignsView(container) {
    container.innerHTML = renderLoading('Loading campaigns...');

    let campaigns = [];
    let donations = [];

    try {
        [campaigns, donations] = await Promise.all([
            api.fundraisings.list(),
            api.donations.list(),
        ]);
        campaigns = campaigns || [];
        donations = donations || [];
    } catch (err) {
        container.innerHTML = renderEmpty({
            title: 'Could not load campaigns',
            description: err?.message || 'An unexpected error occurred while fetching campaigns.',
            actionHtml: `<button type="button" class="btn btn-secondary" data-action="retry">Retry</button>`,
        });
        container.querySelector('[data-action="retry"]')?.addEventListener('click', () => {
            renderCampaignsView(container);
        });
        return;
    }

    const totalsByCampaign = aggregateDonationsByCampaign(donations);
    const totalRaisedAll = donations.reduce((sum, d) => sum + (Number(d.amount) || 0), 0);

    let searchQuery = '';
    let myOnly = false;
    let sortBy = 'raised'; // 'raised' | 'progress' | 'goal' | 'favourites'

    const authed = isAuthenticated();

    container.innerHTML = `
        <div class="stack-lg">
            <div class="page-header row-between">
                <div>
                    <h1 class="page-title">Campaigns</h1>
                    <p class="page-subtitle">Discover active fundraisers and support causes that matter.</p>
                </div>
                <button type="button" class="btn btn-primary" data-action="new-campaign">
                    + New Campaign
                </button>
            </div>

            <div class="stat-grid">
                <div class="stat-card">
                    <span class="stat-label">Active Campaigns</span>
                    <span class="stat-value">${campaigns.length}</span>
                </div>
                <div class="stat-card">
                    <span class="stat-label">Total Raised</span>
                    <span class="stat-value">${escapeHtml(formatCurrency(totalRaisedAll))}</span>
                </div>
                <div class="stat-card">
                    <span class="stat-label">Total Donations</span>
                    <span class="stat-value">${donations.length}</span>
                </div>
            </div>

            <div class="toolbar">
                <div class="toolbar-group" style="flex: 1; min-width: 220px;">
                    <input
                        type="search"
                        class="input"
                        placeholder="Search campaigns by title, description, or @creator..."
                        aria-label="Search campaigns"
                        data-filter="search"
                    />
                </div>

                <div class="toolbar-group">
                    ${
                        authed
                            ? `
                                <button
                                    type="button"
                                    class="filter-chip"
                                    data-filter="mine"
                                    aria-pressed="false"
                                >
                                    My Campaigns
                                </button>
                            `
                            : ''
                    }
                    <select class="select" aria-label="Sort campaigns" data-filter="sort">
                        <option value="raised">Most Raised</option>
                        <option value="progress">Closest to Goal</option>
                        <option value="goal">Goal: High to Low</option>
                        <option value="favourites">Most Favourited</option>
                    </select>
                </div>
            </div>

            <div data-campaigns-grid></div>
        </div>
    `;

    const gridWrap = container.querySelector('[data-campaigns-grid]');
    const searchInput = container.querySelector('[data-filter="search"]');
    const sortSelect = container.querySelector('[data-filter="sort"]');
    const mineBtn = container.querySelector('[data-filter="mine"]');

    function getFilteredAndSorted() {
        const currentUser = getState().user;
        const q = searchQuery.trim().toLowerCase();

        const filtered = campaigns.filter((c) => {
            if (myOnly && (!currentUser || c.creatorId !== currentUser.id)) {
                return false;
            }
            if (!q) return true;
            const hayName = (c.name || '').toLowerCase();
            const hayDesc = (c.description || '').toLowerCase();
            const hayCreator = (c.creatorUsername || '').toLowerCase();
            return hayName.includes(q) || hayDesc.includes(q) || hayCreator.includes(q);
        });

        return filtered.sort((a, b) => {
            const aggA = totalsByCampaign.get(a.id) || { total: 0, count: 0 };
            const aggB = totalsByCampaign.get(b.id) || { total: 0, count: 0 };

            if (sortBy === 'progress') {
                const pA = calcProgress(aggA.total, a.goal).percent;
                const pB = calcProgress(aggB.total, b.goal).percent;
                if (pB !== pA) return pB - pA;
                return aggB.total - aggA.total;
            }
            if (sortBy === 'goal') {
                const gDiff = (Number(b.goal) || 0) - (Number(a.goal) || 0);
                if (gDiff !== 0) return gDiff;
                return aggB.total - aggA.total;
            }
            if (sortBy === 'favourites') {
                const fDiff = getFavouriteCount(b) - getFavouriteCount(a);
                if (fDiff !== 0) return fDiff;
                return aggB.total - aggA.total;
            }
            // Default: 'raised'
            if (aggB.total !== aggA.total) return aggB.total - aggA.total;
            return (Number(b.goal) || 0) - (Number(a.goal) || 0);
        });
    }

    function renderCards() {
        const list = getFilteredAndSorted();

        if (list.length === 0) {
            const hasSearchOrScope = Boolean(searchQuery.trim() || myOnly);
            gridWrap.innerHTML = renderEmpty({
                title: hasSearchOrScope ? 'No matching campaigns' : 'No campaigns yet',
                description: hasSearchOrScope
                    ? 'Try another search term or clear the My Campaigns filter.'
                    : 'Start the first fundraising campaign and invite people to contribute.',
                actionHtml: hasSearchOrScope
                    ? `<button type="button" class="btn btn-secondary" data-action="clear-search">Reset Filters</button>`
                    : `<button type="button" class="btn btn-primary" data-action="empty-create">+ New Campaign</button>`,
            });
            gridWrap.querySelector('[data-action="clear-search"]')?.addEventListener('click', () => {
                searchQuery = '';
                myOnly = false;
                if (searchInput) searchInput.value = '';
                if (mineBtn) {
                    mineBtn.classList.remove('active');
                    mineBtn.setAttribute('aria-pressed', 'false');
                }
                renderCards();
            });
            gridWrap.querySelector('[data-action="empty-create"]')?.addEventListener('click', () => {
                requireAuth(() => openCampaignFormModal({ onSuccess: refreshRoute }));
            });
            return;
        }

        gridWrap.innerHTML = `
            <div class="grid-cards">
                ${list
                    .map((c) => {
                        const agg = totalsByCampaign.get(c.id) || { total: 0, count: 0 };
                        const progress = calcProgress(agg.total, c.goal);
                        const favActive = isFavourited(c.id);
                        const favCount = getFavouriteCount(c);
                        const donationLabel =
                            agg.count === 1 ? '1 donation' : `${agg.count} donations`;

                        return `
                            <article
                                class="card card-hover card-clickable"
                                data-campaign-id="${escapeHtml(c.id)}"
                                data-campaign-href="/campaigns/${escapeHtml(c.id)}"
                                tabindex="0"
                            >
                                <div class="card-header row-between">
                                    <div class="stack-sm" style="min-width: 0;">
                                        <h2 style="margin: 0; font-size: 1.05rem; line-height: 1.35;">
                                            <a data-link href="/campaigns/${escapeHtml(c.id)}" class="card-title-link">
                                                ${escapeHtml(c.name)}
                                            </a>
                                        </h2>
                                        <span class="badge badge-neutral" style="width: fit-content;">
                                            @${escapeHtml(c.creatorUsername || 'unknown')}
                                        </span>
                                    </div>
                                    <button
                                        type="button"
                                        class="fav-btn${favActive ? ' active' : ''}"
                                        data-action="toggle-fav"
                                        data-id="${escapeHtml(c.id)}"
                                        aria-label="${
                                            favActive
                                                ? 'Remove campaign from favourites'
                                                : 'Add campaign to favourites'
                                        }"
                                        aria-pressed="${favActive}"
                                        title="${favActive ? 'Remove from favourites' : 'Add to favourites'}"
                                    >
                                        <span>♥</span>
                                        <span class="text-sm text-mono">${favCount}</span>
                                    </button>
                                </div>

                                <div class="card-body stack" style="flex: 1;">
                                    <p class="text-muted text-sm" style="margin: 0;">
                                        ${
                                            c.description
                                                ? escapeHtml(truncateText(c.description, 140))
                                                : 'No description provided.'
                                        }
                                    </p>

                                    <div class="progress-wrap">
                                        <div class="progress-track">
                                            <div
                                                class="progress-fill"
                                                style="width: ${progress.clampedPercent}%;"
                                            ></div>
                                        </div>
                                        <div class="progress-meta">
                                            <span class="progress-raised">
                                                ${escapeHtml(formatCurrency(progress.raisedNum))}
                                                <span class="progress-goal">
                                                    of ${escapeHtml(formatCurrency(progress.goalNum))}
                                                </span>
                                            </span>
                                            <span class="text-sm text-muted">
                                                ${Math.round(progress.percent)}% · ${escapeHtml(donationLabel)}
                                            </span>
                                        </div>
                                    </div>
                                </div>

                                <div class="card-footer row-between">
                                    <span class="card-cta-hint">View details →</span>
                                    <button
                                        type="button"
                                        class="btn btn-primary btn-sm"
                                        data-action="donate"
                                        data-id="${escapeHtml(c.id)}"
                                    >
                                        Donate
                                    </button>
                                </div>
                            </article>
                        `;
                    })
                    .join('')}
            </div>
        `;
    }

    container.querySelector('[data-action="new-campaign"]')?.addEventListener('click', () => {
        requireAuth(() => openCampaignFormModal({ onSuccess: refreshRoute }));
    });

    searchInput?.addEventListener('input', () => {
        searchQuery = searchInput.value;
        renderCards();
    });

    sortSelect?.addEventListener('change', () => {
        sortBy = sortSelect.value;
        renderCards();
    });

    mineBtn?.addEventListener('click', () => {
        myOnly = !myOnly;
        mineBtn.classList.toggle('active', myOnly);
        mineBtn.setAttribute('aria-pressed', String(myOnly));
        renderCards();
    });

    gridWrap.addEventListener('click', async (event) => {
        const btn = event.target.closest('button[data-action][data-id]');
        if (!btn) {
            if (event.target.closest('a, button, input, select')) return;
            const card = event.target.closest('[data-campaign-href]');
            if (card) {
                navigate(card.dataset.campaignHref);
            }
            return;
        }
        const action = btn.dataset.action;
        const campaignId = btn.dataset.id;

        if (action === 'donate') {
            requireAuth(() =>
                openDonateModal({
                    fundraisingId: campaignId,
                    campaigns,
                    onSuccess: refreshRoute,
                })
            );
            return;
        }

        if (action === 'toggle-fav') {
            requireAuth(async (user) => {
                const target = campaigns.find((c) => c.id === campaignId);
                if (!target) return;

                const currentlyFav = isFavourited(campaignId);
                btn.disabled = true;
                try {
                    if (currentlyFav) {
                        await api.customers.removeFavourite(user.id, campaignId);
                        syncFavouriteLocal(campaignId, false);
                        target.favouriteCustomerIds = (target.favouriteCustomerIds || []).filter(
                            (uid) => uid !== user.id
                        );
                        showToast('Removed from favourites.', 'info');
                    } else {
                        await api.customers.addFavourite(user.id, campaignId);
                        syncFavouriteLocal(campaignId, true);
                        const existing = Array.isArray(target.favouriteCustomerIds)
                            ? target.favouriteCustomerIds
                            : [];
                        if (!existing.includes(user.id)) {
                            target.favouriteCustomerIds = [...existing, user.id];
                        }
                        showToast('Added to favourites!', 'success');
                    }
                    renderCards();
                } catch (err) {
                    showToast(err?.message || 'Failed to update favourites.', 'error');
                    btn.disabled = false;
                }
            });
        }
    });

    gridWrap.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter' && event.key !== ' ') return;
        const card = event.target.closest('[data-campaign-href]');
        if (!card || event.target !== card) return;
        event.preventDefault();
        navigate(card.dataset.campaignHref);
    });

    renderCards();
}

export async function openCampaignFormModal({ campaign = null, onSuccess } = {}) {
    if (!isAuthenticated()) {
        requireAuth(() => openCampaignFormModal({ campaign, onSuccess }));
        return;
    }

    const isEdit = Boolean(campaign);
    const admin = isAdmin();
    const currentUser = getState().user;
    let customers = [];

    if (admin) {
        try {
            customers = (await api.customers.list()) || [];
        } catch (err) {
            showToast(err?.message || 'Could not load users for creator selection.', 'error');
            return;
        }
    }

    const selectedCreatorId = isEdit ? campaign.creatorId : currentUser?.id;

    const content = `
        <form id="campaign-modal-form" class="stack" novalidate>
            <div class="form-error-banner" data-form-error></div>

            <div class="form-group">
                <label class="form-label" for="campaign-name">Campaign Name</label>
                <input
                    id="campaign-name"
                    name="name"
                    type="text"
                    class="input"
                    maxlength="256"
                    required
                    placeholder="e.g., Community Solar Microgrid"
                    value="${escapeHtml(campaign?.name || '')}"
                />
                <span class="form-hint">Up to 256 characters.</span>
            </div>

            <div class="form-group">
                <label class="form-label" for="campaign-goal">Funding Goal (EUR)</label>
                <input
                    id="campaign-goal"
                    name="goal"
                    type="number"
                    class="input"
                    min="10"
                    step="0.01"
                    required
                    placeholder="500"
                    value="${escapeHtml(campaign?.goal != null ? String(campaign.goal) : '')}"
                />
                <span class="form-hint">Minimum goal is €10.</span>
            </div>

            <div class="form-group">
                <label class="form-label" for="campaign-description">Description (optional)</label>
                <textarea
                    id="campaign-description"
                    name="description"
                    class="textarea"
                    rows="4"
                    maxlength="10000"
                    placeholder="Tell donors what this campaign is raising funds for..."
                >${escapeHtml(campaign?.description || '')}</textarea>
            </div>

            ${
                admin
                    ? `
                        <div class="form-group">
                            <label class="form-label" for="campaign-creator">Creator (Admin)</label>
                            <select id="campaign-creator" name="creatorId" class="select">
                                ${customers
                                    .map(
                                        (u) => `
                                            <option value="${escapeHtml(u.id)}" ${
                                            u.id === selectedCreatorId ? 'selected' : ''
                                        }>
                                                @${escapeHtml(u.username)}${
                                            u.email ? ` (${escapeHtml(u.email)})` : ''
                                        }
                                            </option>
                                        `
                                    )
                                    .join('')}
                            </select>
                            <span class="form-hint">Defaults to your own account when creating a campaign.</span>
                        </div>
                    `
                    : ''
            }

            <div class="modal-footer">
                <button type="button" class="btn btn-ghost" data-action="cancel">Cancel</button>
                <button type="submit" class="btn btn-primary" data-action="submit">
                    ${isEdit ? 'Save Changes' : 'Create Campaign'}
                </button>
            </div>
        </form>
    `;

    openModal({
        title: isEdit ? 'Edit Campaign' : 'Create New Campaign',
        content,
        size: 'md',
        onMount(modalEl) {
            const form = modalEl.querySelector('#campaign-modal-form');
            const submitBtn = form.querySelector('[data-action="submit"]');
            form.querySelector('[data-action="cancel"]')?.addEventListener('click', closeModal);

            form.addEventListener('submit', async (event) => {
                event.preventDefault();

                const nameVal = form.name.value.trim();
                const goalVal = Number(form.goal.value);
                const descTrimmed = form.description.value.trim();
                const descVal = descTrimmed === '' ? null : descTrimmed;
                const creatorVal =
                    admin && form.creatorId ? form.creatorId.value : campaign?.creatorId;

                submitBtn.disabled = true;
                submitBtn.textContent = isEdit ? 'Saving...' : 'Creating...';

                try {
                    let saved;
                    if (!isEdit) {
                        const createDto = {
                            name: nameVal,
                            goal: goalVal,
                            description: descVal,
                        };
                        if (admin && creatorVal) {
                            createDto.creatorId = creatorVal;
                        }
                        saved = await api.fundraisings.create(createDto);
                        closeModal();
                        showToast(`Campaign "${saved.name}" created!`, 'success');
                    } else {
                        // why: PATCH ignores null fields to support partial updates, so clearing an existing description requires a full PUT.
                        const hadDescription = Boolean(
                            campaign.description && campaign.description.trim() !== ''
                        );
                        const clearedDescription = hadDescription && descVal === null;

                        if (clearedDescription) {
                            const putDto = {
                                name: nameVal,
                                goal: goalVal,
                                description: null,
                                creatorId: admin ? creatorVal : campaign.creatorId,
                            };
                            saved = await api.fundraisings.update(campaign.id, putDto);
                        } else {
                            const patchDto = {};
                            if ((campaign.name || '') !== nameVal) {
                                patchDto.name = nameVal;
                            }
                            if (Number(campaign.goal) !== goalVal) {
                                patchDto.goal = goalVal;
                            }
                            if ((campaign.description || '') !== (descVal || '')) {
                                patchDto.description = descVal;
                            }
                            if (admin && creatorVal && campaign.creatorId !== creatorVal) {
                                patchDto.creatorId = creatorVal;
                            }

                            if (Object.keys(patchDto).length === 0) {
                                closeModal();
                                showToast('No changes to save.', 'info');
                                return;
                            }
                            saved = await api.fundraisings.patch(campaign.id, patchDto);
                        }
                        closeModal();
                        showToast('Campaign updated successfully.', 'success');
                    }

                    if (onSuccess) {
                        await onSuccess(saved);
                    } else {
                        refreshRoute();
                    }
                } catch (err) {
                    applyFormErrors(form, err);
                    submitBtn.disabled = false;
                    submitBtn.textContent = isEdit ? 'Save Changes' : 'Create Campaign';
                }
            });
        },
    });
}
