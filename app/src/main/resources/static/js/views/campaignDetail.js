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
    formatDate,
    calcProgress,
    showToast,
    confirmDialog,
    renderLoading,
    renderEmpty,
} from '../ui.js';
import { navigate, refreshRoute } from '../router.js';
import { requireAuth } from './authModal.js';
import { openCampaignFormModal } from './campaigns.js';
import {
    openDonateModal,
    openEditDonationModal,
    openDonationDetailModal,
    confirmDeleteDonation,
} from './donations.js';

const TOP_DONOR_LIMITS = [3, 5, 10, 20];

function sortDonationsNewestFirst(donations) {
    return [...donations].sort((a, b) => {
        const ta = a.donationDate ? Date.parse(a.donationDate) : 0;
        const tb = b.donationDate ? Date.parse(b.donationDate) : 0;
        return tb - ta;
    });
}

function formatFullName(firstName, lastName) {
    return [firstName, lastName].filter((part) => part && part.trim() !== '').join(' ');
}

export async function renderCampaignDetailView(container, campaignId) {
    container.innerHTML = renderLoading('Loading campaign...');

    const admin = isAdmin();
    let topDonorLimit = 5;
    let campaign;
    let donations = [];
    let topDonors = [];
    let favouredByUsers = [];

    try {
        const requests = [
            api.fundraisings.get(campaignId),
            api.donations.list({ fundraisingId: campaignId }),
            api.fundraisings.topDonors(campaignId, topDonorLimit),
        ];
        if (admin) {
            requests.push(api.fundraisings.favouredBy(campaignId));
        }

        const results = await Promise.all(requests);
        campaign = results[0];
        donations = sortDonationsNewestFirst(results[1] || []);
        topDonors = results[2] || [];
        favouredByUsers = admin ? (results[3] || []) : [];
    } catch (err) {
        const isNotFound = err?.status === 404;
        container.innerHTML = renderEmpty({
            title: isNotFound ? 'Campaign not found' : 'Could not load campaign',
            description: isNotFound
                ? 'This campaign may have been deleted or the link is invalid.'
                : err?.message || 'An unexpected error occurred.',
            actionHtml: `<a data-link href="/campaigns" class="btn btn-secondary">Back to Campaigns</a>`,
        });
        return;
    }

    const currentUser = getState().user;
    const canManageCampaign =
        isAuthenticated() && (admin || currentUser?.id === campaign.creatorId);
    const totalRaised = donations.reduce((sum, d) => sum + (Number(d.amount) || 0), 0);
    const progress = calcProgress(totalRaised, campaign.goal);
    const favActive = isFavourited(campaign.id);
    const favCount = Array.isArray(campaign.favouriteCustomerIds)
        ? campaign.favouriteCustomerIds.length
        : 0;
    const donationCountLabel =
        donations.length === 1 ? '1 donation' : `${donations.length} donations`;

    container.innerHTML = `
        <div class="stack-lg">
            <div class="row-between" style="flex-wrap: wrap; gap: 0.75rem;">
                <a data-link href="/campaigns" class="btn btn-ghost btn-sm">
                    ← Back to Campaigns
                </a>
                ${
                    canManageCampaign
                        ? `
                            <div class="row-gap">
                                <button type="button" class="btn btn-secondary btn-sm" data-action="edit-campaign">
                                    Edit Campaign
                                </button>
                                <button type="button" class="btn btn-danger btn-sm" data-action="delete-campaign">
                                    Delete Campaign
                                </button>
                            </div>
                        `
                        : ''
                }
            </div>

            <div class="two-col-layout">
                <div class="stack-lg">
                    <section class="card">
                        <div class="card-header stack-sm">
                            <div class="row-between" style="align-items: center; gap: 0.75rem;">
                                <h1 class="page-title" style="margin: 0;">${escapeHtml(campaign.name)}</h1>
                                <span class="badge badge-emerald">${Math.round(progress.percent)}% funded</span>
                            </div>
                            <div class="row-gap" style="flex-wrap: wrap;">
                                <span class="badge badge-neutral">
                                    Created by @${escapeHtml(campaign.creatorUsername || 'unknown')}
                                </span>
                            </div>
                        </div>

                        <div class="card-body">
                            ${
                                campaign.description
                                    ? `<p style="margin: 0; white-space: pre-wrap; line-height: 1.65;">${escapeHtml(
                                          campaign.description
                                      )}</p>`
                                    : `<p class="text-muted" style="margin: 0;">No campaign description provided.</p>`
                            }
                        </div>
                    </section>

                    <section class="card">
                        <div class="card-header row-between">
                            <h2 style="margin: 0; font-size: 1.05rem;">
                                Campaign Donations (${donations.length})
                            </h2>
                            <button type="button" class="btn btn-primary btn-sm" data-action="donate-inline">
                                + Donate
                            </button>
                        </div>
                        <div class="card-body" data-campaign-donations></div>
                    </section>
                </div>

                <aside class="stack-lg">
                    <section class="card">
                        <div class="card-body stack">
                            <div class="stat-grid" style="grid-template-columns: repeat(2, minmax(0, 1fr));">
                                <div class="stat-card">
                                    <span class="stat-label">Raised</span>
                                    <span class="stat-value">${escapeHtml(
                                        formatCurrency(progress.raisedNum)
                                    )}</span>
                                </div>
                                <div class="stat-card">
                                    <span class="stat-label">Goal</span>
                                    <span class="stat-value">${escapeHtml(
                                        formatCurrency(progress.goalNum)
                                    )}</span>
                                </div>
                            </div>

                            <div class="progress-wrap">
                                <div class="progress-track">
                                    <div
                                        class="progress-fill"
                                        style="width: ${progress.clampedPercent}%;"
                                    ></div>
                                </div>
                                <div class="progress-meta">
                                    <span class="progress-raised">${Math.round(progress.percent)}% of goal</span>
                                    <span class="progress-goal">${escapeHtml(donationCountLabel)}</span>
                                </div>
                            </div>

                            <div class="row-gap">
                                <button
                                    type="button"
                                    class="btn btn-primary"
                                    style="flex: 1;"
                                    data-action="donate-now"
                                >
                                    Donate Now
                                </button>
                                <button
                                    type="button"
                                    class="fav-btn${favActive ? ' active' : ''}"
                                    data-action="toggle-fav"
                                    aria-pressed="${favActive}"
                                    aria-label="${
                                        favActive
                                            ? 'Remove campaign from favourites'
                                            : 'Add campaign to favourites'
                                    }"
                                    title="${favActive ? 'Remove from favourites' : 'Add to favourites'}"
                                >
                                    <span>♥</span>
                                    <span class="text-sm text-mono" data-fav-count>${favCount}</span>
                                </button>
                            </div>
                        </div>
                    </section>

                    <section class="card">
                        <div class="card-header row-between">
                            <h2 style="margin: 0; font-size: 1.05rem;">Top Donors</h2>
                            <select
                                class="select"
                                style="width: auto;"
                                aria-label="Top donors limit"
                                data-top-donors-limit
                            >
                                ${TOP_DONOR_LIMITS.map(
                                    (n) =>
                                        `<option value="${n}" ${
                                            n === topDonorLimit ? 'selected' : ''
                                        }>Top ${n}</option>`
                                ).join('')}
                            </select>
                        </div>
                        <div class="card-body" data-top-donors-list></div>
                    </section>

                    ${
                        admin
                            ? `
                                <section class="card">
                                    <div class="card-header row-between">
                                        <div class="row-gap">
                                            <h2 style="margin: 0; font-size: 1.05rem;">Favoured By</h2>
                                            <span class="badge badge-admin">ADMIN</span>
                                        </div>
                                        <span class="text-sm text-muted" data-favoured-by-count>
                                            ${favouredByUsers.length}
                                        </span>
                                    </div>
                                    <div class="card-body" data-favoured-by-list></div>
                                </section>
                            `
                            : ''
                    }
                </aside>
            </div>
        </div>
    `;

    const donationsEl = container.querySelector('[data-campaign-donations]');
    const topDonorsEl = container.querySelector('[data-top-donors-list]');
    const topDonorsSelect = container.querySelector('[data-top-donors-limit]');
    const favouredByEl = container.querySelector('[data-favoured-by-list]');
    const favouredByCountEl = container.querySelector('[data-favoured-by-count]');
    const favBtn = container.querySelector('[data-action="toggle-fav"]');
    const favCountEl = container.querySelector('[data-fav-count]');

    function renderDonationsSection() {
        if (donations.length === 0) {
            donationsEl.innerHTML = renderEmpty({
                title: 'No donations yet',
                description: 'Be the first to contribute to this campaign.',
                actionHtml: `<button type="button" class="btn btn-primary btn-sm" data-action="empty-donate">Make First Donation</button>`,
            });
            donationsEl.querySelector('[data-action="empty-donate"]')?.addEventListener('click', () => {
                triggerDonate();
            });
            return;
        }

        const user = getState().user;
        const canManageDonation = (d) =>
            isAuthenticated() && (isAdmin() || user?.id === d.customerId);

        donationsEl.innerHTML = `
            <div class="list-divided">
                ${donations
                    .map((d) => {
                        const managed = canManageDonation(d);
                        return `
                            <div class="list-item stack-sm">
                                <div class="row-between" style="flex-wrap: wrap; gap: 0.5rem;">
                                    <div class="row-gap" style="flex-wrap: wrap;">
                                        <strong class="text-mono">${escapeHtml(
                                            formatCurrency(d.amount)
                                        )}</strong>
                                        <span class="badge badge-neutral">@${escapeHtml(
                                            d.customerUsername || 'unknown'
                                        )}</span>
                                        <span class="text-muted text-sm">${escapeHtml(
                                            formatDate(d.donationDate)
                                        )}</span>
                                    </div>
                                    <div class="row-gap">
                                        <button
                                            type="button"
                                            class="btn btn-ghost btn-sm"
                                            data-donation-action="inspect"
                                            data-id="${escapeHtml(d.id)}"
                                        >
                                            Details
                                        </button>
                                        ${
                                            managed
                                                ? `
                                                    <button
                                                        type="button"
                                                        class="btn btn-secondary btn-sm"
                                                        data-donation-action="edit"
                                                        data-id="${escapeHtml(d.id)}"
                                                    >
                                                        Edit
                                                    </button>
                                                    <button
                                                        type="button"
                                                        class="btn btn-danger btn-sm"
                                                        data-donation-action="delete"
                                                        data-id="${escapeHtml(d.id)}"
                                                    >
                                                        Delete
                                                    </button>
                                                `
                                                : ''
                                        }
                                    </div>
                                </div>
                                ${
                                    d.description
                                        ? `<p class="text-sm" style="margin: 0; white-space: pre-wrap;">${escapeHtml(
                                              d.description
                                          )}</p>`
                                        : ''
                                }
                            </div>
                        `;
                    })
                    .join('')}
            </div>
        `;
    }

    function renderTopDonorsSection(donors) {
        if (!donors || donors.length === 0) {
            topDonorsEl.innerHTML = `<p class="text-muted text-sm" style="margin: 0;">No donors yet for this campaign.</p>`;
            return;
        }

        topDonorsEl.innerHTML = `
            <ol class="rank-list">
                ${donors
                    .map((donor, idx) => {
                        const fullName = formatFullName(donor.firstName, donor.lastName);
                        return `
                            <li class="rank-item row-between">
                                <div class="row-gap" style="min-width: 0;">
                                    <span class="rank-num">#${idx + 1}</span>
                                    <div class="stack-sm" style="min-width: 0; gap: 0.1rem;">
                                        <strong>@${escapeHtml(donor.username || 'unknown')}</strong>
                                        ${
                                            fullName
                                                ? `<span class="text-muted text-sm">${escapeHtml(
                                                      fullName
                                                  )}</span>`
                                                : ''
                                        }
                                    </div>
                                </div>
                                <span class="text-mono">
                                    <strong>${escapeHtml(
                                        formatCurrency(donor.totalDonated)
                                    )}</strong>
                                </span>
                            </li>
                        `;
                    })
                    .join('')}
            </ol>
        `;
    }

    function renderFavouredBySection() {
        if (!admin || !favouredByEl) return;

        if (favouredByCountEl) {
            favouredByCountEl.textContent = String(favouredByUsers.length);
        }

        if (favouredByUsers.length === 0) {
            favouredByEl.innerHTML = `<p class="text-muted text-sm" style="margin: 0;">No users have favourited this campaign yet.</p>`;
            return;
        }

        favouredByEl.innerHTML = `
            <div class="list-divided">
                ${favouredByUsers
                    .map(
                        (u) => `
                            <div class="list-item row-between" style="gap: 0.5rem;">
                                <div class="stack-sm" style="min-width: 0; gap: 0.1rem;">
                                    <strong>@${escapeHtml(u.username || 'unknown')}</strong>
                                    <span class="text-muted text-sm">${escapeHtml(u.email || '')}</span>
                                </div>
                                <button
                                    type="button"
                                    class="btn btn-ghost btn-sm"
                                    data-remove-fav-user="${escapeHtml(u.id)}"
                                    title="Remove favourite for @${escapeHtml(u.username || 'user')}"
                                >
                                    Remove
                                </button>
                            </div>
                        `
                    )
                    .join('')}
            </div>
        `;
    }

    function triggerDonate() {
        requireAuth(() =>
            openDonateModal({
                fundraisingId: campaign.id,
                onSuccess: refreshRoute,
            })
        );
    }

    container.querySelector('[data-action="donate-now"]')?.addEventListener('click', triggerDonate);
    container.querySelector('[data-action="donate-inline"]')?.addEventListener('click', triggerDonate);

    container.querySelector('[data-action="edit-campaign"]')?.addEventListener('click', () => {
        openCampaignFormModal({
            campaign,
            onSuccess: refreshRoute,
        });
    });

    container.querySelector('[data-action="delete-campaign"]')?.addEventListener('click', async () => {
        const confirmed = await confirmDialog({
            title: 'Delete Campaign',
            message: `Are you sure you want to permanently delete "${campaign.name}"? All associated donations (${donations.length}) and favourites will also be permanently deleted.`,
            confirmText: 'Delete Campaign',
            danger: true,
        });
        if (!confirmed) return;

        try {
            await api.fundraisings.remove(campaign.id);
            syncFavouriteLocal(campaign.id, false);
            showToast('Campaign deleted.', 'success');
            navigate('/campaigns');
        } catch (err) {
            showToast(err?.message || 'Failed to delete campaign.', 'error');
        }
    });

    favBtn?.addEventListener('click', () => {
        requireAuth(async (user) => {
            const currentlyFav = isFavourited(campaign.id);
            favBtn.disabled = true;
            try {
                if (currentlyFav) {
                    await api.customers.removeFavourite(user.id, campaign.id);
                    syncFavouriteLocal(campaign.id, false);
                    campaign.favouriteCustomerIds = (campaign.favouriteCustomerIds || []).filter(
                        (uid) => uid !== user.id
                    );
                    if (admin) {
                        favouredByUsers = favouredByUsers.filter((u) => u.id !== user.id);
                        renderFavouredBySection();
                    }
                    showToast('Removed from favourites.', 'info');
                } else {
                    await api.customers.addFavourite(user.id, campaign.id);
                    syncFavouriteLocal(campaign.id, true);
                    const existing = Array.isArray(campaign.favouriteCustomerIds)
                        ? campaign.favouriteCustomerIds
                        : [];
                    if (!existing.includes(user.id)) {
                        campaign.favouriteCustomerIds = [...existing, user.id];
                    }
                    if (admin) {
                        try {
                            favouredByUsers = (await api.fundraisings.favouredBy(campaign.id)) || [];
                            renderFavouredBySection();
                        } catch {
                            // Ignore refresh failure of admin sidebar
                        }
                    }
                    showToast('Added to favourites!', 'success');
                }

                const nowFav = isFavourited(campaign.id);
                favBtn.classList.toggle('active', nowFav);
                favBtn.setAttribute('aria-pressed', String(nowFav));
                if (favCountEl) {
                    favCountEl.textContent = String((campaign.favouriteCustomerIds || []).length);
                }
            } catch (err) {
                showToast(err?.message || 'Failed to update favourites.', 'error');
            } finally {
                favBtn.disabled = false;
            }
        });
    });

    topDonorsSelect?.addEventListener('change', async () => {
        const newLimit = Number(topDonorsSelect.value) || 5;
        topDonorLimit = newLimit;
        topDonorsEl.innerHTML = renderLoading('Updating leaderboard...');
        try {
            topDonors = (await api.fundraisings.topDonors(campaignId, newLimit)) || [];
            renderTopDonorsSection(topDonors);
        } catch (err) {
            topDonorsEl.innerHTML = `<p class="text-muted text-sm">${escapeHtml(
                err?.message || 'Failed to load top donors.'
            )}</p>`;
        }
    });

    donationsEl.addEventListener('click', (event) => {
        const btn = event.target.closest('button[data-donation-action][data-id]');
        if (!btn) return;
        const action = btn.dataset.donationAction;
        const id = btn.dataset.id;
        const donation = donations.find((d) => d.id === id);

        if (action === 'inspect') {
            openDonationDetailModal(id);
        } else if (action === 'edit' && donation) {
            openEditDonationModal(donation, {
                onSuccess: refreshRoute,
            });
        } else if (action === 'delete' && donation) {
            confirmDeleteDonation(donation, {
                onSuccess: refreshRoute,
            });
        }
    });

    favouredByEl?.addEventListener('click', async (event) => {
        const btn = event.target.closest('button[data-remove-fav-user]');
        if (!btn) return;
        const targetUserId = btn.dataset.removeFavUser;
        btn.disabled = true;
        try {
            await api.customers.removeFavourite(targetUserId, campaign.id);
            favouredByUsers = favouredByUsers.filter((u) => u.id !== targetUserId);
            campaign.favouriteCustomerIds = (campaign.favouriteCustomerIds || []).filter(
                (uid) => uid !== targetUserId
            );
            if (getState().user?.id === targetUserId) {
                syncFavouriteLocal(campaign.id, false);
                favBtn?.classList.remove('active');
                favBtn?.setAttribute('aria-pressed', 'false');
            }
            if (favCountEl) {
                favCountEl.textContent = String(campaign.favouriteCustomerIds.length);
            }
            renderFavouredBySection();
            showToast('Favourite removed.', 'info');
        } catch (err) {
            showToast(err?.message || 'Failed to remove favourite.', 'error');
            btn.disabled = false;
        }
    });

    renderDonationsSection();
    renderTopDonorsSection(topDonors);
    renderFavouredBySection();
}
