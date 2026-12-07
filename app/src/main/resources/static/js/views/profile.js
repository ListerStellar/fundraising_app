import { getState, isAuthenticated, updateCurrentUser, clearAuth } from '../state.js';
import { api } from '../api.js';
import {
  escapeHtml,
  formatCurrency,
  formatDate,
  showToast,
  confirmDialog,
  applyFormErrors,
  renderLoading,
  renderEmpty,
} from '../ui.js';
import { navigate, refreshRoute } from '../router.js';
import { openAuthModal } from './authModal.js';

export async function renderProfileView(container) {
  if (!isAuthenticated()) {
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Profile</h1>
            <p class="page-subtitle">Manage your account settings and view your fundraising activity.</p>
          </div>
        </div>
        ${renderEmpty({
          title: 'Sign in to view your profile',
          description: 'Access your personal details, created campaigns, and donation history.',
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
  container.innerHTML = renderLoading('Loading your profile...');

  let freshCustomer;
  let allCampaigns = [];
  let myDonations = [];
  try {
    [freshCustomer, allCampaigns, myDonations] = await Promise.all([
      api.customers.get(user.id),
      api.fundraisings.list(),
      api.donations.list({ customerId: user.id }),
    ]);
    updateCurrentUser(freshCustomer);
  } catch (err) {
    showToast(err?.message || 'Failed to load profile', 'error');
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Profile</h1>
          </div>
        </div>
        ${renderEmpty({
          title: 'Could not load profile',
          description: err?.message || 'An unexpected error occurred while loading your account.',
          actionHtml: '<button type="button" class="btn btn-secondary" data-action="retry">Try Again</button>',
        })}
      </div>
    `;
    const retryBtn = container.querySelector('[data-action="retry"]');
    if (retryBtn) {
      retryBtn.addEventListener('click', () => renderProfileView(container));
    }
    return;
  }

  const myCampaigns = (allCampaigns || []).filter((c) => c.creatorId === freshCustomer.id);
  const donationsList = (myDonations || []).slice().sort((a, b) => {
    return new Date(b.donationDate || 0) - new Date(a.donationDate || 0);
  });
  const totalDonated = donationsList.reduce((sum, d) => sum + Number(d.amount || 0), 0);
  const favCount = (freshCustomer.favouriteFundraisingIds || []).length;
  const roleBadgeClass = freshCustomer.role === 'ADMIN' ? 'badge badge-admin' : 'badge badge-neutral';

  const campaignsMap = new Map((allCampaigns || []).map((c) => [c.id, c]));

  const myCampaignsHtml = myCampaigns.length === 0
    ? '<p class="text-muted text-sm">You have not created any campaigns yet. <a href="/campaigns" data-link>Start one on Campaigns</a>.</p>'
    : `
      <div class="list-divided">
        ${myCampaigns.map((c) => `
          <div class="list-item row-between">
            <a href="/campaigns/${escapeHtml(c.id)}" data-link style="font-weight: 500;">
              ${escapeHtml(c.name)}
            </a>
            <span class="text-muted text-sm text-mono">${escapeHtml(formatCurrency(c.goal))}</span>
          </div>
        `).join('')}
      </div>
    `;

  const recentDonations = donationsList.slice(0, 5);
  const recentDonationsHtml = recentDonations.length === 0
    ? '<p class="text-muted text-sm">You have not made any donations yet.</p>'
    : `
      <div class="list-divided">
        ${recentDonations.map((d) => {
          const campaign = campaignsMap.get(d.fundraisingId);
          const campaignName = campaign ? campaign.name : 'View campaign';
          return `
            <div class="list-item row-between">
              <div class="stack-sm">
                <a href="/campaigns/${escapeHtml(d.fundraisingId)}" data-link style="font-weight: 500;">
                  ${escapeHtml(campaignName)}
                </a>
                <span class="text-muted text-sm">${escapeHtml(formatDate(d.donationDate))}</span>
              </div>
              <span class="badge badge-emerald text-mono">${escapeHtml(formatCurrency(d.amount))}</span>
            </div>
          `;
        }).join('')}
      </div>
    `;

  container.innerHTML = `
    <div class="stack-lg">
      <div class="page-header">
        <div class="stack-sm">
          <div class="row-gap">
            <h1 class="page-title">@${escapeHtml(freshCustomer.username)}</h1>
            <span class="${roleBadgeClass}">${escapeHtml(freshCustomer.role || 'USER')}</span>
          </div>
          <p class="page-subtitle">${escapeHtml(freshCustomer.email)}</p>
        </div>
      </div>

      <div class="stat-grid">
        <div class="stat-card">
          <span class="stat-label">My Campaigns</span>
          <span class="stat-value">${myCampaigns.length}</span>
          <a href="/campaigns" data-link class="stat-link">Browse campaigns →</a>
        </div>
        <div class="stat-card">
          <span class="stat-label">My Donations</span>
          <span class="stat-value">${donationsList.length}</span>
          <span class="text-sm text-muted">Total: ${escapeHtml(formatCurrency(totalDonated))}</span>
        </div>
        <div class="stat-card">
          <span class="stat-label">Favourites</span>
          <span class="stat-value">${favCount}</span>
          <a href="/favourites" data-link class="stat-link">View favourites →</a>
        </div>
      </div>

      <div class="two-col-layout">
        <div class="stack-lg">
          <section class="card">
            <div class="card-header">
              <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">Edit Profile</h2>
            </div>
            <div class="card-body">
              <form id="profile-edit-form" class="stack" novalidate>
                <div class="form-error-banner" data-form-error></div>

                <div class="form-row">
                  <div class="form-group">
                    <label class="form-label" for="profile-username">Username</label>
                    <input
                      id="profile-username"
                      name="username"
                      type="text"
                      class="input"
                      required
                      maxlength="100"
                      value="${escapeHtml(freshCustomer.username || '')}"
                    />
                  </div>
                  <div class="form-group">
                    <label class="form-label" for="profile-email">Email</label>
                    <input
                      id="profile-email"
                      name="email"
                      type="email"
                      class="input"
                      required
                      maxlength="254"
                      value="${escapeHtml(freshCustomer.email || '')}"
                    />
                  </div>
                </div>

                <div class="form-row">
                  <div class="form-group">
                    <label class="form-label" for="profile-first-name">First Name</label>
                    <input
                      id="profile-first-name"
                      name="firstName"
                      type="text"
                      class="input"
                      maxlength="100"
                      placeholder="Optional"
                      value="${escapeHtml(freshCustomer.firstName || '')}"
                    />
                  </div>
                  <div class="form-group">
                    <label class="form-label" for="profile-last-name">Last Name</label>
                    <input
                      id="profile-last-name"
                      name="lastName"
                      type="text"
                      class="input"
                      maxlength="100"
                      placeholder="Optional"
                      value="${escapeHtml(freshCustomer.lastName || '')}"
                    />
                  </div>
                </div>

                <div class="form-row">
                  <div class="form-group">
                    <label class="form-label" for="profile-phone">Phone Number</label>
                    <input
                      id="profile-phone"
                      name="phoneNumber"
                      type="tel"
                      class="input"
                      maxlength="20"
                      placeholder="e.g. +353871234567"
                      value="${escapeHtml(freshCustomer.phoneNumber || '')}"
                    />
                    <span class="form-hint">Optional, 3-20 digits with optional leading +.</span>
                  </div>
                  <div class="form-group">
                    <label class="form-label" for="profile-password">New Password</label>
                    <input
                      id="profile-password"
                      name="password"
                      type="password"
                      class="input"
                      autocomplete="new-password"
                      minlength="6"
                      maxlength="100"
                      placeholder="Leave blank to keep current"
                    />
                    <span class="form-hint">Min 6 characters. Required if clearing a saved optional field.</span>
                  </div>
                </div>

                <div class="row-between">
                  <span class="text-muted text-sm">Changes are saved immediately to your account.</span>
                  <button type="submit" class="btn btn-primary" data-submit-btn>Save Changes</button>
                </div>
              </form>
            </div>
          </section>

          <section class="card danger-zone">
            <div class="card-header">
              <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">Danger Zone</h2>
            </div>
            <div class="card-body row-between">
              <div class="stack-sm">
                <strong class="text-sm">Delete Account</strong>
                <p class="text-muted text-sm">
                  Permanently delete your account, all campaigns you own, and all donations you have made.
                </p>
              </div>
              <button type="button" class="btn btn-danger" data-action="delete-account">Delete Account</button>
            </div>
          </section>
        </div>

        <aside class="stack-lg">
          <section class="card">
            <div class="card-header row-between">
              <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">My Campaigns</h2>
              <span class="badge badge-neutral">${myCampaigns.length}</span>
            </div>
            <div class="card-body">
              ${myCampaignsHtml}
            </div>
          </section>

          <section class="card">
            <div class="card-header row-between">
              <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">Recent Donations</h2>
              <a href="/donations" data-link class="btn btn-ghost btn-sm">View all</a>
            </div>
            <div class="card-body">
              ${recentDonationsHtml}
            </div>
          </section>
        </aside>
      </div>
    </div>
  `;

  const form = container.querySelector('#profile-edit-form');
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const submitBtn = form.querySelector('[data-submit-btn]');
    const formData = new FormData(form);

    const username = String(formData.get('username') || '').trim();
    const email = String(formData.get('email') || '').trim();
    const firstName = String(formData.get('firstName') || '').trim();
    const lastName = String(formData.get('lastName') || '').trim();
    const phoneNumber = String(formData.get('phoneNumber') || '').trim();
    const password = String(formData.get('password') || '');

    const origFirst = freshCustomer.firstName ?? '';
    const origLast = freshCustomer.lastName ?? '';
    const origPhone = freshCustomer.phoneNumber ?? '';

    // why: PATCH treats null as "leave unchanged", so clearing a saved optional field requires a full PUT (which also requires a password).
    const clearedOptional =
      (origFirst !== '' && firstName === '') ||
      (origLast !== '' && lastName === '') ||
      (origPhone !== '' && phoneNumber === '');

    if (clearedOptional) {
      if (!password || password.length < 6) {
        applyFormErrors(form, {
          detail:
            'To remove First Name, Last Name, or Phone Number, please enter a password (at least 6 characters).',
          message:
            'To remove First Name, Last Name, or Phone Number, please enter a password (at least 6 characters).',
          fieldErrors: {
            password: 'Enter a password (at least 6 characters) to clear optional fields.',
          },
        });
        return;
      }

      const putDto = {
        username,
        email,
        password,
        firstName: firstName !== '' ? firstName : null,
        lastName: lastName !== '' ? lastName : null,
        phoneNumber: phoneNumber !== '' ? phoneNumber : null,
      };

      submitBtn.disabled = true;
      try {
        const updated = await api.customers.update(freshCustomer.id, putDto);
        updateCurrentUser(updated);
        showToast('Profile updated successfully', 'success');
        await renderProfileView(container);
      } catch (err) {
        submitBtn.disabled = false;
        applyFormErrors(form, err);
      }
      return;
    }

    const patchDto = {};
    if (username !== (freshCustomer.username || '')) {
      patchDto.username = username;
    }
    if (email !== (freshCustomer.email || '')) {
      patchDto.email = email;
    }
    if (firstName !== '' && firstName !== origFirst) {
      patchDto.firstName = firstName;
    }
    if (lastName !== '' && lastName !== origLast) {
      patchDto.lastName = lastName;
    }
    if (phoneNumber !== '' && phoneNumber !== origPhone) {
      patchDto.phoneNumber = phoneNumber;
    }
    if (password !== '') {
      patchDto.password = password;
    }

    if (Object.keys(patchDto).length === 0) {
      showToast('No changes to save', 'info');
      return;
    }

    submitBtn.disabled = true;
    try {
      const updated = await api.customers.patch(freshCustomer.id, patchDto);
      updateCurrentUser(updated);
      showToast('Profile updated successfully', 'success');
      await renderProfileView(container);
    } catch (err) {
      submitBtn.disabled = false;
      applyFormErrors(form, err);
    }
  });

  const deleteBtn = container.querySelector('[data-action="delete-account"]');
  deleteBtn.addEventListener('click', async () => {
    const confirmed = await confirmDialog({
      title: 'Delete Account',
      message:
        'This action is permanent and cannot be undone. Deleting your account will also permanently delete all campaigns you own and all donations you have made. Continue?',
      confirmText: 'Delete Account',
      danger: true,
    });
    if (!confirmed) return;

    deleteBtn.disabled = true;
    try {
      await api.customers.remove(freshCustomer.id);
      clearAuth();
      showToast('Your account has been permanently deleted', 'info');
      navigate('/campaigns');
    } catch (err) {
      deleteBtn.disabled = false;
      showToast(err?.message || 'Failed to delete account', 'error');
    }
  });
}
