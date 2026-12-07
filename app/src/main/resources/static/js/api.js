import { clearAuth, getState } from './state.js';

export class ApiError extends Error {
  constructor(status, detail, fieldErrors = {}, raw = null) {
    super(detail || 'Request failed');
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail || 'Request failed';
    this.fieldErrors = fieldErrors || {};
    this.raw = raw;
  }
}

export async function request(path, { method = 'GET', body, query, auth = true } = {}) {
  let url = path;
  if (query && typeof query === 'object') {
    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== null && value !== '') {
        params.append(key, String(value));
      }
    }
    const qs = params.toString();
    if (qs) {
      url += (url.includes('?') ? '&' : '?') + qs;
    }
  }

  const headers = {
    Accept: 'application/json',
  };

  const { token } = getState();
  if (auth && token) {
    headers.Authorization = `Bearer ${token}`;
  }

  let serializedBody;
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    serializedBody = JSON.stringify(body);
  }

  const res = await fetch(url, {
    method,
    headers,
    body: serializedBody,
  });

  if (res.status === 204) {
    return null;
  }

  const contentType = res.headers.get('content-type') || '';
  let data = null;
  if (contentType.includes('json')) {
    const text = await res.text();
    if (text) {
      try {
        data = JSON.parse(text);
      } catch {
        data = null;
      }
    }
  }

  if (!res.ok) {
    // why: Auto-logout on expired/invalid JWTs, but exclude /api/auth/login so wrong-password attempts show a form error instead of clearing state.
    if (res.status === 401 && auth && token && path !== '/api/auth/login') {
      clearAuth();
    }
    const detail = data?.detail || data?.title || res.statusText || 'Request failed';
    const fieldErrors = data?.errors && typeof data.errors === 'object' ? data.errors : {};
    throw new ApiError(res.status, detail, fieldErrors, data);
  }

  return data;
}

const enc = (id) => encodeURIComponent(id);

export const api = {
  auth: {
    register(dto) {
      return request('/api/auth/register', { method: 'POST', body: dto, auth: false });
    },
    login(dto) {
      return request('/api/auth/login', { method: 'POST', body: dto, auth: false });
    },
    me() {
      return request('/api/auth/me');
    },
  },
  fundraisings: {
    list() {
      return request('/api/fundraisings');
    },
    get(id) {
      return request(`/api/fundraisings/${enc(id)}`);
    },
    create(dto) {
      return request('/api/fundraisings', { method: 'POST', body: dto });
    },
    update(id, dto) {
      return request(`/api/fundraisings/${enc(id)}`, { method: 'PUT', body: dto });
    },
    patch(id, dto) {
      return request(`/api/fundraisings/${enc(id)}`, { method: 'PATCH', body: dto });
    },
    remove(id) {
      return request(`/api/fundraisings/${enc(id)}`, { method: 'DELETE' });
    },
    topDonors(id, limit = 5) {
      return request(`/api/fundraisings/${enc(id)}/top-donors`, { query: { limit } });
    },
    favouredBy(id) {
      return request(`/api/fundraisings/${enc(id)}/favoured`);
    },
  },
  donations: {
    list({ customerId, fundraisingId } = {}) {
      return request('/api/donations', { query: { customerId, fundraisingId } });
    },
    get(id) {
      return request(`/api/donations/${enc(id)}`);
    },
    create(dto) {
      return request('/api/donations', { method: 'POST', body: dto });
    },
    update(id, dto) {
      return request(`/api/donations/${enc(id)}`, { method: 'PUT', body: dto });
    },
    patch(id, dto) {
      return request(`/api/donations/${enc(id)}`, { method: 'PATCH', body: dto });
    },
    remove(id) {
      return request(`/api/donations/${enc(id)}`, { method: 'DELETE' });
    },
  },
  customers: {
    list() {
      return request('/api/customers');
    },
    get(id) {
      return request(`/api/customers/${enc(id)}`);
    },
    search({ username, email } = {}) {
      return request('/api/customers/search', { query: { username, email } });
    },
    create(dto) {
      return request('/api/customers', { method: 'POST', body: dto });
    },
    update(id, dto) {
      return request(`/api/customers/${enc(id)}`, { method: 'PUT', body: dto });
    },
    patch(id, dto) {
      return request(`/api/customers/${enc(id)}`, { method: 'PATCH', body: dto });
    },
    remove(id) {
      return request(`/api/customers/${enc(id)}`, { method: 'DELETE' });
    },
    getFavourites(id) {
      return request(`/api/customers/${enc(id)}/favourites`);
    },
    addFavourite(id, fundraisingId) {
      return request(`/api/customers/${enc(id)}/favourites/${enc(fundraisingId)}`, {
        method: 'POST',
      });
    },
    removeFavourite(id, fundraisingId) {
      return request(`/api/customers/${enc(id)}/favourites/${enc(fundraisingId)}`, {
        method: 'DELETE',
      });
    },
  },
};
