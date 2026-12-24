(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, refreshIcons, openPreviewModal } = window.SmartVault;

    function renderList(elId, docs, dateField) {
        const tbody = document.getElementById(elId);
        if (!docs.length) {
            tbody.innerHTML = '<tr><td colspan="4" class="text-center py-4 text-muted">No files yet.</td></tr>';
            return;
        }
        tbody.innerHTML = docs.map(d => {
            const ext = escapeHtml(d.fileExtension);
            return '<tr>' +
                '<td><div class="d-flex align-items-center gap-2"><span class="sv-file-icon ' + ext + '">' + ext + '</span>' +
                '<span class="fw-medium text-truncate" style="max-width:190px">' + escapeHtml(d.title) + '</span></div></td>' +
                '<td class="small">' + escapeHtml(d.formattedSize) + '</td>' +
                '<td class="small text-muted">' + escapeHtml(formatDate(d[dateField])) + '</td>' +
                '<td class="text-end text-nowrap">' +
                '<button class="btn btn-sm btn-outline-secondary me-1 js-rec-prev" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '" data-ext="' + ext + '"><i data-lucide="eye" style="width:14px;height:14px"></i></button>' +
                '<a class="btn btn-sm btn-outline-primary" href="/api/documents/' + encodeURIComponent(d.documentUuid) + '/download"><i data-lucide="download" style="width:14px;height:14px"></i></a>' +
                '</td></tr>';
        }).join('');
        tbody.querySelectorAll('.js-rec-prev').forEach(btn => {
            btn.addEventListener('click', () => openPreviewModal(btn.dataset.uuid, btn.dataset.title, btn.dataset.ext, true));
        });
        refreshIcons();
    }

    document.addEventListener('DOMContentLoaded', async () => {
        const [uploaded, accessed] = await Promise.all([
            apiFetch('/api/documents/recent?type=uploaded'),
            apiFetch('/api/documents/recent?type=accessed')
        ]);
        renderList('recentUploadedBody', uploaded, 'createdAt');
        renderList('recentAccessedBody', accessed, 'lastAccessedAt');
    });
})();
