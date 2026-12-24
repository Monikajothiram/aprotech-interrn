(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast } = window.SmartVault;
    let page = 0;

    async function load() {
        const params = new URLSearchParams({ page, size: 25 });
        const q = document.getElementById('admAuditQuery').value.trim();
        const r = document.getElementById('admAuditResult').value;
        const from = document.getElementById('admAuditFrom').value;
        const to = document.getElementById('admAuditTo').value;
        if (q) params.set('query', q);
        if (r) params.set('result', r);
        if (from) params.set('fromDate', from);
        if (to) params.set('toDate', to);

        try {
            const res = await apiFetch('/api/admin/audit-logs?' + params.toString());
            const tbody = document.getElementById('admAuditBody');
            const items = res.content || [];
            if (!items.length) {
                tbody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-muted">No matching audit records.</td></tr>';
            } else {
                tbody.innerHTML = items.map(a =>
                    '<tr>' +
                    '<td class="small text-muted text-nowrap">' + escapeHtml(formatDate(a.createdAt)) + '</td>' +
                    '<td class="small">' + escapeHtml(a.userEmail || 'system') + '</td>' +
                    '<td><span class="sv-pill neutral">' + escapeHtml(a.action.replace(/_/g, ' ')) + '</span></td>' +
                    '<td><span class="sv-pill ' + (a.result === 'SUCCESS' ? 'success' : 'danger') + '">' + escapeHtml(a.result) + '</span></td>' +
                    '<td class="small">' + escapeHtml(a.description) + '</td>' +
                    '<td class="small text-muted">' + escapeHtml(a.ipAddress || '—') + '</td></tr>'
                ).join('');
            }
            document.getElementById('admAuditInfo').textContent = 'Page ' + (res.page + 1) + ' of ' + Math.max(1, res.totalPages) + ' (' + res.totalElements + ' events)';
            document.getElementById('admAuditPrev').disabled = res.first;
            document.getElementById('admAuditNext').disabled = res.last;
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        let t;
        document.getElementById('admAuditQuery').addEventListener('input', () => { clearTimeout(t); t = setTimeout(() => { page = 0; load(); }, 250); });
        ['admAuditResult', 'admAuditFrom', 'admAuditTo'].forEach(id => document.getElementById(id).addEventListener('change', () => { page = 0; load(); }));
        document.getElementById('admAuditPrev').addEventListener('click', () => { if (page > 0) { page--; load(); } });
        document.getElementById('admAuditNext').addEventListener('click', () => { page++; load(); });
    });
})();
