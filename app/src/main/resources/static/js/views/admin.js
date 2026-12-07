import {
  getState,
  isAuthenticated,
  isAdmin,
  updateCurrentUser,
  syncFavouriteLocal,
  clearAuth,
} from '../state.js';
import { api, ApiError } from '../api.js';
import {
  escapeHtml,
  formatCurrency,
  showToast,
  openModal,
  closeModal,
  confirmDialog,
  applyFormErrors,
  renderLoading,
  renderEmpty,
} from '../ui.js';
import { navigate, refreshRoute } from '../router.js';
import { openAuthModal } from './authModal.js';

export async function renderAdminView(container) {
  if (!isAuthenticated()) {
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Admin Dashboard</h1>
            <p class="page-subtitle">Manage customer accounts, roles, and favourites.</p>
          </div>
        </div>
        ${renderEmpty({
          title: 'Sign in required',
          description: 'Sign in with an administrator account to access user management.',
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

  if (!isAdmin()) {
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Admin Dashboard</h1>
          </div>
        </div>
        ${renderEmpty({
          title: 'Access Denied',
          description: 'You do not have administrator permissions to view this page.',
          actionHtml: '<a href="/campaigns" data-link class="btn btn-primary">Back to Campaigns</a>',
        })}
      </div>
    `;
    return;
  }

  container.innerHTML = renderLoading('Loading admin dashboard...');

  let users = [];
  try {
    users = (await api.customers.list()) || [];
  } catch (err) {
    showToast(err?.message || 'Failed to load customers', 'error');
    container.innerHTML = `
      <div class="stack-lg">
        <div class="page-header">
          <div>
            <h1 class="page-title">Admin Dashboard</h1>
          </div>
        </div>
        ${renderEmpty({
          title: 'Could not load users',
          description: err?.message || 'An unexpected error occurred while fetching customers.',
          actionHtml: '<button type="button" class="btn btn-secondary" data-action="retry">Try Again</button>',
        })}
      </div>
    `;
    const retryBtn = container.querySelector('[data-action="retry"]');
    if (retryBtn) {
      retryBtn.addEventListener('click', () => renderAdminView(container));
    }
    return;
  }

  const currentUserId = getState().user?.id;

  container.innerHTML = `
    <div class="stack-lg">
      <div class="page-header">
        <div class="stack-sm">
          <div class="row-gap">
            <h1 class="page-title">Admin Dashboard</h1>
            <span class="badge badge-admin">ADMIN</span>
          </div>
          <p class="page-subtitle">Search accounts, manage user roles, and curate user favourites.</p>
        </div>
        <button type="button" class="btn btn-primary" data-action="create-user">+ Create User</button>
      </div>

      <section class="card">
        <div class="card-header">
          <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">Find User</h2>
        </div>
        <div class="card-body stack">
          <form id="admin-search-form" class="toolbar" novalidate>
            <div class="toolbar-group" style="flex: 1;">
              <input
                type="text"
                name="query"
                class="input"
                placeholder="Enter username or email..."
                aria-label="Username or email"
              />
              <select name="mode" class="select" aria-label="Search mode">
                <option value="auto">Auto</option>
                <option value="username">By Username</option>
                <option value="email">By Email</option>
              </select>
            </div>
            <div class="toolbar-group">
              <button type="submit" class="btn btn-primary" data-search-btn>Search</button>
              <button type="button" class="btn btn-ghost" data-search-clear hidden>Clear</button>
            </div>
          </form>
          <div data-search-result></div>
        </div>
      </section>

      <section class="card">
        <div class="card-header row-between">
          <div class="row-gap">
            <h2 class="page-subtitle" style="font-weight: 600; color: inherit;">Users Directory</h2>
            <span class="badge badge-neutral" data-users-count>${users.length}</span>
          </div>
        </div>
        <div class="card-body">
          <div class="table-wrap" data-users-table-wrap>
            ${renderUsersTable(users, currentUserId)}
          </div>
        </div>
      </section>
    </div>
  `;

  const searchForm = container.querySelector('#admin-search-form');
  const searchResultEl = container.querySelector('[data-search-result]');
  const searchClearBtn = container.querySelector('[data-search-clear]');
  const tableWrap = container.querySelector('[data-users-table-wrap]');
  const usersCountEl = container.querySelector('[data-users-count]');

  async function reloadUsersDirectory() {
    try {
      users = (await api.customers.list()) || [];
      usersCountEl.textContent = String(users.length);
      tableWrap.innerHTML = renderUsersTable(users, getState().user?.id);
      bindUserRowActions(tableWrap);
    } catch (err) {
      showToast(err?.message || 'Failed to refresh users', 'error');
    }
  }

  function bindUserRowActions(rootEl) {
    rootEl.querySelectorAll('[data-edit-user]').forEach((btn) => {
      btn.addEventListener('click', () => {
        openEditUserModal(btn.dataset.editUser, async () => {
          if (!isAdmin()) {
            refreshRoute();
            return;
          }
          await reloadUsersDirectory();
          searchResultEl.innerHTML = '';
          searchClearBtn.hidden = true;
        });
      });
    });

    rootEl.querySelectorAll('[data-fav-user]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const userId = btn.dataset.favUser;
        const matched = users.find((u) => u.id === userId) || { id: userId, username: btn.dataset.username || 'user' };
        openUserFavouritesModal(matched, reloadUsersDirectory);
      });
    });

    rootEl.querySelectorAll('[data-delete-user]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const userId = btn.dataset.deleteUser;
        const target = users.find((u) => u.id === userId);
        const username = target?.username || btn.dataset.username || 'this user';
        const targetRole = target?.role || btn.dataset.role || 'USER';
        const isSelf = userId === getState().user?.id;

        let message = `Are you sure you want to permanently delete @${username}? All campaigns and donations owned by this user will also be deleted.`;
        if (targetRole === 'ADMIN') {
          message = `WARNING: @${username} is an ADMIN account. Deleting this administrator will permanently remove their account along with all their campaigns and donations.${isSelf ? ' You are deleting your own account and will be signed out immediately.' : ''}`;
        }

        const confirmed = await confirmDialog({
          title: targetRole === 'ADMIN' ? 'Delete Administrator Account' : 'Delete User',
          message,
          confirmText: 'Delete User',
          danger: true,
        });
        if (!confirmed) return;

        btn.disabled = true;
        try {
          await api.customers.remove(userId);
          if (isSelf) {
            clearAuth();
            showToast('Your account has been deleted', 'info');
            navigate('/campaigns');
            return;
          }
          showToast(`User @${username} deleted`, 'info');
          searchResultEl.innerHTML = '';
          searchClearBtn.hidden = true;
          await reloadUsersDirectory();
        } catch (err) {
          btn.disabled = false;
          showToast(err?.message || 'Failed to delete user', 'error');
        }
      });
    });
  }

  bindUserRowActions(tableWrap);

  const createBtn = container.querySelector('[data-action="create-user"]');
  createBtn.addEventListener('click', () => {
    openCreateUserModal(reloadUsersDirectory);
  });

  searchClearBtn.addEventListener('click', () => {
    searchForm.reset();
    searchResultEl.innerHTML = '';
    searchClearBtn.hidden = true;
  });

  searchForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const formData = new FormData(searchForm);
    const query = String(formData.get('query') || '').trim();
    const mode = String(formData.get('mode') || 'auto');

    if (!query) {
      showToast('Enter a username or email to search', 'info');
      return;
    }

    const useEmail = mode === 'email' || (mode === 'auto' && query.includes('@'));
    const params = useEmail ? { email: query } : { username: query };
    const searchBtn = searchForm.querySelector('[data-search-btn]');
    searchBtn.disabled = true;
    searchResultEl.innerHTML = renderLoading('Searching...');
    searchClearBtn.hidden = false;

    try {
      const customer = await api.customers.search(params);
      const roleClass = customer.role === 'ADMIN' ? 'badge badge-admin' : 'badge badge-neutral';
      const fullName = [customer.firstName, customer.lastName].filter(Boolean).join(' ');
      const favCount = (customer.favouriteFundraisingIds || []).length;

      searchResultEl.innerHTML = `
        <div class="card">
          <div class="card-body row-between">
            <div class="stack-sm">
              <div class="row-gap">
                <strong>@${escapeHtml(customer.username)}</strong>
                <span class="${roleClass}">${escapeHtml(customer.role || 'USER')}</span>
              </div>
              <div class="text-sm text-muted">${escapeHtml(customer.email)}</div>
              <div class="text-sm text-muted">
                ${fullName ? escapeHtml(fullName) : 'No name set'}
                ${customer.phoneNumber ? ` · ${escapeHtml(customer.phoneNumber)}` : ''}
                · ${favCount} ${favCount === 1 ? 'favourite' : 'favourites'}
              </div>
            </div>
            <div class="row-gap">
              <button
                type="button"
                class="btn btn-secondary btn-sm"
                data-edit-user="${escapeHtml(customer.id)}"
              >Edit / Role</button>
              <button
                type="button"
                class="btn btn-ghost btn-sm"
                data-fav-user="${escapeHtml(customer.id)}"
                data-username="${escapeHtml(customer.username)}"
              >Favourites</button>
            </div>
          </div>
        </div>
      `;
      bindUserRowActions(searchResultEl);
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) {
        searchResultEl.innerHTML = `
          <div class="form-error-banner">
            No user found with ${useEmail ? 'email' : 'username'} "${escapeHtml(query)}".
          </div>
        `;
      } else {
        searchResultEl.innerHTML = `
          <div class="form-error-banner">
            ${escapeHtml(err?.message || 'Search failed')}
          </div>
        `;
      }
    } finally {
      searchBtn.disabled = false;
    }
  });
}

function renderUsersTable(users, currentUserId) {
  if (!users || users.length === 0) {
    return renderEmpty({
      title: 'No users found',
      description: 'Create a customer account to get started.',
    });
  }

  return `
    <table class="table">
      <thead>
        <tr>
          <th>Username</th>
          <th>Email</th>
          <th>Name</th>
          <th>Phone</th>
          <th>Role</th>
          <th>Favourites</th>
          <th>Actions</th>
        </tr>
      </thead>
      <tbody>
        ${users.map((u) => {
          const fullName = [u.firstName, u.lastName].filter(Boolean).join(' ');
          const roleClass = u.role === 'ADMIN' ? 'badge badge-admin' : 'badge badge-neutral';
          const favCount = (u.favouriteFundraisingIds || []).length;
          const isSelf = u.id === currentUserId;

          return `
            <tr>
              <td>
                <strong>@${escapeHtml(u.username)}</strong>
                ${isSelf ? '<span class="badge badge-emerald">You</span>' : ''}
              </td>
              <td class="text-sm">${escapeHtml(u.email)}</td>
              <td class="text-sm">${fullName ? escapeHtml(fullName) : '<span class="text-muted">—</span>'}</td>
              <td class="text-sm text-mono">${u.phoneNumber ? escapeHtml(u.phoneNumber) : '<span class="text-muted">—</span>'}</td>
              <td><span class="${roleClass}">${escapeHtml(u.role || 'USER')}</span></td>
              <td class="text-sm text-mono">${favCount}</td>
              <td>
                <div class="row-gap">
                  <button
                    type="button"
                    class="btn btn-secondary btn-sm"
                    data-edit-user="${escapeHtml(u.id)}"
                  >Edit / Role</button>
                  <button
                    type="button"
                    class="btn btn-ghost btn-sm"
                    data-fav-user="${escapeHtml(u.id)}"
                    data-username="${escapeHtml(u.username)}"
                  >Favourites</button>
                  <button
                    type="button"
                    class="btn btn-danger btn-sm"
                    data-delete-user="${escapeHtml(u.id)}"
                    data-username="${escapeHtml(u.username)}"
                    data-role="${escapeHtml(u.role || 'USER')}"
                  >Delete</button>
                </div>
              </td>
            </tr>
          `;
        }).join('')}
      </tbody>
    </table>
  `;
}

function openCreateUserModal(onCreated) {
  const content = `
    <form id="admin-create-user-form" class="stack" novalidate>
      <div class="form-error-banner" data-form-error></div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="create-username">Username</label>
          <input id="create-username" name="username" type="text" class="input" required maxlength="100" />
        </div>
        <div class="form-group">
          <label class="form-label" for="create-email">Email</label>
          <input id="create-email" name="email" type="email" class="input" required maxlength="254" />
        </div>
      </div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="create-password">Password</label>
          <input id="create-password" name="password" type="password" class="input" required minlength="6" maxlength="100" autocomplete="new-password" />
          <span class="form-hint">Minimum 6 characters.</span>
        </div>
        <div class="form-group">
          <label class="form-label" for="create-role">Role</label>
          <select id="create-role" name="role" class="select">
            <option value="USER" selected>USER</option>
            <option value="ADMIN">ADMIN</option>
          </select>
        </div>
      </div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="create-first-name">First Name</label>
          <input id="create-first-name" name="firstName" type="text" class="input" maxlength="100" placeholder="Optional" />
        </div>
        <div class="form-group">
          <label class="form-label" for="create-last-name">Last Name</label>
          <input id="create-last-name" name="lastName" type="text" class="input" maxlength="100" placeholder="Optional" />
        </div>
      </div>

      <div class="form-group">
        <label class="form-label" for="create-phone">Phone Number</label>
        <input id="create-phone" name="phoneNumber" type="tel" class="input" maxlength="20" placeholder="Optional, e.g. +353871234567" />
        <span class="form-hint">3-20 digits with optional leading +.</span>
      </div>

      <div class="modal-footer">
        <button type="button" class="btn btn-ghost" data-cancel-modal>Cancel</button>
        <button type="submit" class="btn btn-primary" data-submit-btn>Create User</button>
      </div>
    </form>
  `;

  openModal({
    title: 'Create User',
    size: 'md',
    content,
    onMount(modalEl) {
      const form = modalEl.querySelector('#admin-create-user-form');
      const cancelBtn = modalEl.querySelector('[data-cancel-modal]');
      cancelBtn.addEventListener('click', closeModal);

      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const submitBtn = form.querySelector('[data-submit-btn]');
        const formData = new FormData(form);

        const dto = {
          username: String(formData.get('username') || '').trim(),
          email: String(formData.get('email') || '').trim(),
          password: String(formData.get('password') || ''),
          role: String(formData.get('role') || 'USER'),
        };

        const firstName = String(formData.get('firstName') || '').trim();
        const lastName = String(formData.get('lastName') || '').trim();
        const phoneNumber = String(formData.get('phoneNumber') || '').trim();

        if (firstName !== '') dto.firstName = firstName;
        if (lastName !== '') dto.lastName = lastName;
        if (phoneNumber !== '') dto.phoneNumber = phoneNumber;

        submitBtn.disabled = true;
        try {
          await api.customers.create(dto);
          closeModal();
          showToast(`User @${dto.username} created`, 'success');
          if (onCreated) await onCreated();
        } catch (err) {
          submitBtn.disabled = false;
          applyFormErrors(form, err);
        }
      });
    },
  });
}

async function openEditUserModal(userId, onSaved) {
  let freshUser;
  try {
    freshUser = await api.customers.get(userId);
  } catch (err) {
    showToast(err?.message || 'Failed to load user details', 'error');
    return;
  }

  const content = `
    <form id="admin-edit-user-form" class="stack" novalidate>
      <div class="form-error-banner" data-form-error></div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="edit-username">Username</label>
          <input id="edit-username" name="username" type="text" class="input" required maxlength="100" value="${escapeHtml(freshUser.username || '')}" />
        </div>
        <div class="form-group">
          <label class="form-label" for="edit-email">Email</label>
          <input id="edit-email" name="email" type="email" class="input" required maxlength="254" value="${escapeHtml(freshUser.email || '')}" />
        </div>
      </div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="edit-role">Role</label>
          <select id="edit-role" name="role" class="select">
            <option value="USER" ${freshUser.role === 'USER' ? 'selected' : ''}>USER</option>
            <option value="ADMIN" ${freshUser.role === 'ADMIN' ? 'selected' : ''}>ADMIN</option>
          </select>
        </div>
        <div class="form-group">
          <label class="form-label" for="edit-password">Reset Password</label>
          <input id="edit-password" name="password" type="password" class="input" minlength="6" maxlength="100" autocomplete="new-password" placeholder="Leave blank to keep current" />
          <span class="form-hint">Min 6 chars. Required if clearing optional fields.</span>
        </div>
      </div>

      <div class="form-row">
        <div class="form-group">
          <label class="form-label" for="edit-first-name">First Name</label>
          <input id="edit-first-name" name="firstName" type="text" class="input" maxlength="100" placeholder="Optional" value="${escapeHtml(freshUser.firstName || '')}" />
        </div>
        <div class="form-group">
          <label class="form-label" for="edit-last-name">Last Name</label>
          <input id="edit-last-name" name="lastName" type="text" class="input" maxlength="100" placeholder="Optional" value="${escapeHtml(freshUser.lastName || '')}" />
        </div>
      </div>

      <div class="form-group">
        <label class="form-label" for="edit-phone">Phone Number</label>
        <input id="edit-phone" name="phoneNumber" type="tel" class="input" maxlength="20" placeholder="Optional, e.g. +353871234567" value="${escapeHtml(freshUser.phoneNumber || '')}" />
      </div>

      <div class="modal-footer">
        <button type="button" class="btn btn-ghost" data-cancel-modal>Cancel</button>
        <button type="submit" class="btn btn-primary" data-submit-btn>Save Changes</button>
      </div>
    </form>
  `;

  openModal({
    title: `Edit @${freshUser.username}`,
    size: 'md',
    content,
    onMount(modalEl) {
      const form = modalEl.querySelector('#admin-edit-user-form');
      const cancelBtn = modalEl.querySelector('[data-cancel-modal]');
      cancelBtn.addEventListener('click', closeModal);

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
        const role = String(formData.get('role') || freshUser.role || 'USER');

        const origFirst = freshUser.firstName ?? '';
        const origLast = freshUser.lastName ?? '';
        const origPhone = freshUser.phoneNumber ?? '';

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
            role,
          };

          submitBtn.disabled = true;
          try {
            const updated = await api.customers.update(freshUser.id, putDto);
            if (updated.id === getState().user?.id) {
              updateCurrentUser(updated);
            }
            closeModal();
            showToast(`User @${updated.username} updated`, 'success');
            if (onSaved) await onSaved(updated);
          } catch (err) {
            submitBtn.disabled = false;
            applyFormErrors(form, err);
          }
          return;
        }

        const patchDto = {};
        if (username !== (freshUser.username || '')) patchDto.username = username;
        if (email !== (freshUser.email || '')) patchDto.email = email;
        if (firstName !== '' && firstName !== origFirst) patchDto.firstName = firstName;
        if (lastName !== '' && lastName !== origLast) patchDto.lastName = lastName;
        if (phoneNumber !== '' && phoneNumber !== origPhone) patchDto.phoneNumber = phoneNumber;
        if (password !== '') patchDto.password = password;
        if (role !== (freshUser.role || 'USER')) patchDto.role = role;

        if (Object.keys(patchDto).length === 0) {
          showToast('No changes to save', 'info');
          return;
        }

        submitBtn.disabled = true;
        try {
          const updated = await api.customers.patch(freshUser.id, patchDto);
          if (updated.id === getState().user?.id) {
            updateCurrentUser(updated);
          }
          closeModal();
          showToast(`User @${updated.username} updated`, 'success');
          if (onSaved) await onSaved(updated);
        } catch (err) {
          submitBtn.disabled = false;
          applyFormErrors(form, err);
        }
      });
    },
  });
}

function openUserFavouritesModal(user, onChanged) {
  openModal({
    title: `Favourites — @${user.username}`,
    size: 'md',
    content: `<div data-fav-modal-body>${renderLoading('Loading favourites...')}</div>`,
    onMount(modalEl) {
      const bodyEl = modalEl.querySelector('[data-fav-modal-body]');

      async function loadAndRender() {
        bodyEl.innerHTML = renderLoading('Loading favourites...');
        let favs = [];
        let campaigns = [];
        try {
          [favs, campaigns] = await Promise.all([
            api.customers.getFavourites(user.id),
            api.fundraisings.list(),
          ]);
        } catch (err) {
          bodyEl.innerHTML = `<div class="form-error-banner">${escapeHtml(err?.message || 'Failed to load favourites')}</div>`;
          return;
        }

        const favIds = new Set((favs || []).map((f) => f.id));
        const availableToAdd = (campaigns || []).filter((c) => !favIds.has(c.id));

        const addSectionHtml = availableToAdd.length === 0
          ? '<p class="text-muted text-sm">All existing campaigns are already in this user\'s favourites.</p>'
          : `
            <div class="row-gap">
              <select class="select" data-add-fav-select style="flex: 1;">
                ${availableToAdd.map((c) => `
                  <option value="${escapeHtml(c.id)}">${escapeHtml(c.name)} (${escapeHtml(formatCurrency(c.goal))})</option>
                `).join('')}
              </select>
              <button type="button" class="btn btn-primary btn-sm" data-add-fav-btn>Add</button>
            </div>
          `;

        const listHtml = favs.length === 0
          ? '<p class="text-muted text-sm">This user has no favourite campaigns.</p>'
          : `
            <div class="list-divided">
              ${favs.map((c) => `
                <div class="list-item row-between">
                  <div class="stack-sm">
                    <a href="/campaigns/${escapeHtml(c.id)}" data-link data-close-on-nav style="font-weight: 500; color: inherit; text-decoration: none;">
                      ${escapeHtml(c.name)}
                    </a>
                    <span class="text-muted text-sm">Goal: ${escapeHtml(formatCurrency(c.goal))}</span>
                  </div>
                  <button
                    type="button"
                    class="btn btn-danger btn-sm"
                    data-remove-user-fav="${escapeHtml(c.id)}"
                  >Remove</button>
                </div>
              `).join('')}
            </div>
          `;

        bodyEl.innerHTML = `
          <div class="stack">
            <div class="stack-sm">
              <label class="form-label">Add Favourite Campaign</label>
              ${addSectionHtml}
            </div>
            <div class="stack-sm">
              <label class="form-label">Saved Favourites (${favs.length})</label>
              ${listHtml}
            </div>
            <div class="modal-footer">
              <button type="button" class="btn btn-secondary" data-close-fav-modal>Close</button>
            </div>
          </div>
        `;

        const closeBtn = bodyEl.querySelector('[data-close-fav-modal]');
        if (closeBtn) closeBtn.addEventListener('click', closeModal);

        bodyEl.querySelectorAll('[data-close-on-nav]').forEach((link) => {
          link.addEventListener('click', closeModal);
        });

        const addBtn = bodyEl.querySelector('[data-add-fav-btn]');
        const selectEl = bodyEl.querySelector('[data-add-fav-select]');
        if (addBtn && selectEl) {
          addBtn.addEventListener('click', async () => {
            const fundraisingId = selectEl.value;
            if (!fundraisingId) return;
            addBtn.disabled = true;
            try {
              await api.customers.addFavourite(user.id, fundraisingId);
              if (user.id === getState().user?.id) {
                syncFavouriteLocal(fundraisingId, true);
              }
              showToast('Favourite added', 'success');
              await loadAndRender();
              if (onChanged) await onChanged();
            } catch (err) {
              addBtn.disabled = false;
              showToast(err?.message || 'Failed to add favourite', 'error');
            }
          });
        }

        bodyEl.querySelectorAll('[data-remove-user-fav]').forEach((btn) => {
          btn.addEventListener('click', async () => {
            const fundraisingId = btn.dataset.removeUserFav;
            btn.disabled = true;
            try {
              await api.customers.removeFavourite(user.id, fundraisingId);
              if (user.id === getState().user?.id) {
                syncFavouriteLocal(fundraisingId, false);
              }
              showToast('Favourite removed', 'info');
              await loadAndRender();
              if (onChanged) await onChanged();
            } catch (err) {
              btn.disabled = false;
              showToast(err?.message || 'Failed to remove favourite', 'error');
            }
          });
        });
      }

      loadAndRender();
    },
  });
}
