(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast } = window.SmartVault;
    let page = 0;

    async function load() {
        try {
            const res = await apiFetch('/api/audit-logs/me?page=' + page + '&size=20');
            const tbody = document.getElementById('activityBody');
            const items = res.content || [];
            if (!items.length) {
                tbody.innerHTML = '<tr><td colspan="5" class="text-center py-5 text-muted">No activity recorded yet.</td></tr>';
            } else {
                tbody.innerHTML = items.map(a => {
                    const cls = a.result === 'SUCCESS' ? 'success' : 'danger';
                    return '<tr>' +
                        '<td class="small text-muted text-nowrap">' + escapeHtml(formatDate(a.createdAt)) + '</td>' +
                        '<td><span class="sv-pill neutral">' + escapeHtml(a.action.replace(/_/g, ' ')) + '</span></td>' +
                        '<td><span class="sv-pill ' + cls + '">' + escapeHtml(a.result) + '</span></td>' +
                        '<td class="small">' + escapeHtml(a.description) + '</td>' +
                        '<td class="small text-muted">' + escapeHtml(a.ipAddress || '—') + '</td></tr>';
                }).join('');
            }
            document.getElementById('actPageInfo').textContent = 'Page ' + (res.page + 1) + ' of ' + Math.max(1, res.totalPages) + ' (' + res.totalElements + ' events)';
            document.getElementById('actPrev').disabled = res.first;
            document.getElementById('actNext').disabled = res.last;
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        document.getElementById('actPrev').addEventListener('click', () => { if (page > 0) { page--; load(); } });
        document.getElementById('actNext').addEventListener('click', () => { page++; load(); });
    });
})();
