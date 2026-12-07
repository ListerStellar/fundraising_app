import { api } from '../api.js';
import { navigate, refreshRoute } from '../router.js';
import { getState, isAuthenticated, setAuth } from '../state.js';
import { applyFormErrors, openModal, showToast } from '../ui.js';

function renderAuthContent(mode) {
  const isRegister = mode === 'register';
  return `
    <div class="stack">
      <div class="tabs" role="tablist" aria-label="Authentication mode">
        <button type="button" class="tab-btn ${!isRegister ? 'active' : ''}" role="tab" aria-selected="${!isRegister}" data-auth-tab="login">Sign In</button>
        <button type="button" class="tab-btn ${isRegister ? 'active' : ''}" role="tab" aria-selected="${isRegister}" data-auth-tab="register">Create Account</button>
      </div>

      ${
        !isRegister
          ? `
        <form class="stack" data-auth-form="login" novalidate>
          <div class="form-error-banner" data-form-error></div>
          <div class="form-group">
            <label class="form-label" for="auth-login">Username or Email</label>
            <input id="auth-login" name="login" type="text" class="input" autocomplete="username" placeholder="jane_doe or jane@example.com" required>
          </div>
          <div class="form-group">
            <label class="form-label" for="auth-password">Password</label>
            <input id="auth-password" name="password" type="password" class="input" autocomplete="current-password" placeholder="Enter your password" required>
          </div>
          <button type="submit" class="btn btn-primary" data-submit-btn>Sign In</button>
        </form>
      `
          : `
        <form class="stack" data-auth-form="register" novalidate>
          <div class="form-error-banner" data-form-error></div>
          <div class="form-row">
            <div class="form-group">
              <label class="form-label" for="reg-username">Username</label>
              <input id="reg-username" name="username" type="text" class="input" autocomplete="username" placeholder="jane_doe" required>
            </div>
            <div class="form-group">
              <label class="form-label" for="reg-email">Email</label>
              <input id="reg-email" name="email" type="email" class="input" autocomplete="email" placeholder="jane@example.com" required>
            </div>
          </div>
          <div class="form-group">
            <label class="form-label" for="reg-password">Password</label>
            <input id="reg-password" name="password" type="password" class="input" autocomplete="new-password" placeholder="At least 6 characters" required>
            <span class="form-hint">Use at least 6 characters for your account password.</span>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label class="form-label" for="reg-first-name">First Name <span class="text-muted">(optional)</span></label>
              <input id="reg-first-name" name="firstName" type="text" class="input" autocomplete="given-name" placeholder="Jane">
            </div>
            <div class="form-group">
              <label class="form-label" for="reg-last-name">Last Name <span class="text-muted">(optional)</span></label>
              <input id="reg-last-name" name="lastName" type="text" class="input" autocomplete="family-name" placeholder="Doe">
            </div>
          </div>
          <div class="form-group">
            <label class="form-label" for="reg-phone">Phone Number <span class="text-muted">(optional)</span></label>
            <input id="reg-phone" name="phoneNumber" type="tel" class="input" autocomplete="tel" placeholder="+353871234567">
          </div>
          <button type="submit" class="btn btn-primary" data-submit-btn>Create Account</button>
        </form>
      `
      }
    </div>
  `;
}

function mountAuthWidget(hostEl, { initialMode = 'login', onSuccess, onModeChange } = {}) {
  let currentMode = initialMode === 'register' ? 'register' : 'login';

  const render = () => {
    hostEl.innerHTML = renderAuthContent(currentMode);

    hostEl.querySelectorAll('[data-auth-tab]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const nextMode = btn.dataset.authTab === 'register' ? 'register' : 'login';
        if (nextMode !== currentMode) {
          currentMode = nextMode;
          onModeChange?.(currentMode);
          render();
        }
      });
    });

    const form = hostEl.querySelector('form[data-auth-form]');
    if (!form) return;

    form.addEventListener('submit', async (event) => {
      event.preventDefault();
      const submitBtn = form.querySelector('[data-submit-btn]');
      const formData = new FormData(form);
      const isRegister = form.dataset.authForm === 'register';

      if (submitBtn) {
        submitBtn.disabled = true;
        submitBtn.textContent = isRegister ? 'Creating account...' : 'Signing in...';
      }

      try {
        let res;
        if (isRegister) {
          const payload = {
            username: String(formData.get('username') || '').trim(),
            email: String(formData.get('email') || '').trim(),
            password: String(formData.get('password') || ''),
          };

          const firstName = String(formData.get('firstName') || '').trim();
          const lastName = String(formData.get('lastName') || '').trim();
          const phoneNumber = String(formData.get('phoneNumber') || '').trim();

          if (firstName) payload.firstName = firstName;
          if (lastName) payload.lastName = lastName;
          if (phoneNumber) payload.phoneNumber = phoneNumber;

          res = await api.auth.register(payload);
        } else {
          const payload = {
            login: String(formData.get('login') || '').trim(),
            password: String(formData.get('password') || ''),
          };
          res = await api.auth.login(payload);
        }

        setAuth(res.accessToken, res.customer);
        showToast(
          isRegister
            ? `Account created! Welcome, @${res.customer.username}.`
            : `Welcome back, @${res.customer.username}!`,
          'success',
        );
        onSuccess?.(res.customer);
      } catch (err) {
        applyFormErrors(form, err);
      } finally {
        if (submitBtn) {
          submitBtn.disabled = false;
          submitBtn.textContent = isRegister ? 'Create Account' : 'Sign In';
        }
      }
    });

    const firstInput = form.querySelector('input');
    firstInput?.focus();
  };

  render();
}

export function openAuthModal({ mode = 'login', onSuccess } = {}) {
  const initialMode = mode === 'register' ? 'register' : 'login';
  const titleFor = (m) => (m === 'register' ? 'Create Account' : 'Sign In');

  openModal({
    title: titleFor(initialMode),
    content: '<div data-auth-host></div>',
    size: 'sm',
    onMount(modalEl, close) {
      const host = modalEl.querySelector('[data-auth-host]');
      const titleEl = modalEl.querySelector('.modal-title');
      mountAuthWidget(host, {
        initialMode,
        onModeChange(nextMode) {
          if (titleEl) titleEl.textContent = titleFor(nextMode);
        },
        onSuccess(customer) {
          close();
          if (typeof onSuccess === 'function') {
            onSuccess(customer);
          } else {
            refreshRoute();
          }
        },
      });
    },
  });
}

export function requireAuth(callback) {
  if (isAuthenticated()) {
    callback(getState().user);
    return;
  }
  openAuthModal({
    mode: 'login',
    onSuccess: callback,
  });
}

export function renderAuthRoute(container, mode = 'login') {
  if (isAuthenticated()) {
    navigate('/campaigns', { replace: true });
    return;
  }

  const initialMode = mode === 'register' ? 'register' : 'login';
  container.innerHTML = `
    <section class="auth-page">
      <div class="card">
        <div class="card-header">
          <div>
            <h1 class="page-title" style="font-size:20px;" data-auth-heading>${initialMode === 'register' ? 'Create your account' : 'Sign in to your account'}</h1>
            <p class="page-subtitle" style="margin-top:4px;">Support campaigns, track your donations, and save favourites.</p>
          </div>
        </div>
        <div class="card-body" data-auth-host></div>
      </div>
    </section>
  `;

  const host = container.querySelector('[data-auth-host]');
  const heading = container.querySelector('[data-auth-heading]');
  mountAuthWidget(host, {
    initialMode,
    onModeChange(nextMode) {
      if (heading) {
        heading.textContent = nextMode === 'register' ? 'Create your account' : 'Sign in to your account';
      }
      const target = nextMode === 'register' ? '/register' : '/login';
      if (window.location.pathname !== target) {
        window.history.replaceState({}, '', target);
      }
    },
    onSuccess() {
      navigate('/campaigns', { replace: true });
    },
  });
}
