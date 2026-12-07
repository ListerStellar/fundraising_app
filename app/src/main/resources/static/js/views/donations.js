import { getState, isAuthenticated, isAdmin, isFavourited, syncFavouriteLocal } from '../state.js';
import { api } from '../api.js';
import {
    escapeHtml,
    formatCurrency,
    formatDate,
    showToast,
    openModal,
    closeModal,
    confirmDialog,
    applyFormErrors,
    renderLoading,
    renderEmpty,
} from '../ui.js';
import { refreshRoute } from '../router.js';
import { requireAuth } from './authModal.js';

const PRESET_AMOUNTS = [10, 25, 50, 100];
const LOYALTY_FAVOURITE_THRESHOLD = 100;

function truncateText(text, maxLen = 80) {
    if (!text) return '';
    return text.length > maxLen ? `${text.slice(0, maxLen).trimEnd()}…` : text;
}

function sortDonationsNewestFirst(donations) {
    return [...donations].sort((a, b) => {
        const ta = a.donationDate ? Date.parse(a.donationDate) : 0;
        const tb = b.donationDate ? Date.parse(b.donationDate) : 0;
        return tb - ta;
    });
}

export async function renderDonationsView(container) {
    container.innerHTML = renderLoading('Loading donations...');

    let campaigns = [];
    let customers = [];
    let initialDonations = [];

    try {
        const requests = [api.fundraisings.list(), api.donations.list()];
        if (isAdmin()) {
            requests.push(api.customers.list());
        }
        const results = await Promise.all(requests);
        campaigns = results[0] || [];
        initialDonations = results[1] || [];
        customers = isAdmin() ? (results[2] || []) : [];
    } catch (err) {
        container.innerHTML = renderEmpty({
            title: 'Could not load donations',
            description: err?.message || 'An unexpected error occurred while loading donations.',
            actionHtml: `<button type="button" class="btn btn-secondary" data-action="retry">Retry</button>`,
        });
        container.querySelector('[data-action="retry"]')?.addEventListener('click', () => {
            renderDonationsView(container);
        });
        return;
    }

    const campaignMap = new Map(campaigns.map((c) => [c.id, c]));
    let selectedFundraisingId = '';
    let selectedCustomerId = '';
    let myOnly = false;
    let currentDonations = sortDonationsNewestFirst(initialDonations);

    const admin = isAdmin();
    const authed = isAuthenticated();
    const currentUser = getState().user;

    container.innerHTML = `
        <div class="stack-lg">
            <div class="page-header row-between">
                <div>
                    <h1 class="page-title">Donations</h1>
                    <p class="page-subtitle">Explore contributions across all fundraising campaigns.</p>
                </div>
                <button type="button" class="btn btn-primary" data-action="new-donation">
                    + Make a Donation
                </button>
            </div>

            <div class="stat-grid" data-donations-stats></div>

            <div class="toolbar">
                <div class="toolbar-group">
                    <select class="select" aria-label="Filter by campaign" data-filter="fundraising">
                        <option value="">All Campaigns</option>
                        ${campaigns
                            .map(
                                (c) =>
                                    `<option value="${escapeHtml(c.id)}">${escapeHtml(c.name)}</option>`
                            )
                            .join('')}
                    </select>

                    ${
                        authed
                            ? `<button type="button" class="filter-chip" data-filter="mine">My Donations</button>`
                            : ''
                    }

                    ${
                        admin
                            ? `<select class="select" aria-label="Filter by donor" data-filter="customer">
                                <option value="">All Donors</option>
                                ${customers
                                    .map(
                                        (u) =>
                                            `<option value="${escapeHtml(u.id)}">@${escapeHtml(u.username)}${
                                                u.email ? ` (${escapeHtml(u.email)})` : ''
                                            }</option>`
                                    )
                                    .join('')}
                            </select>`
                            : ''
                    }
                </div>

                <div class="toolbar-group">
                    <button type="button" class="btn btn-ghost btn-sm" data-action="clear-filters" hidden>
                        Reset Filters
                    </button>
                </div>
            </div>

            <div data-donations-list></div>
        </div>
    `;

    const statsEl = container.querySelector('[data-donations-stats]');
    const listEl = container.querySelector('[data-donations-list]');
    const campaignSelect = container.querySelector('[data-filter="fundraising"]');
    const mineBtn = container.querySelector('[data-filter="mine"]');
    const customerSelect = container.querySelector('[data-filter="customer"]');
    const clearFiltersBtn = container.querySelector('[data-action="clear-filters"]');

    function updateFilterControls() {
        const hasFilters = Boolean(selectedFundraisingId || selectedCustomerId || myOnly);
        if (clearFiltersBtn) {
            clearFiltersBtn.hidden = !hasFilters;
        }
        if (mineBtn) {
            mineBtn.classList.toggle('active', myOnly);
            mineBtn.setAttribute('aria-pressed', String(myOnly));
        }
        if (customerSelect) {
            customerSelect.value = selectedCustomerId;
        }
        if (campaignSelect) {
            campaignSelect.value = selectedFundraisingId;
        }
    }

    function renderStats(donations) {
        const totalAmount = donations.reduce((sum, d) => sum + (Number(d.amount) || 0), 0);
        const avgAmount = donations.length > 0 ? totalAmount / donations.length : 0;

        statsEl.innerHTML = `
            <div class="stat-card">
                <span class="stat-label">Matching Donations</span>
                <span class="stat-value">${donations.length}</span>
            </div>
            <div class="stat-card">
                <span class="stat-label">Total Contributed</span>
                <span class="stat-value">${escapeHtml(formatCurrency(totalAmount))}</span>
            </div>
            <div class="stat-card">
                <span class="stat-label">Average Donation</span>
                <span class="stat-value">${escapeHtml(formatCurrency(avgAmount))}</span>
            </div>
        `;
    }

    function renderList(donations) {
        renderStats(donations);

        if (donations.length === 0) {
            const hasFilters = Boolean(selectedFundraisingId || selectedCustomerId || myOnly);
            listEl.innerHTML = renderEmpty({
                title: hasFilters ? 'No donations match your filters' : 'No donations yet',
                description: hasFilters
                    ? 'Try clearing or adjusting your active campaign or donor filter.'
                    : 'Be the first to support a fundraising campaign.',
                actionHtml: hasFilters
                    ? `<button type="button" class="btn btn-secondary" data-action="empty-reset">Reset Filters</button>`
                    : `<button type="button" class="btn btn-primary" data-action="empty-donate">+ Make a Donation</button>`,
            });
            listEl.querySelector('[data-action="empty-reset"]')?.addEventListener('click', () => {
                selectedFundraisingId = '';
                selectedCustomerId = '';
                myOnly = false;
                updateFilterControls();
                fetchAndRender();
            });
            listEl.querySelector('[data-action="empty-donate"]')?.addEventListener('click', () => {
                requireAuth(() =>
                    openDonateModal({
                        fundraisingId: selectedFundraisingId || null,
                        campaigns,
                        onSuccess: fetchAndRender,
                    })
                );
            });
            return;
        }

        const user = getState().user;
        const canManage = (d) => isAuthenticated() && (isAdmin() || user?.id === d.customerId);

        listEl.innerHTML = `
            <div class="card">
                <div class="table-wrap">
                    <table class="table">
                        <thead>
                            <tr>
                                <th>Amount</th>
                                <th>Campaign</th>
                                <th>Donor</th>
                                <th>Date</th>
                                <th>Message</th>
                                <th style="text-align: right;">Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${donations
                                .map((d) => {
                                    const campaign = campaignMap.get(d.fundraisingId);
                                    const campaignName = campaign ? campaign.name : 'View Campaign';
                                    const managed = canManage(d);
                                    return `
                                        <tr>
                                            <td class="text-mono">
                                                <strong>${escapeHtml(formatCurrency(d.amount))}</strong>
                                            </td>
                                            <td>
                                                <a data-link href="/campaigns/${escapeHtml(d.fundraisingId)}">
                                                    ${escapeHtml(campaignName)}
                                                </a>
                                            </td>
                                            <td>
                                                <span class="badge badge-neutral">@${escapeHtml(
                                                    d.customerUsername || 'unknown'
                                                )}</span>
                                            </td>
                                            <td class="text-muted text-sm">
                                                ${escapeHtml(formatDate(d.donationDate))}
                                            </td>
                                            <td class="text-sm">
                                                ${
                                                    d.description
                                                        ? escapeHtml(truncateText(d.description, 90))
                                                        : '<span class="text-muted">—</span>'
                                                }
                                            </td>
                                            <td>
                                                <div class="row-gap" style="justify-content: flex-end;">
                                                    <button
                                                        type="button"
                                                        class="btn btn-ghost btn-sm"
                                                        data-action="inspect"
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
                                                                    data-action="edit"
                                                                    data-id="${escapeHtml(d.id)}"
                                                                >
                                                                    Edit
                                                                </button>
                                                                <button
                                                                    type="button"
                                                                    class="btn btn-danger btn-sm"
                                                                    data-action="delete"
                                                                    data-id="${escapeHtml(d.id)}"
                                                                >
                                                                    Delete
                                                                </button>
                                                            `
                                                            : ''
                                                    }
                                                </div>
                                            </td>
                                        </tr>
                                    `;
                                })
                                .join('')}
                        </tbody>
                    </table>
                </div>
            </div>
        `;
    }

    async function fetchAndRender() {
        listEl.innerHTML = renderLoading('Loading donations...');
        const params = {};
        if (selectedFundraisingId) {
            params.fundraisingId = selectedFundraisingId;
        }
        if (admin) {
            if (selectedCustomerId) {
                params.customerId = selectedCustomerId;
            }
        } else if (myOnly && isAuthenticated() && currentUser?.id) {
            params.customerId = currentUser.id;
        }

        try {
            const fetched = await api.donations.list(params);
            currentDonations = sortDonationsNewestFirst(fetched || []);
            renderList(currentDonations);
        } catch (err) {
            listEl.innerHTML = renderEmpty({
                title: 'Failed to load donations',
                description: err?.message || 'Please try again.',
                actionHtml: `<button type="button" class="btn btn-secondary" data-action="retry-list">Retry</button>`,
            });
            listEl.querySelector('[data-action="retry-list"]')?.addEventListener('click', fetchAndRender);
        }
    }

    container.querySelector('[data-action="new-donation"]')?.addEventListener('click', () => {
        requireAuth(() =>
            openDonateModal({
                fundraisingId: selectedFundraisingId || null,
                campaigns,
                onSuccess: fetchAndRender,
            })
        );
    });

    campaignSelect?.addEventListener('change', () => {
        selectedFundraisingId = campaignSelect.value;
        updateFilterControls();
        fetchAndRender();
    });

    mineBtn?.addEventListener('click', () => {
        myOnly = !myOnly;
        if (admin) {
            selectedCustomerId = myOnly && currentUser?.id ? currentUser.id : '';
        }
        updateFilterControls();
        fetchAndRender();
    });

    customerSelect?.addEventListener('change', () => {
        selectedCustomerId = customerSelect.value;
        myOnly = Boolean(currentUser?.id && selectedCustomerId === currentUser.id);
        updateFilterControls();
        fetchAndRender();
    });

    clearFiltersBtn?.addEventListener('click', () => {
        selectedFundraisingId = '';
        selectedCustomerId = '';
        myOnly = false;
        updateFilterControls();
        fetchAndRender();
    });

    listEl.addEventListener('click', (event) => {
        const btn = event.target.closest('button[data-action][data-id]');
        if (!btn) return;
        const action = btn.dataset.action;
        const id = btn.dataset.id;
        const donation = currentDonations.find((d) => d.id === id);

        if (action === 'inspect') {
            openDonationDetailModal(id);
        } else if (action === 'edit' && donation) {
            openEditDonationModal(donation, {
                campaigns,
                onSuccess: fetchAndRender,
            });
        } else if (action === 'delete' && donation) {
            confirmDeleteDonation(donation, {
                onSuccess: fetchAndRender,
            });
        }
    });

    updateFilterControls();
    renderList(currentDonations);
}

export async function openDonateModal({ fundraisingId = null, campaigns = null, onSuccess } = {}) {
    if (!isAuthenticated()) {
        requireAuth(() => openDonateModal({ fundraisingId, campaigns, onSuccess }));
        return;
    }

    let campaignList = campaigns;
    let customerList = [];
    const admin = isAdmin();
    const currentUser = getState().user;

    try {
        const loaders = [];
        if (!campaignList) {
            loaders.push(
                api.fundraisings.list().then((res) => {
                    campaignList = res || [];
                })
            );
        }
        if (admin) {
            loaders.push(
                api.customers.list().then((res) => {
                    customerList = res || [];
                })
            );
        }
        if (loaders.length > 0) {
            await Promise.all(loaders);
        }
    } catch (err) {
        showToast(err?.message || 'Could not load donation form data.', 'error');
        return;
    }

    if (!campaignList || campaignList.length === 0) {
        showToast('No campaigns are available to donate to yet.', 'info');
        return;
    }

    const defaultCampaignId = fundraisingId || campaignList[0].id;

    const content = `
        <form id="donate-modal-form" class="stack" novalidate>
            <div class="form-error-banner" data-form-error></div>

            <div class="form-group">
                <label class="form-label" for="donate-campaign">Campaign</label>
                <select id="donate-campaign" name="fundraisingId" class="select" required>
                    ${campaignList
                        .map(
                            (c) => `
                                <option value="${escapeHtml(c.id)}" ${
                                c.id === defaultCampaignId ? 'selected' : ''
                            }>
                                    ${escapeHtml(c.name)} (Goal: ${escapeHtml(formatCurrency(c.goal))})
                                </option>
                            `
                        )
                        .join('')}
                </select>
            </div>

            <div class="form-group">
                <label class="form-label" for="donate-amount">Amount (EUR)</label>
                <div class="row-gap" style="flex-wrap: wrap; margin-bottom: 0.5rem;">
                    ${PRESET_AMOUNTS.map(
                        (amt) => `
                            <button
                                type="button"
                                class="filter-chip${amt === 25 ? ' active' : ''}"
                                data-preset-amount="${amt}"
                            >
                                €${amt}
                            </button>
                        `
                    ).join('')}
                </div>
                <input
                    id="donate-amount"
                    name="amount"
                    type="number"
                    class="input"
                    min="1"
                    step="0.01"
                    value="25"
                    required
                    placeholder="Enter amount in EUR"
                />
                <span class="form-hint">Minimum donation is €1. Contributions of €100+ automatically add this campaign to your favourites.</span>
            </div>

            <div class="form-group">
                <label class="form-label" for="donate-description">Message (optional)</label>
                <textarea
                    id="donate-description"
                    name="description"
                    class="textarea"
                    rows="3"
                    maxlength="1000"
                    placeholder="Leave a message of support..."
                ></textarea>
            </div>

            ${
                admin
                    ? `
                        <div class="form-group">
                            <label class="form-label" for="donate-customer">Donor (Admin)</label>
                            <select id="donate-customer" name="customerId" class="select">
                                ${customerList
                                    .map(
                                        (u) => `
                                            <option value="${escapeHtml(u.id)}" ${
                                            u.id === currentUser?.id ? 'selected' : ''
                                        }>
                                                @${escapeHtml(u.username)}${
                                            u.email ? ` (${escapeHtml(u.email)})` : ''
                                        }
                                            </option>
                                        `
                                    )
                                    .join('')}
                            </select>
                            <span class="form-hint">Defaults to your own account.</span>
                        </div>
                    `
                    : ''
            }

            <div class="modal-footer">
                <button type="button" class="btn btn-ghost" data-action="cancel">Cancel</button>
                <button type="submit" class="btn btn-primary" data-action="submit">Donate</button>
            </div>
        </form>
    `;

    openModal({
        title: 'Make a Donation',
        content,
        size: 'md',
        onMount(modalEl) {
            const form = modalEl.querySelector('#donate-modal-form');
            const amountInput = form.querySelector('#donate-amount');
            const presetBtns = Array.from(form.querySelectorAll('[data-preset-amount]'));
            const submitBtn = form.querySelector('[data-action="submit"]');

            const syncPresetHighlight = () => {
                const currentVal = Number(amountInput.value);
                presetBtns.forEach((btn) => {
                    btn.classList.toggle('active', Number(btn.dataset.presetAmount) === currentVal);
                });
            };

            presetBtns.forEach((btn) => {
                btn.addEventListener('click', () => {
                    amountInput.value = btn.dataset.presetAmount;
                    syncPresetHighlight();
                });
            });

            amountInput.addEventListener('input', syncPresetHighlight);
            form.querySelector('[data-action="cancel"]')?.addEventListener('click', closeModal);

            form.addEventListener('submit', async (event) => {
                event.preventDefault();
                const amountVal = Number(amountInput.value);
                const selectedFundraising = form.fundraisingId.value;
                const descTrimmed = form.description.value.trim();

                if (!Number.isFinite(amountVal) || amountVal < 1) {
                    applyFormErrors(form, {
                        detail: 'Please enter a donation amount of at least €1.',
                        fieldErrors: { amount: 'Donation amount must be at least €1.' },
                    });
                    return;
                }

                const dto = {
                    fundraisingId: selectedFundraising,
                    amount: amountVal,
                    description: descTrimmed === '' ? null : descTrimmed,
                };
                if (admin && form.customerId && form.customerId.value) {
                    dto.customerId = form.customerId.value;
                }

                submitBtn.disabled = true;
                submitBtn.textContent = 'Checking campaign...';

                try {
                    // why: Smart Donate & Loyalty Workflow orchestrates 4 coordinated API steps from one button:
                    // 1) live campaign & progress pre-check (confirming over-funding), 2) create donation,
                    // 3) loyalty auto-favourite at €100+ single or cumulative total, 4) Top-5 leaderboard check.
                    const [liveCampaign, existingDonations] = await Promise.all([
                        api.fundraisings.get(selectedFundraising),
                        api.donations.list({ fundraisingId: selectedFundraising }),
                    ]);

                    const goal = Number(liveCampaign?.goal) || 0;
                    const raisedBefore = (existingDonations || []).reduce(
                        (sum, d) => sum + (Number(d.amount) || 0),
                        0
                    );

                    if (goal > 0 && raisedBefore >= goal) {
                        const proceed = await confirmDialog({
                            title: 'Campaign Goal Already Reached',
                            message: `"${liveCampaign.name}" has already raised ${formatCurrency(
                                raisedBefore
                            )} of its ${formatCurrency(goal)} goal. Would you still like to contribute ${formatCurrency(
                                amountVal
                            )}?`,
                            confirmText: 'Donate Anyway',
                        });
                        if (!proceed) {
                            return;
                        }
                    }

                    const crossedGoal =
                        goal > 0 && raisedBefore < goal && raisedBefore + amountVal >= goal;

                    if (submitBtn.isConnected) {
                        submitBtn.textContent = 'Submitting...';
                    }
                    const created = await api.donations.create(dto);
                    const effectiveDonorId = created.customerId || dto.customerId || currentUser?.id;
                    const donatedAmount = Number(created.amount) || amountVal;

                    const priorByDonor = (existingDonations || [])
                        .filter((d) => String(d.customerId) === String(effectiveDonorId))
                        .reduce((sum, d) => sum + (Number(d.amount) || 0), 0);
                    const cumulativeByDonor = priorByDonor + donatedAmount;

                    let autoFavourited = false;
                    if (
                        effectiveDonorId &&
                        (donatedAmount >= LOYALTY_FAVOURITE_THRESHOLD ||
                            cumulativeByDonor >= LOYALTY_FAVOURITE_THRESHOLD)
                    ) {
                        try {
                            const isSelf = String(effectiveDonorId) === String(currentUser?.id);
                            let alreadyFavourited = false;
                            if (isSelf) {
                                alreadyFavourited = isFavourited(selectedFundraising);
                            } else {
                                const donorFavs =
                                    (await api.customers.getFavourites(effectiveDonorId)) || [];
                                alreadyFavourited = donorFavs.some(
                                    (f) => String(f.id) === String(selectedFundraising)
                                );
                            }

                            if (!alreadyFavourited) {
                                await api.customers.addFavourite(
                                    effectiveDonorId,
                                    selectedFundraising
                                );
                                if (isSelf) {
                                    syncFavouriteLocal(selectedFundraising, true);
                                }
                                autoFavourited = true;
                            }
                        } catch {
                            // Non-blocking bonus step: never mask a completed donation
                        }
                    }

                    let topDonorRank = null;
                    try {
                        const topDonors =
                            (await api.fundraisings.topDonors(selectedFundraising, 5)) || [];
                        const rankIndex = topDonors.findIndex(
                            (td) => String(td.customerId) === String(effectiveDonorId)
                        );
                        if (rankIndex !== -1) {
                            topDonorRank = rankIndex + 1;
                        }
                    } catch {
                        // Non-blocking leaderboard lookup: never mask a completed donation
                    }

                    closeModal();

                    const highlights = [`Thank you! Donated ${formatCurrency(donatedAmount)}`];
                    if (crossedGoal) {
                        highlights.push('Campaign goal reached!');
                    }
                    if (autoFavourited) {
                        highlights.push('Added to favourites');
                    }
                    if (topDonorRank !== null) {
                        highlights.push(`Ranked #${topDonorRank} Top Donor`);
                    }
                    showToast(highlights.join(' · '), 'success');

                    if (onSuccess) {
                        await onSuccess(created);
                    } else {
                        refreshRoute();
                    }
                } catch (err) {
                    if (form.isConnected) {
                        applyFormErrors(form, err);
                        submitBtn.disabled = false;
                        submitBtn.textContent = 'Donate';
                    } else {
                        showToast(
                            err?.detail || err?.message || 'Could not complete donation.',
                            'error'
                        );
                    }
                }
            });
        },
    });
}

export async function openEditDonationModal(donation, { campaigns = null, onSuccess } = {}) {
    if (!donation) return;

    let campaignList = campaigns;
    let customerList = [];
    const admin = isAdmin();

    try {
        const loaders = [];
        if (!campaignList) {
            loaders.push(
                api.fundraisings.list().then((res) => {
                    campaignList = res || [];
                })
            );
        }
        if (admin) {
            loaders.push(
                api.customers.list().then((res) => {
                    customerList = res || [];
                })
            );
        }
        if (loaders.length > 0) {
            await Promise.all(loaders);
        }
    } catch (err) {
        showToast(err?.message || 'Could not load edit donation form.', 'error');
        return;
    }

    const content = `
        <form id="edit-donation-form" class="stack" novalidate>
            <div class="form-error-banner" data-form-error></div>

            <div class="form-group">
                <label class="form-label" for="edit-donate-campaign">Campaign</label>
                <select id="edit-donate-campaign" name="fundraisingId" class="select" required>
                    ${(campaignList || [])
                        .map(
                            (c) => `
                                <option value="${escapeHtml(c.id)}" ${
                                c.id === donation.fundraisingId ? 'selected' : ''
                            }>
                                    ${escapeHtml(c.name)}
                                </option>
                            `
                        )
                        .join('')}
                </select>
            </div>

            <div class="form-group">
                <label class="form-label" for="edit-donate-amount">Amount (EUR)</label>
                <input
                    id="edit-donate-amount"
                    name="amount"
                    type="number"
                    class="input"
                    min="1"
                    step="0.01"
                    required
                    value="${escapeHtml(String(donation.amount ?? ''))}"
                />
                <span class="form-hint">Minimum donation is €1.</span>
            </div>

            <div class="form-group">
                <label class="form-label" for="edit-donate-description">Message (optional)</label>
                <textarea
                    id="edit-donate-description"
                    name="description"
                    class="textarea"
                    rows="3"
                    maxlength="1000"
                    placeholder="Leave blank to clear message"
                >${escapeHtml(donation.description || '')}</textarea>
            </div>

            ${
                admin
                    ? `
                        <div class="form-group">
                            <label class="form-label" for="edit-donate-customer">Donor (Admin)</label>
                            <select id="edit-donate-customer" name="customerId" class="select">
                                ${customerList
                                    .map(
                                        (u) => `
                                            <option value="${escapeHtml(u.id)}" ${
                                            u.id === donation.customerId ? 'selected' : ''
                                        }>
                                                @${escapeHtml(u.username)}${
                                            u.email ? ` (${escapeHtml(u.email)})` : ''
                                        }
                                            </option>
                                        `
                                    )
                                    .join('')}
                            </select>
                        </div>
                    `
                    : ''
            }

            <div class="modal-footer">
                <button type="button" class="btn btn-ghost" data-action="cancel">Cancel</button>
                <button type="submit" class="btn btn-primary" data-action="submit">Save Changes</button>
            </div>
        </form>
    `;

    openModal({
        title: 'Edit Donation',
        content,
        size: 'md',
        onMount(modalEl) {
            const form = modalEl.querySelector('#edit-donation-form');
            const submitBtn = form.querySelector('[data-action="submit"]');
            form.querySelector('[data-action="cancel"]')?.addEventListener('click', closeModal);

            form.addEventListener('submit', async (event) => {
                event.preventDefault();
                const newFundraisingId = form.fundraisingId.value;
                const newAmount = Number(form.amount.value);
                const newDescTrimmed = form.description.value.trim();
                const newDesc = newDescTrimmed === '' ? null : newDescTrimmed;
                const newCustomerId =
                    admin && form.customerId ? form.customerId.value : donation.customerId;

                // why: PATCH ignores null fields to support partial updates, so clearing an existing description requires a full PUT.
                const hadDescription = Boolean(
                    donation.description && donation.description.trim() !== ''
                );
                const clearedDescription = hadDescription && newDesc === null;

                submitBtn.disabled = true;
                submitBtn.textContent = 'Saving...';

                try {
                    let updated;
                    if (clearedDescription) {
                        const putDto = {
                            amount: newAmount,
                            description: null,
                            fundraisingId: newFundraisingId,
                            customerId: admin ? newCustomerId : donation.customerId,
                        };
                        updated = await api.donations.update(donation.id, putDto);
                    } else {
                        const patchDto = {};
                        if (Number(donation.amount) !== newAmount) {
                            patchDto.amount = newAmount;
                        }
                        if ((donation.description || '') !== (newDesc || '')) {
                            patchDto.description = newDesc;
                        }
                        if (donation.fundraisingId !== newFundraisingId) {
                            patchDto.fundraisingId = newFundraisingId;
                        }
                        if (admin && donation.customerId !== newCustomerId) {
                            patchDto.customerId = newCustomerId;
                        }

                        if (Object.keys(patchDto).length === 0) {
                            closeModal();
                            showToast('No changes to save.', 'info');
                            return;
                        }
                        updated = await api.donations.patch(donation.id, patchDto);
                    }

                    closeModal();
                    showToast('Donation updated successfully.', 'success');
                    if (onSuccess) {
                        await onSuccess(updated);
                    } else {
                        refreshRoute();
                    }
                } catch (err) {
                    applyFormErrors(form, err);
                    submitBtn.disabled = false;
                    submitBtn.textContent = 'Save Changes';
                }
            });
        },
    });
}

export async function openDonationDetailModal(donationId) {
    if (!donationId) return;

    openModal({
        title: 'Donation Details',
        content: `<div data-donation-detail-body>${renderLoading('Loading donation details...')}</div>`,
        size: 'md',
        async onMount(modalEl) {
            const bodyEl = modalEl.querySelector('[data-donation-detail-body]');
            try {
                const donation = await api.donations.get(donationId);
                let campaignName = 'View Campaign';
                try {
                    const campaign = await api.fundraisings.get(donation.fundraisingId);
                    if (campaign?.name) campaignName = campaign.name;
                } catch {
                    // Fallback to generic link text if campaign lookup fails
                }

                bodyEl.innerHTML = `
                    <div class="stack">
                        <div class="stat-grid">
                            <div class="stat-card">
                                <span class="stat-label">Amount</span>
                                <span class="stat-value">${escapeHtml(
                                    formatCurrency(donation.amount)
                                )}</span>
                            </div>
                            <div class="stat-card">
                                <span class="stat-label">Date</span>
                                <span class="stat-value text-sm">${escapeHtml(
                                    formatDate(donation.donationDate)
                                )}</span>
                            </div>
                        </div>

                        <div class="list-divided">
                            <div class="list-item row-between">
                                <span class="text-muted text-sm">Donor</span>
                                <span class="badge badge-neutral">@${escapeHtml(
                                    donation.customerUsername || 'unknown'
                                )}</span>
                            </div>
                            <div class="list-item row-between">
                                <span class="text-muted text-sm">Campaign</span>
                                <a
                                    data-link
                                    data-close-on-nav
                                    href="/campaigns/${escapeHtml(donation.fundraisingId)}"
                                >
                                    ${escapeHtml(campaignName)}
                                </a>
                            </div>
                            <div class="list-item stack-sm">
                                <span class="text-muted text-sm">Message</span>
                                <p style="margin: 0; white-space: pre-wrap;">${
                                    donation.description
                                        ? escapeHtml(donation.description)
                                        : '<span class="text-muted">No message provided.</span>'
                                }</p>
                            </div>
                        </div>

                        <div class="modal-footer">
                            <button type="button" class="btn btn-secondary" data-action="close">Close</button>
                        </div>
                    </div>
                `;

                bodyEl.querySelector('[data-action="close"]')?.addEventListener('click', closeModal);
                bodyEl.querySelector('[data-close-on-nav]')?.addEventListener('click', closeModal);
            } catch (err) {
                bodyEl.innerHTML = `
                    <div class="stack">
                        <div class="form-error-banner">${escapeHtml(
                            err?.message || 'Failed to load donation details.'
                        )}</div>
                        <div class="modal-footer">
                            <button type="button" class="btn btn-secondary" data-action="close">Close</button>
                        </div>
                    </div>
                `;
                bodyEl.querySelector('[data-action="close"]')?.addEventListener('click', closeModal);
            }
        },
    });
}

export async function confirmDeleteDonation(donation, { onSuccess } = {}) {
    if (!donation) return false;

    const confirmed = await confirmDialog({
        title: 'Delete Donation',
        message: `Are you sure you want to permanently delete this ${formatCurrency(
            donation.amount
        )} donation? This action cannot be undone.`,
        confirmText: 'Delete Donation',
        danger: true,
    });

    if (!confirmed) return false;

    try {
        await api.donations.remove(donation.id);
        showToast('Donation deleted.', 'success');
        if (onSuccess) {
            await onSuccess();
        }
        return true;
    } catch (err) {
        showToast(err?.message || 'Failed to delete donation.', 'error');
        return false;
    }
}
