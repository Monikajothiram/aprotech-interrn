(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, confirmAction, refreshIcons } = window.SmartVault;

    async function loadFolders() {
        const tbody = document.getElementById('foldersTableBody');
        const parentSel = document.getElementById('fcParent');
        try {
            const folders = await apiFetch('/api/folders?all=true');
            parentSel.innerHTML = '<option value="">Root (Top Level)</option>' +
                folders.map(f => '<option value="' + escapeHtml(f.folderUuid) + '">' + escapeHtml(f.name) + '</option>').join('');

            if (!folders.length) {
                tbody.innerHTML = '<tr><td colspan="4" class="text-center py-5 text-muted">No folders created yet.</td></tr>';
                return;
            }
            tbody.innerHTML = folders.map(f =>
                '<tr>' +
                '<td><a href="/documents?folder=' + encodeURIComponent(f.folderUuid) + '" class="text-decoration-none fw-medium d-inline-flex align-items-center gap-2">' +
                '<i data-lucide="folder" style="width:17px;height:17px;color:#D97706"></i>' + escapeHtml(f.name) + '</a></td>' +
                '<td class="small text-muted">' + escapeHtml(f.parentName || 'Root') + '</td>' +
                '<td class="small text-muted">' + escapeHtml(formatDate(f.createdAt)) + '</td>' +
                '<td class="text-end text-nowrap">' +
                '<a class="btn btn-sm btn-outline-secondary me-1" href="/documents?folder=' + encodeURIComponent(f.folderUuid) + '">Open</a>' +
                '<button class="btn btn-sm btn-outline-primary me-1 js-rename-folder" data-uuid="' + escapeHtml(f.folderUuid) + '" data-name="' + escapeHtml(f.name) + '">Rename</button>' +
                '<button class="btn btn-sm btn-outline-danger js-del-folder" data-uuid="' + escapeHtml(f.folderUuid) + '" data-name="' + escapeHtml(f.name) + '">Delete</button>' +
                '</td></tr>'
            ).join('');

            tbody.querySelectorAll('.js-rename-folder').forEach(btn => {
                btn.addEventListener('click', () => {
                    document.getElementById('frUuid').value = btn.dataset.uuid;
                    document.getElementById('frName').value = btn.dataset.name;
                    bootstrap.Modal.getOrCreateInstance(document.getElementById('folderRenameModal')).show();
                });
            });
            tbody.querySelectorAll('.js-del-folder').forEach(btn => {
                btn.addEventListener('click', async () => {
                    const ok = await confirmAction({
                        title: 'Move Folder to Recycle Bin',
                        message: 'Move "' + btn.dataset.name + '" and all nested contents to Recycle Bin?',
                        confirmText: 'Move to Bin', confirmClass: 'btn-danger'
                    });
                    if (!ok) return;
                    try {
                        await apiFetch('/api/folders/' + encodeURIComponent(btn.dataset.uuid), { method: 'DELETE' });
                        showToast('Folder moved to Recycle Bin.', 'success');
                        loadFolders();
                    } catch (err) { showToast(err.message, 'danger'); }
                });
            });
            refreshIcons();
        } catch (err) {
            tbody.innerHTML = '<tr><td colspan="4" class="text-center py-4 text-danger">' + escapeHtml(err.message) + '</td></tr>';
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        loadFolders();
        document.getElementById('folderCreateForm').addEventListener('submit', async e => {
            e.preventDefault();
            const name = document.getElementById('fcName').value.trim();
            const parentUuid = document.getElementById('fcParent').value || null;
            try {
                await apiFetch('/api/folders', { method: 'POST', body: JSON.stringify({ name, parentUuid }) });
                showToast('Folder created.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('folderCreateModal')).hide();
                e.target.reset();
                loadFolders();
            } catch (err) { showToast(err.message, 'danger'); }
        });
        document.getElementById('folderRenameForm').addEventListener('submit', async e => {
            e.preventDefault();
            const uuid = document.getElementById('frUuid').value;
            const name = document.getElementById('frName').value.trim();
            try {
                await apiFetch('/api/folders/' + encodeURIComponent(uuid), { method: 'PUT', body: JSON.stringify({ name }) });
                showToast('Folder renamed.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('folderRenameModal')).hide();
                loadFolders();
            } catch (err) { showToast(err.message, 'danger'); }
        });
    });
})();
