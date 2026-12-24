(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, confirmAction, refreshIcons, openPreviewModal } = window.SmartVault;

    const mode = document.body.dataset.shareMode || 'with-me';

    async function loadShares() {
        const tbody = document.getElementById('sharesTableBody');
        const url = mode === 'by-me' ? '/api/shares/by-me' : '/api/shares/with-me';
        try {
            const items = await apiFetch(url);
            if (!items.length) {
                tbody.innerHTML = '<tr><td colspan="5" class="text-center py-5 text-muted">No shared documents found.</td></tr>';
                return;
            }
            tbody.innerHTML = items.map(p => {
                const ext = escapeHtml(p.fileExtension);
                if (mode === 'with-me') {
                    const canDownload = p.permissionType === 'DOWNLOAD';
                    return '<tr>' +
                        '<td><div class="d-flex align-items-center gap-2"><span class="sv-file-icon ' + ext + '">' + ext + '</span>' +
                        '<div><div class="fw-medium">' + escapeHtml(p.documentTitle) + '</div><div class="small text-muted">' + escapeHtml(p.formattedSize) + '</div></div></div></td>' +
                        '<td class="small">' + escapeHtml(p.sharedByName) + '<div class="text-muted">' + escapeHtml(p.sharedByEmail) + '</div></td>' +
                        '<td><span class="sv-pill ' + (canDownload ? 'success' : 'warning') + '">' + (canDownload ? 'View & Download' : 'View Only') + '</span></td>' +
                        '<td class="small text-muted">' + (p.expiresAt ? escapeHtml(formatDate(p.expiresAt)) : 'No expiry') + '</td>' +
                        '<td class="text-end text-nowrap">' +
                        '<button class="btn btn-sm btn-outline-secondary me-1 js-preview-shared" data-uuid="' + escapeHtml(p.documentUuid) + '" data-title="' + escapeHtml(p.documentTitle) + '" data-ext="' + ext + '" data-dl="' + canDownload + '"><i data-lucide="eye" style="width:14px;height:14px"></i> Preview</button>' +
                        (canDownload ? '<a class="btn btn-sm btn-primary" href="/api/documents/' + encodeURIComponent(p.documentUuid) + '/download"><i data-lucide="download" style="width:14px;height:14px"></i></a>' : '') +
                        '</td></tr>';
                } else {
                    const statusBadge = p.revoked ? '<span class="sv-pill danger">Revoked</span>'
                        : p.expired ? '<span class="sv-pill warning">Expired</span>'
                        : '<span class="sv-pill success">Active</span>';
                    return '<tr>' +
                        '<td><div class="d-flex align-items-center gap-2"><span class="sv-file-icon ' + ext + '">' + ext + '</span>' +
                        '<div class="fw-medium">' + escapeHtml(p.documentTitle) + '</div></div></td>' +
                        '<td class="small">' + escapeHtml(p.sharedWithName) + '<div class="text-muted">' + escapeHtml(p.sharedWithEmail) + '</div></td>' +
                        '<td><select class="form-select form-select-sm d-inline-block w-auto js-perm-select" data-puuid="' + escapeHtml(p.permissionUuid) + '" ' + (p.revoked ? 'disabled' : '') + '>' +
                        '<option value="VIEW" ' + (p.permissionType === 'VIEW' ? 'selected' : '') + '>View Only</option>' +
                        '<option value="DOWNLOAD" ' + (p.permissionType === 'DOWNLOAD' ? 'selected' : '') + '>Download</option>' +
                        '</select></td>' +
                        '<td class="small">' + statusBadge + '<div class="text-muted mt-1">' + (p.expiresAt ? 'Expires ' + escapeHtml(formatDate(p.expiresAt)) : 'No expiry') + '</div></td>' +
                        '<td class="text-end">' +
                        (!p.revoked ? '<button class="btn btn-sm btn-outline-danger js-revoke" data-puuid="' + escapeHtml(p.permissionUuid) + '">Revoke</button>' : '<span class="small text-muted">—</span>') +
                        '</td></tr>';
                }
            }).join('');

            tbody.querySelectorAll('.js-preview-shared').forEach(btn => {
                btn.addEventListener('click', () => openPreviewModal(btn.dataset.uuid, btn.dataset.title, btn.dataset.ext, btn.dataset.dl === 'true'));
            });
            tbody.querySelectorAll('.js-perm-select').forEach(sel => {
                sel.addEventListener('change', async () => {
                    try {
                        await apiFetch('/api/shares/' + encodeURIComponent(sel.dataset.puuid), {
                            method: 'PUT', body: JSON.stringify({ permissionType: sel.value, expiresAt: null })
                        });
                        showToast('Permission updated.', 'success');
                    } catch (err) { showToast(err.message, 'danger'); loadShares(); }
                });
            });
            tbody.querySelectorAll('.js-revoke').forEach(btn => {
                btn.addEventListener('click', async () => {
                    const ok = await confirmAction({
                        title: 'Revoke Access',
                        message: 'Immediately revoke this user\'s access to the document?',
                        confirmText: 'Revoke Access', confirmClass: 'btn-danger'
                    });
                    if (!ok) return;
                    try {
                        await apiFetch('/api/shares/' + encodeURIComponent(btn.dataset.puuid), { method: 'DELETE' });
                        showToast('Access revoked.', 'success');
                        loadShares();
                    } catch (err) { showToast(err.message, 'danger'); }
                });
            });
            refreshIcons();
        } catch (err) {
            tbody.innerHTML = '<tr><td colspan="5" class="text-center py-4 text-danger">' + escapeHtml(err.message) + '</td></tr>';
        }
    }

    document.addEventListener('DOMContentLoaded', loadShares);
})();
