(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, confirmAction, refreshIcons } = window.SmartVault;

    async function loadBin() {
        try {
            const data = await apiFetch('/api/recycle-bin');
            const docs = data.documents || [];
            const folders = data.folders || [];

            const dBody = document.getElementById('binDocsBody');
            if (!docs.length) {
                dBody.innerHTML = '<tr><td colspan="4" class="text-center py-4 text-muted">No deleted documents.</td></tr>';
            } else {
                dBody.innerHTML = docs.map(d =>
                    '<tr>' +
                    '<td class="fw-medium">' + escapeHtml(d.title) + ' <span class="text-muted small">(' + escapeHtml(d.originalFilename) + ')</span></td>' +
                    '<td class="small">' + escapeHtml(d.formattedTotalSize) + '</td>' +
                    '<td class="small text-muted">' + escapeHtml(formatDate(d.deletedAt)) + '</td>' +
                    '<td class="text-end text-nowrap">' +
                    '<button class="btn btn-sm btn-outline-success me-1 js-restore-doc" data-uuid="' + escapeHtml(d.documentUuid) + '">Restore</button>' +
                    '<button class="btn btn-sm btn-outline-danger js-perm-doc" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '">Delete Permanently</button>' +
                    '</td></tr>'
                ).join('');
            }

            const fBody = document.getElementById('binFoldersBody');
            if (!folders.length) {
                fBody.innerHTML = '<tr><td colspan="3" class="text-center py-4 text-muted">No deleted folders.</td></tr>';
            } else {
                fBody.innerHTML = folders.map(f =>
                    '<tr>' +
                    '<td class="fw-medium"><i data-lucide="folder" style="width:16px;height:16px;color:#D97706" class="me-2"></i>' + escapeHtml(f.name) + '</td>' +
                    '<td class="small text-muted">' + escapeHtml(formatDate(f.deletedAt)) + '</td>' +
                    '<td class="text-end text-nowrap">' +
                    '<button class="btn btn-sm btn-outline-success me-1 js-restore-folder" data-uuid="' + escapeHtml(f.folderUuid) + '">Restore</button>' +
                    '<button class="btn btn-sm btn-outline-danger js-perm-folder" data-uuid="' + escapeHtml(f.folderUuid) + '" data-name="' + escapeHtml(f.name) + '">Delete Permanently</button>' +
                    '</td></tr>'
                ).join('');
            }

            dBody.querySelectorAll('.js-restore-doc').forEach(b => b.addEventListener('click', async () => {
                await apiFetch('/api/recycle-bin/documents/' + encodeURIComponent(b.dataset.uuid) + '/restore', { method: 'POST' });
                showToast('Document restored.', 'success'); loadBin();
            }));
            dBody.querySelectorAll('.js-perm-doc').forEach(b => b.addEventListener('click', async () => {
                const ok = await confirmAction({
                    title: 'Permanently Delete Document',
                    message: 'Permanently delete "' + b.dataset.title + '" and all encrypted versions? This cannot be undone.',
                    confirmText: 'Delete Permanently', confirmClass: 'btn-danger'
                });
                if (!ok) return;
                await apiFetch('/api/recycle-bin/documents/' + encodeURIComponent(b.dataset.uuid), { method: 'DELETE' });
                showToast('Document permanently deleted.', 'success'); loadBin();
            }));
            fBody.querySelectorAll('.js-restore-folder').forEach(b => b.addEventListener('click', async () => {
                await apiFetch('/api/recycle-bin/folders/' + encodeURIComponent(b.dataset.uuid) + '/restore', { method: 'POST' });
                showToast('Folder restored.', 'success'); loadBin();
            }));
            fBody.querySelectorAll('.js-perm-folder').forEach(b => b.addEventListener('click', async () => {
                const ok = await confirmAction({
                    title: 'Permanently Delete Folder',
                    message: 'Permanently delete folder "' + b.dataset.name + '" and all its contents? This cannot be undone.',
                    confirmText: 'Delete Permanently', confirmClass: 'btn-danger'
                });
                if (!ok) return;
                await apiFetch('/api/recycle-bin/folders/' + encodeURIComponent(b.dataset.uuid), { method: 'DELETE' });
                showToast('Folder permanently deleted.', 'success'); loadBin();
            }));
            refreshIcons();
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        loadBin();
        document.getElementById('emptyBinBtn').addEventListener('click', async () => {
            const ok = await confirmAction({
                title: 'Empty Recycle Bin',
                message: 'Permanently delete ALL documents in your Recycle Bin? This action cannot be undone.',
                confirmText: 'Empty Bin', confirmClass: 'btn-danger'
            });
            if (!ok) return;
            const res = await apiFetch('/api/recycle-bin/empty', { method: 'DELETE' });
            showToast('Removed ' + (res.deletedDocuments || 0) + ' document(s).', 'success');
            loadBin();
        });
    });
})();
