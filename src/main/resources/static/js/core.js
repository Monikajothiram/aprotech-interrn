/* ============================================================================
   SmartVault Core Frontend Utilities
   Handles CSRF-safe API calls, toasts, modals, theme toggle, notifications,
   file uploads with progress, and safe previews.
   ============================================================================ */

(function () {
    "use strict";

    function getCsrf() {
        const tokenMeta = document.querySelector('meta[name="_csrf"]');
        const headerMeta = document.querySelector('meta[name="_csrf_header"]');
        return {
            token: tokenMeta ? tokenMeta.getAttribute('content') : '',
            header: headerMeta ? headerMeta.getAttribute('content') : 'X-CSRF-TOKEN'
        };
    }

    async function apiFetch(url, options = {}) {
        const csrf = getCsrf();
        const headers = new Headers(options.headers || {});
        if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
            headers.set('Content-Type', 'application/json');
        }
        if (options.method && !['GET', 'HEAD', 'OPTIONS'].includes(options.method.toUpperCase()) && csrf.token) {
            headers.set(csrf.header, csrf.token);
        }
        const response = await fetch(url, { ...options, headers, credentials: 'same-origin' });
        if (response.status === 401) {
            window.location.href = '/login?expired=true';
            throw new Error('Authentication required.');
        }
        if (!response.ok) {
            let message = 'Request failed (' + response.status + ')';
            try {
                const err = await response.json();
                if (err && err.message) {
                    message = err.message;
                }
                if (err && err.fieldErrors) {
                    const first = Object.values(err.fieldErrors)[0];
                    if (first) message = first;
                }
            } catch (_) {
                // fallback to default message
            }
            throw new Error(message);
        }
        const contentType = response.headers.get('content-type') || '';
        if (contentType.includes('application/json')) {
            return await response.json();
        }
        return response;
    }

    function escapeHtml(value) {
        if (value === null || value === undefined) return '';
        return String(value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function formatDate(iso) {
        if (!iso) return '—';
        try {
            const d = new Date(iso);
            return d.toLocaleString(undefined, {
                year: 'numeric', month: 'short', day: '2-digit',
                hour: '2-digit', minute: '2-digit'
            });
        } catch (_) {
            return iso;
        }
    }

    function formatBytes(bytes) {
        if (!bytes || bytes <= 0) return '0 B';
        const units = ['B', 'KB', 'MB', 'GB', 'TB'];
        const i = Math.min(units.length - 1, Math.floor(Math.log(bytes) / Math.log(1024)));
        return (bytes / Math.pow(1024, i)).toFixed(i === 0 ? 0 : 2) + ' ' + units[i];
    }

    function showToast(message, type = 'success') {
        let container = document.getElementById('svToastContainer');
        if (!container) {
            container = document.createElement('div');
            container.id = 'svToastContainer';
            container.className = 'sv-toast-container';
            document.body.appendChild(container);
        }
        const bgClass = type === 'danger' ? 'text-bg-danger'
            : type === 'warning' ? 'text-bg-warning'
            : type === 'info' ? 'text-bg-primary'
            : 'text-bg-success';

        const toastEl = document.createElement('div');
        toastEl.className = 'toast align-items-center border-0 shadow ' + bgClass;
        toastEl.setAttribute('role', 'alert');
        toastEl.setAttribute('aria-live', 'assertive');
        toastEl.setAttribute('aria-atomic', 'true');
        toastEl.innerHTML =
            '<div class="d-flex">' +
            '<div class="toast-body fw-medium">' + escapeHtml(message) + '</div>' +
            '<button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast" aria-label="Close"></button>' +
            '</div>';
        container.appendChild(toastEl);
        const toast = new bootstrap.Toast(toastEl, { delay: 4200 });
        toast.show();
        toastEl.addEventListener('hidden.bs.toast', () => toastEl.remove());
    }

    let confirmResolver = null;
    function confirmAction({ title = 'Confirm Action', message = 'Are you sure?', confirmText = 'Confirm', confirmClass = 'btn-danger' }) {
        const modalEl = document.getElementById('svConfirmModal');
        if (!modalEl) {
            return Promise.resolve(window.confirm(message));
        }
        document.getElementById('svConfirmTitle').textContent = title;
        document.getElementById('svConfirmMessage').textContent = message;
        const okBtn = document.getElementById('svConfirmOkBtn');
        okBtn.textContent = confirmText;
        okBtn.className = 'btn ' + confirmClass;

        const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
        modal.show();
        return new Promise((resolve) => {
            confirmResolver = resolve;
            const onOk = () => {
                cleanup();
                modal.hide();
                resolve(true);
            };
            const onHide = () => {
                cleanup();
                resolve(false);
            };
            function cleanup() {
                okBtn.removeEventListener('click', onOk);
                modalEl.removeEventListener('hidden.bs.modal', onHide);
                confirmResolver = null;
            }
            okBtn.addEventListener('click', onOk, { once: true });
            modalEl.addEventListener('hidden.bs.modal', onHide, { once: true });
        });
    }

    function refreshIcons() {
        if (window.lucide && typeof window.lucide.createIcons === 'function') {
            window.lucide.createIcons();
        }
    }

    function uploadFileWithProgress(url, formData, onProgress) {
        return new Promise((resolve, reject) => {
            const xhr = new XMLHttpRequest();
            const csrf = getCsrf();
            xhr.open('POST', url, true);
            if (csrf.token) {
                xhr.setRequestHeader(csrf.header, csrf.token);
            }
            xhr.upload.addEventListener('progress', (e) => {
                if (e.lengthComputable && typeof onProgress === 'function') {
                    onProgress(Math.round((e.loaded / e.total) * 100));
                }
            });
            xhr.addEventListener('load', () => {
                if (xhr.status >= 200 && xhr.status < 300) {
                    try {
                        resolve(JSON.parse(xhr.responseText));
                    } catch (_) {
                        resolve({});
                    }
                } else {
                    let msg = 'Upload failed (' + xhr.status + ')';
                    try {
                        const err = JSON.parse(xhr.responseText);
                        if (err && err.message) msg = err.message;
                    } catch (_) {}
                    reject(new Error(msg));
                }
            });
            xhr.addEventListener('error', () => reject(new Error('Network error during upload.')));
            xhr.send(formData);
        });
    }

    function openPreviewModal(docUuid, title, ext, canDownload) {
        const modalEl = document.getElementById('svPreviewModal');
        if (!modalEl) return;
        const modal = bootstrap.Modal.getOrCreateInstance(modalEl);
        const body = document.getElementById('svPreviewBody');
        const titleEl = document.getElementById('svPreviewTitle');
        const dlBtn = document.getElementById('svPreviewDownloadBtn');
        const disclaimer = document.getElementById('svPreviewViewOnlyNote');

        titleEl.textContent = title || 'Document Preview';
        body.innerHTML = '<div class="text-center py-5"><div class="spinner-border text-primary" role="status"></div><div class="text-muted mt-2">Decrypting and verifying integrity...</div></div>';

        if (canDownload) {
            dlBtn.classList.remove('d-none');
            dlBtn.href = '/api/documents/' + encodeURIComponent(docUuid) + '/download';
            if (disclaimer) disclaimer.classList.add('d-none');
        } else {
            dlBtn.classList.add('d-none');
            dlBtn.removeAttribute('href');
            if (disclaimer) disclaimer.classList.remove('d-none');
        }

        modal.show();
        const lowerExt = (ext || '').toLowerCase();
        const previewUrl = '/api/documents/' + encodeURIComponent(docUuid) + '/preview';

        if (!['pdf', 'png', 'jpg', 'jpeg', 'txt', 'csv'].includes(lowerExt)) {
            body.innerHTML = '<div class="sv-empty-state"><div class="sv-empty-icon"><i data-lucide="file-question"></i></div>'
                + '<h6>Inline preview is not available for .' + escapeHtml(lowerExt) + ' files</h6>'
                + '<p class="small mb-0">' + (canDownload ? 'Use the Download button above to open it safely on your device.' : 'Your view-only permission does not allow downloading this file format.') + '</p></div>';
            refreshIcons();
            return;
        }

        if (lowerExt === 'txt' || lowerExt === 'csv') {
            fetch(previewUrl, { credentials: 'same-origin' })
                .then(async (resp) => {
                    if (!resp.ok) {
                        const err = await resp.json().catch(() => ({}));
                        throw new Error(err.message || 'Unable to preview document.');
                    }
                    return resp.text();
                })
                .then((text) => {
                    const pre = document.createElement('pre');
                    pre.className = 'sv-preview-text';
                    pre.textContent = text;
                    body.innerHTML = '';
                    body.appendChild(pre);
                })
                .catch((err) => {
                    body.innerHTML = '<div class="alert alert-danger mb-0">' + escapeHtml(err.message) + '</div>';
                });
        } else if (['png', 'jpg', 'jpeg'].includes(lowerExt)) {
            body.innerHTML = '<div class="text-center"><img src="' + previewUrl + '" class="img-fluid rounded border" style="max-height:68vh" alt="Preview"/></div>';
        } else if (lowerExt === 'pdf') {
            body.innerHTML = '<iframe src="' + previewUrl + '" class="sv-preview-frame" title="PDF Preview"></iframe>';
        }
    }

    async function refreshNotificationBadge() {
        const badge = document.getElementById('svNotifBadge');
        if (!badge) return;
        try {
            const data = await apiFetch('/api/notifications/unread-count');
            const count = data.count || 0;
            badge.textContent = count > 99 ? '99+' : String(count);
            badge.classList.toggle('d-none', count <= 0);
        } catch (_) {
            // silent
        }
    }

    function initThemeToggle() {
        const btn = document.getElementById('svThemeToggle');
        if (!btn) return;
        const applyIcon = () => {
            const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
            btn.innerHTML = '<i data-lucide="' + (isDark ? 'sun' : 'moon') + '" style="width:17px;height:17px"></i>';
            btn.setAttribute('title', isDark ? 'Switch to light theme' : 'Switch to dark theme');
            refreshIcons();
        };
        applyIcon();
        btn.addEventListener('click', async () => {
            const current = document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
            const next = current === 'dark' ? 'light' : 'dark';
            document.documentElement.setAttribute('data-theme', next);
            applyIcon();
            try {
                await apiFetch('/api/users/me/theme', {
                    method: 'PUT',
                    body: JSON.stringify({ theme: next })
                });
                window.dispatchEvent(new CustomEvent('sv-theme-changed', { detail: { theme: next } }));
            } catch (_) {}
        });
    }

    function initSidebarMobile() {
        const toggle = document.getElementById('svSidebarToggle');
        const sidebar = document.getElementById('svSidebar');
        const backdrop = document.getElementById('svSidebarBackdrop');
        if (!toggle || !sidebar || !backdrop) return;
        const close = () => {
            sidebar.classList.remove('open');
            backdrop.classList.remove('open');
        };
        toggle.addEventListener('click', () => {
            sidebar.classList.toggle('open');
            backdrop.classList.toggle('open');
        });
        backdrop.addEventListener('click', close);
    }

    function initGlobalSearch() {
        const form = document.getElementById('svGlobalSearchForm');
        if (!form) return;
        form.addEventListener('submit', (e) => {
            e.preventDefault();
            const q = (document.getElementById('svGlobalSearchInput').value || '').trim();
            window.location.href = q ? '/documents?q=' + encodeURIComponent(q) : '/documents';
        });
    }

    function initNotificationDropdown() {
        const btn = document.getElementById('svNotifBtn');
        const menu = document.getElementById('svNotifDropdownList');
        if (!btn || !menu) return;
        btn.addEventListener('click', async () => {
            try {
                const res = await apiFetch('/api/notifications?size=5');
                const items = res.content || [];
                if (items.length === 0) {
                    menu.innerHTML = '<div class="p-3 text-center text-muted small">No notifications yet.</div>';
                } else {
                    menu.innerHTML = items.map((n) =>
                        '<div class="dropdown-item py-2 px-3 border-bottom ' + (n.read ? '' : 'bg-light') + '" style="white-space:normal">' +
                        '<div class="d-flex justify-content-between align-items-start gap-2">' +
                        '<strong class="small">' + escapeHtml(n.title) + '</strong>' +
                        (!n.read ? '<span class="badge bg-primary rounded-pill" style="font-size:9px">New</span>' : '') +
                        '</div>' +
                        '<div class="small text-muted">' + escapeHtml(n.message) + '</div>' +
                        '</div>'
                    ).join('');
                }
            } catch (_) {
                menu.innerHTML = '<div class="p-3 text-center text-danger small">Could not load notifications.</div>';
            }
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        refreshIcons();
        initThemeToggle();
        initSidebarMobile();
        initGlobalSearch();
        initNotificationDropdown();
    });

    window.SmartVault = {
        apiFetch,
        escapeHtml,
        formatDate,
        formatBytes,
        showToast,
        confirmAction,
        refreshIcons,
        uploadFileWithProgress,
        openPreviewModal,
        refreshNotificationBadge,
        getCsrf
    };
})();
