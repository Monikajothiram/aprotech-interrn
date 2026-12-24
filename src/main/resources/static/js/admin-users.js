(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, confirmAction } = window.SmartVault;

    async function load() {
        const q = document.getElementById('admUserSearch').value.trim();
        const active = document.getElementById('admUserStatus').value;
        const params = new URLSearchParams({ size: 50 });
        if (q) params.set('query', q);
        if (active) params.set('active', active);

        const tbody = document.getElementById('admUsersBody');
        try {
            const res = await apiFetch('/api/admin/users?' + params.toString());
            const users = res.content || [];
            if (!users.length) {
                tbody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-muted">No users found.</td></tr>';
                return;
            }
            tbody.innerHTML = users.map(u => {
                const quotaMb = Math.round(u.quotaBytes / (1024 * 1024));
                return '<tr>' +
                    '<td><div class="fw-medium">' + escapeHtml(u.fullName) + '</div><div class="small text-muted">' + escapeHtml(u.email) + '</div></td>' +
                    '<td>' + u.roles.map(r => '<span class="sv-pill ' + (r === 'ROLE_ADMIN' ? 'primary' : 'neutral') + ' me-1">' + escapeHtml(r.replace('ROLE_', '')) + '</span>').join('') + '</td>' +
                    '<td><span class="sv-pill ' + (u.active ? 'success' : 'danger') + '">' + (u.active ? 'Active' : 'Disabled') + '</span></td>' +
                    '<td class="small">' + escapeHtml(u.formattedUsed) + ' / ' + escapeHtml(u.formattedQuota) +
                    '<div class="progress mt-1" style="height:4px;width:120px"><div class="progress-bar bg-primary" style="width:' + Math.min(100, u.usagePercentage) + '%"></div></div></td>' +
                    '<td class="small text-muted">' + escapeHtml(formatDate(u.createdAt)) + '</td>' +
                    '<td class="text-end text-nowrap">' +
                    '<button class="btn btn-sm btn-outline-primary me-1 js-edit-quota" data-uuid="' + escapeHtml(u.userUuid) + '" data-email="' + escapeHtml(u.email) + '" data-mb="' + quotaMb + '">Quota</button>' +
                    '<button class="btn btn-sm ' + (u.active ? 'btn-outline-danger' : 'btn-outline-success') + ' js-toggle-status" data-uuid="' + escapeHtml(u.userUuid) + '" data-email="' + escapeHtml(u.email) + '" data-next="' + (!u.active) + '">' + (u.active ? 'Deactivate' : 'Activate') + '</button>' +
                    '</td></tr>';
            }).join('');

            tbody.querySelectorAll('.js-edit-quota').forEach(btn => {
                btn.addEventListener('click', () => {
                    document.getElementById('admQuotaUserUuid').value = btn.dataset.uuid;
                    document.getElementById('admQuotaUserLabel').textContent = 'Account: ' + btn.dataset.email;
                    document.getElementById('admQuotaMb').value = btn.dataset.mb;
                    bootstrap.Modal.getOrCreateInstance(document.getElementById('admQuotaModal')).show();
                });
            });
            tbody.querySelectorAll('.js-toggle-status').forEach(btn => {
                btn.addEventListener('click', async () => {
                    const nextActive = btn.dataset.next === 'true';
                    const ok = await confirmAction({
                        title: nextActive ? 'Activate Account' : 'Deactivate Account',
                        message: (nextActive ? 'Reactivate ' : 'Deactivate ') + btn.dataset.email + '?',
                        confirmText: nextActive ? 'Activate' : 'Deactivate',
                        confirmClass: nextActive ? 'btn-success' : 'btn-danger'
                    });
                    if (!ok) return;
                    try {
                        await apiFetch('/api/admin/users/' + encodeURIComponent(btn.dataset.uuid) + '/status', {
                            method: 'PUT', body: JSON.stringify({ active: nextActive })
                        });
                        showToast('Account status updated.', 'success');
                        load();
                    } catch (err) { showToast(err.message, 'danger'); }
                });
            });
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        let t;
        document.getElementById('admUserSearch').addEventListener('input', () => { clearTimeout(t); t = setTimeout(load, 250); });
        document.getElementById('admUserStatus').addEventListener('change', load);
        document.getElementById('admQuotaForm').addEventListener('submit', async e => {
            e.preventDefault();
            const uuid = document.getElementById('admQuotaUserUuid').value;
            const mb = parseInt(document.getElementById('admQuotaMb').value, 10);
            try {
                await apiFetch('/api/admin/users/' + encodeURIComponent(uuid) + '/quota', {
                    method: 'PUT', body: JSON.stringify({ quotaBytes: mb * 1024 * 1024 })
                });
                showToast('Storage quota updated.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('admQuotaModal')).hide();
                load();
            } catch (err) { showToast(err.message, 'danger'); }
        });
    });
})();
