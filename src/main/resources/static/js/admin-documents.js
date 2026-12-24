(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast } = window.SmartVault;

    async function load() {
        const q = document.getElementById('admDocSearch').value.trim();
        const url = '/api/admin/documents/metadata?size=50' + (q ? '&query=' + encodeURIComponent(q) : '');
        const tbody = document.getElementById('admDocsBody');
        try {
            const res = await apiFetch(url);
            const docs = res.content || [];
            if (!docs.length) {
                tbody.innerHTML = '<tr><td colspan="7" class="text-center py-4 text-muted">No documents found.</td></tr>';
                return;
            }
            tbody.innerHTML = docs.map(d =>
                '<tr>' +
                '<td><div class="fw-medium">' + escapeHtml(d.title) + '</div><div class="small text-muted">' + escapeHtml(d.originalFilename) + '</div></td>' +
                '<td class="small">' + escapeHtml(d.ownerEmail) + '</td>' +
                '<td><span class="sv-pill neutral">' + escapeHtml(d.category) + '</span></td>' +
                '<td class="small">v' + d.currentVersionNumber + '</td>' +
                '<td class="small">' + escapeHtml(d.formattedTotalSize) + '</td>' +
                '<td><span class="sv-pill ' + (d.deleted ? 'danger' : 'success') + '">' + (d.deleted ? 'Deleted' : 'Active') + '</span></td>' +
                '<td class="small text-muted">' + escapeHtml(formatDate(d.createdAt)) + '</td></tr>'
            ).join('');
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        let t;
        document.getElementById('admDocSearch').addEventListener('input', () => { clearTimeout(t); t = setTimeout(load, 250); });
    });
})();
