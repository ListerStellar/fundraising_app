const currencyFormatter = new Intl.NumberFormat('en-IE', {
  style: 'currency',
  currency: 'EUR',
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

const dateFormatter = new Intl.DateTimeFormat('en-IE', {
  year: 'numeric',
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

export function escapeHtml(val) {
  if (val === null || val === undefined) return '';
  return String(val)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

export function formatCurrency(val) {
  const num = Number(val);
  return currencyFormatter.format(Number.isFinite(num) ? num : 0);
}

export function formatDate(iso) {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return String(iso);
  return dateFormatter.format(date);
}

export function calcProgress(raised, goal) {
  const raisedNum = Number.isFinite(Number(raised)) ? Number(raised) : 0;
  const goalNum = Number.isFinite(Number(goal)) ? Number(goal) : 0;
  const percent = goalNum > 0 ? Math.round((raisedNum / goalNum) * 100) : 0;
  const clampedPercent = Math.max(0, Math.min(100, percent));
  return { raisedNum, goalNum, percent, clampedPercent };
}

// why: Client-side aggregation keeps FundraisingResponseDto decoupled from donation totals and avoids extra per-campaign API calls.
export function aggregateDonationsByCampaign(donations) {
  const map = new Map();
  for (const donation of donations || []) {
    if (!donation || donation.fundraisingId === undefined || donation.fundraisingId === null) {
      continue;
    }
    const key = donation.fundraisingId;
    const prev = map.get(key) || { total: 0, count: 0 };
    const amount = Number(donation.amount);
    prev.total += Number.isFinite(amount) ? amount : 0;
    prev.count += 1;
    map.set(key, prev);
  }
  return map;
}

export function showToast(message, type = 'info') {
  const root = document.getElementById('toast-root');
  if (!root) return;

  const validType = ['success', 'error', 'info'].includes(type) ? type : 'info';
  const toast = document.createElement('div');
  toast.className = `toast toast-${validType}`;
  toast.setAttribute('role', validType === 'error' ? 'alert' : 'status');
  toast.innerHTML = `
    <span>${escapeHtml(message)}</span>
    <button type="button" class="btn btn-ghost btn-sm" aria-label="Dismiss notification" style="padding:2px 6px;">&times;</button>
  `;

  let removed = false;
  const remove = () => {
    if (removed) return;
    removed = true;
    toast.remove();
  };

  toast.querySelector('button')?.addEventListener('click', remove);
  root.appendChild(toast);
  window.setTimeout(remove, 4200);
}

let activeModalClose = null;

export function closeModal() {
  if (typeof activeModalClose === 'function') {
    activeModalClose();
  }
}

export function openModal({ title = '', content = '', size = 'md', onMount } = {}) {
  closeModal();

  const root = document.getElementById('modal-root');
  if (!root) {
    return { el: null, close: () => {} };
  }

  const sizeClass = ['sm', 'md', 'lg'].includes(size) ? `modal-${size}` : 'modal-md';
  const backdrop = document.createElement('div');
  backdrop.className = 'modal-backdrop';
  backdrop.setAttribute('role', 'dialog');
  backdrop.setAttribute('aria-modal', 'true');

  backdrop.innerHTML = `
    <div class="modal ${sizeClass}">
      <div class="modal-header">
        <h2 class="modal-title">${escapeHtml(title)}</h2>
        <button type="button" class="btn btn-ghost btn-icon" data-modal-close aria-label="Close modal">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <line x1="18" y1="6" x2="6" y2="18"></line>
            <line x1="6" y1="6" x2="18" y2="18"></line>
          </svg>
        </button>
      </div>
      <div class="modal-body"></div>
    </div>
  `;

  const modalEl = backdrop.querySelector('.modal');
  const bodyEl = backdrop.querySelector('.modal-body');
  if (typeof content === 'string') {
    bodyEl.innerHTML = content;
  } else if (content instanceof Node) {
    bodyEl.appendChild(content);
  }

  let closed = false;
  const closeListeners = [];

  const handleKeyDown = (e) => {
    if (e.key === 'Escape') {
      close();
    }
  };

  const close = () => {
    if (closed) return;
    closed = true;
    document.removeEventListener('keydown', handleKeyDown);
    backdrop.remove();
    if (activeModalClose === close) {
      activeModalClose = null;
    }
    for (const fn of closeListeners) {
      try {
        fn();
      } catch {
        // ignore listener errors
      }
    }
  };

  activeModalClose = close;

  backdrop.addEventListener('click', (e) => {
    if (e.target === backdrop) {
      close();
    }
  });
  backdrop.querySelector('[data-modal-close]')?.addEventListener('click', close);
  document.addEventListener('keydown', handleKeyDown);

  root.appendChild(backdrop);

  if (typeof onMount === 'function') {
    onMount(modalEl, close);
  }

  return {
    el: modalEl,
    close,
    _onClose: (fn) => closeListeners.push(fn),
  };
}

export function confirmDialog({ title = 'Confirm Action', message = '', confirmText = 'Confirm', danger = false } = {}) {
  return new Promise((resolve) => {
    let settled = false;
    const finish = (value) => {
      if (settled) return;
      settled = true;
      resolve(value);
    };

    const btnClass = danger ? 'btn-danger' : 'btn-primary';
    const content = `
      <div class="stack">
        <p class="text-muted">${escapeHtml(message)}</p>
        <div class="row-gap" style="justify-content:flex-end; margin-top:8px;">
          <button type="button" class="btn btn-secondary" data-confirm-cancel>Cancel</button>
          <button type="button" class="btn ${btnClass}" data-confirm-ok>${escapeHtml(confirmText)}</button>
        </div>
      </div>
    `;

    const handle = openModal({
      title,
      content,
      size: 'sm',
      onMount(el, close) {
        el.querySelector('[data-confirm-cancel]')?.addEventListener('click', () => {
          finish(false);
          close();
        });
        el.querySelector('[data-confirm-ok]')?.addEventListener('click', () => {
          finish(true);
          close();
        });
      },
    });

    handle._onClose?.(() => finish(false));
  });
}

export function applyFormErrors(formEl, err) {
  const message = err?.detail || err?.message || 'Request failed';
  const fieldErrors = err?.fieldErrors && typeof err.fieldErrors === 'object' ? err.fieldErrors : {};

  if (!formEl) {
    showToast(message, 'error');
    return;
  }

  formEl.querySelectorAll('.input-invalid').forEach((el) => el.classList.remove('input-invalid'));
  formEl.querySelectorAll('.field-error[data-generated-error]').forEach((el) => el.remove());

  const banner = formEl.querySelector('[data-form-error]');
  if (banner) {
    banner.textContent = '';
  }

  let matchedAnyField = false;
  for (const [field, fieldMsg] of Object.entries(fieldErrors)) {
    const escapedName = typeof CSS !== 'undefined' && CSS.escape ? CSS.escape(field) : field;
    const input = formEl.querySelector(`[name="${escapedName}"]`);
    const text = Array.isArray(fieldMsg) ? fieldMsg.join(', ') : String(fieldMsg);
    if (input) {
      matchedAnyField = true;
      input.classList.add('input-invalid');
      const errorEl = document.createElement('div');
      errorEl.className = 'field-error';
      errorEl.dataset.generatedError = 'true';
      errorEl.textContent = text;
      const group = input.closest('.form-group');
      if (group) {
        group.appendChild(errorEl);
      } else {
        input.insertAdjacentElement('afterend', errorEl);
      }
    }
  }

  if (banner) {
    if (!matchedAnyField || err?.detail) {
      banner.textContent = message;
    }
  } else if (!matchedAnyField) {
    showToast(message, 'error');
  }
}

export function renderLoading(label = 'Loading...') {
  return `
    <div class="loading-state" role="status" aria-live="polite">
      <div class="spinner" aria-hidden="true"></div>
      <span>${escapeHtml(label)}</span>
    </div>
  `;
}

export function renderEmpty({ title = 'Nothing here yet', description = '', actionHtml = '' } = {}) {
  return `
    <div class="empty-state">
      <h3>${escapeHtml(title)}</h3>
      ${description ? `<p>${escapeHtml(description)}</p>` : ''}
      ${actionHtml ? `<div style="margin-top:6px;">${actionHtml}</div>` : ''}
    </div>
  `;
}
