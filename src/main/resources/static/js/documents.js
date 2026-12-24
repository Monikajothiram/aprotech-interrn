(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, confirmAction, refreshIcons, uploadFileWithProgress, openPreviewModal } = window.SmartVault;

    const state = {
        folderUuid: document.getElementById('docInitialFolder')?.value || '',
        page: 0,
        size: 12,
        view: 'list',
        query: document.getElementById('docInitialQuery')?.value || '',
        category: '',
        fromDate: '',
        toDate: '',
        sortBy: 'createdAt',
        sortDir: 'desc',
        favoriteOnly: document.body.dataset.favoriteOnly === 'true'
    };

    async function loadAll() {
        await Promise.all([loadBreadcrumb(), loadSubfolders(), loadDocuments()]);
    }

    async function loadBreadcrumb() {
        const bc = document.getElementById('docBreadcrumb');
        if (!bc) return;
        let html = '<li class="breadcrumb-item"><a href="#" data-folder="">Root</a></li>';
        if (state.folderUuid) {
            try {
                const trail = await apiFetch('/api/folders/' + encodeURIComponent(state.folderUuid) + '/breadcrumb');
                trail.forEach((f, idx) => {
                    if (idx === trail.length - 1) {
                        html += '<li class="breadcrumb-item active" aria-current="page">' + escapeHtml(f.name) + '</li>';
                    } else {
                        html += '<li class="breadcrumb-item"><a href="#" data-folder="' + escapeHtml(f.folderUuid) + '">' + escapeHtml(f.name) + '</a></li>';
                    }
                });
            } catch (_) {}
        }
        bc.innerHTML = html;
        bc.querySelectorAll('a[data-folder]').forEach(a => {
            a.addEventListener('click', e => {
                e.preventDefault();
                state.folderUuid = a.dataset.folder;
                state.page = 0;
                loadAll();
            });
        });
    }

    async function loadSubfolders() {
        const sec = document.getElementById('docFoldersSection');
        const list = document.getElementById('docFoldersList');
        if (!sec || !list || state.favoriteOnly) return;
        if (state.query || state.category || state.fromDate || state.toDate) {
            sec.classList.add('d-none');
            return;
        }
        try {
            const url = state.folderUuid ? '/api/folders?parentUuid=' + encodeURIComponent(state.folderUuid) : '/api/folders';
            const folders = await apiFetch(url);
            if (!folders.length) {
                sec.classList.add('d-none');
                return;
            }
            sec.classList.remove('d-none');
            list.innerHTML = folders.map(f =>
                '<div class="col-sm-6 col-md-4 col-lg-3">' +
                '<div class="sv-folder-chip js-open-folder" data-uuid="' + escapeHtml(f.folderUuid) + '">' +
                '<i data-lucide="folder" style="width:18px;height:18px;color:#D97706;flex-shrink:0"></i>' +
                '<span class="text-truncate fw-medium small">' + escapeHtml(f.name) + '</span>' +
                '</div></div>'
            ).join('');
            list.querySelectorAll('.js-open-folder').forEach(el => {
                el.addEventListener('click', () => {
                    state.folderUuid = el.dataset.uuid;
                    state.page = 0;
                    loadAll();
                });
            });
            refreshIcons();
        } catch (_) {
            sec.classList.add('d-none');
        }
    }

    async function loadDocuments() {
        const params = new URLSearchParams();
        params.set('page', state.page);
        params.set('size', state.size);
        params.set('sortBy', state.sortBy);
        params.set('sortDir', state.sortDir);
        if (state.favoriteOnly) {
            params.set('favorite', 'true');
        } else if (state.folderUuid) {
            params.set('folderUuid', state.folderUuid);
        } else if (!state.query && !state.category && !state.fromDate && !state.toDate) {
            params.set('rootOnly', 'true');
        }
        if (state.query) params.set('query', state.query);
        if (state.category) params.set('category', state.category);
        if (state.fromDate) params.set('fromDate', state.fromDate);
        if (state.toDate) params.set('toDate', state.toDate);

        try {
            const data = await apiFetch('/api/documents?' + params.toString());
            renderDocuments(data);
        } catch (err) {
            showToast(err.message, 'danger');
        }
    }

    function renderDocuments(page) {
        const docs = page.content || [];
        const tbody = document.getElementById('docTableBody');
        const grid = document.getElementById('docGridContainer');

        if (!docs.length) {
            const emptyHtml = '<div class="sv-empty-state"><div class="sv-empty-icon"><i data-lucide="folder-open"></i></div>' +
                '<h6 class="fw-semibold">No documents found</h6><p class="small mb-0">Upload a file or adjust your filters to see documents here.</p></div>';
            if (tbody) tbody.innerHTML = '<tr><td colspan="6">' + emptyHtml + '</td></tr>';
            if (grid) grid.innerHTML = '<div class="col-12">' + emptyHtml + '</div>';
        } else {
            if (tbody) {
                tbody.innerHTML = docs.map(d => buildTableRow(d)).join('');
            }
            if (grid) {
                grid.innerHTML = docs.map(d => buildGridCard(d)).join('');
            }
        }

        document.getElementById('docPageInfo').textContent =
            page.totalElements === 0 ? '0 documents'
                : 'Page ' + (page.page + 1) + ' of ' + Math.max(1, page.totalPages) + ' (' + page.totalElements + ' total)';
        document.getElementById('docPrevPage').disabled = page.first;
        document.getElementById('docNextPage').disabled = page.last;

        bindDocActions();
        refreshIcons();
    }

    function buildTableRow(d) {
        const ext = escapeHtml(d.fileExtension);
        const favIcon = d.favorite ? 'star' : 'star';
        const favStyle = d.favorite ? 'color:#D97706;fill:#D97706' : '';
        return '<tr>' +
            '<td><div class="d-flex align-items-center gap-2">' +
            '<span class="sv-file-icon ' + ext + '">' + ext + '</span>' +
            '<div class="min-w-0">' +
            '<div class="fw-medium text-truncate" style="max-width:260px">' + escapeHtml(d.title) + '</div>' +
            '<div class="text-muted" style="font-size:11.5px">' + escapeHtml(d.originalFilename) + '</div>' +
            '</div></div></td>' +
            '<td><span class="sv-pill neutral">' + escapeHtml(d.category) + '</span></td>' +
            '<td><span class="sv-pill primary">v' + d.currentVersionNumber + '</span></td>' +
            '<td class="small">' + escapeHtml(d.formattedSize) + '</td>' +
            '<td class="small text-muted">' + escapeHtml(formatDate(d.updatedAt)) + '</td>' +
            '<td class="text-end text-nowrap">' +
            '<button class="btn btn-sm btn-link p-1 me-1 js-fav" data-uuid="' + escapeHtml(d.documentUuid) + '" title="Toggle favorite"><i data-lucide="' + favIcon + '" style="width:15px;height:15px;' + favStyle + '"></i></button>' +
            '<button class="btn btn-sm btn-outline-secondary me-1 js-preview" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '" data-ext="' + ext + '" title="Preview"><i data-lucide="eye" style="width:14px;height:14px"></i></button>' +
            '<a class="btn btn-sm btn-outline-primary me-1" href="/api/documents/' + encodeURIComponent(d.documentUuid) + '/download" title="Download"><i data-lucide="download" style="width:14px;height:14px"></i></a>' +
            '<div class="btn-group"><button class="btn btn-sm btn-outline-secondary dropdown-toggle" data-bs-toggle="dropdown" aria-label="More actions"><i data-lucide="more-vertical" style="width:14px;height:14px"></i></button>' +
            '<ul class="dropdown-menu dropdown-menu-end shadow-sm">' +
            '<li><button class="dropdown-item js-share" data-uuid="' + escapeHtml(d.documentUuid) + '"><i data-lucide="share-2" style="width:14px;height:14px" class="me-2"></i>Share &amp; Permissions</button></li>' +
            '<li><button class="dropdown-item js-versions" data-uuid="' + escapeHtml(d.documentUuid) + '"><i data-lucide="history" style="width:14px;height:14px" class="me-2"></i>Version History</button></li>' +
            '<li><button class="dropdown-item js-rename" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '"><i data-lucide="pencil" style="width:14px;height:14px" class="me-2"></i>Rename</button></li>' +
            '<li><button class="dropdown-item js-move" data-uuid="' + escapeHtml(d.documentUuid) + '"><i data-lucide="folder-input" style="width:14px;height:14px" class="me-2"></i>Move</button></li>' +
            '<li><hr class="dropdown-divider"/></li>' +
            '<li><button class="dropdown-item text-danger js-delete" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '"><i data-lucide="trash-2" style="width:14px;height:14px" class="me-2"></i>Move to Recycle Bin</button></li>' +
            '</ul></div></td></tr>';
    }

    function buildGridCard(d) {
        const ext = escapeHtml(d.fileExtension);
        const favStyle = d.favorite ? 'color:#D97706;fill:#D97706' : '';
        return '<div class="col-sm-6 col-md-4 col-xl-3"><div class="sv-doc-grid-card">' +
            '<div class="d-flex justify-content-between align-items-start mb-3">' +
            '<span class="sv-file-icon ' + ext + '" style="width:42px;height:42px;font-size:12px">' + ext + '</span>' +
            '<button class="btn btn-sm btn-link p-0 js-fav" data-uuid="' + escapeHtml(d.documentUuid) + '"><i data-lucide="star" style="width:16px;height:16px;' + favStyle + '"></i></button>' +
            '</div>' +
            '<div class="fw-semibold text-truncate mb-1" title="' + escapeHtml(d.title) + '">' + escapeHtml(d.title) + '</div>' +
            '<div class="small text-muted mb-3">' + escapeHtml(d.formattedSize) + ' &bull; v' + d.currentVersionNumber + '</div>' +
            '<div class="mt-auto d-flex gap-1">' +
            '<button class="btn btn-sm btn-outline-secondary flex-grow-1 js-preview" data-uuid="' + escapeHtml(d.documentUuid) + '" data-title="' + escapeHtml(d.title) + '" data-ext="' + ext + '">Preview</button>' +
            '<a class="btn btn-sm btn-primary" href="/api/documents/' + encodeURIComponent(d.documentUuid) + '/download" title="Download"><i data-lucide="download" style="width:14px;height:14px"></i></a>' +
            '<button class="btn btn-sm btn-outline-secondary js-share" data-uuid="' + escapeHtml(d.documentUuid) + '" title="Share"><i data-lucide="share-2" style="width:14px;height:14px"></i></button>' +
            '</div></div></div>';
    }

    function bindDocActions() {
        document.querySelectorAll('.js-fav').forEach(btn => {
            btn.addEventListener('click', async () => {
                try {
                    await apiFetch('/api/documents/' + encodeURIComponent(btn.dataset.uuid) + '/favorite', { method: 'PUT' });
                    loadDocuments();
                } catch (err) { showToast(err.message, 'danger'); }
            });
        });
        document.querySelectorAll('.js-preview').forEach(btn => {
            btn.addEventListener('click', () => openPreviewModal(btn.dataset.uuid, btn.dataset.title, btn.dataset.ext, true));
        });
        document.querySelectorAll('.js-rename').forEach(btn => {
            btn.addEventListener('click', () => {
                document.getElementById('renameDocUuid').value = btn.dataset.uuid;
                document.getElementById('renameDocTitle').value = btn.dataset.title;
                bootstrap.Modal.getOrCreateInstance(document.getElementById('renameDocModal')).show();
            });
        });
        document.querySelectorAll('.js-move').forEach(btn => {
            btn.addEventListener('click', async () => {
                document.getElementById('moveDocUuid').value = btn.dataset.uuid;
                const sel = document.getElementById('moveFolderSelect');
                const folders = await apiFetch('/api/folders?all=true');
                sel.innerHTML = '<option value="">Root (Top Level)</option>' +
                    folders.map(f => '<option value="' + escapeHtml(f.folderUuid) + '">' + escapeHtml(f.name) + '</option>').join('');
                bootstrap.Modal.getOrCreateInstance(document.getElementById('moveDocModal')).show();
            });
        });
        document.querySelectorAll('.js-share').forEach(btn => {
            btn.addEventListener('click', () => openShareModal(btn.dataset.uuid));
        });
        document.querySelectorAll('.js-versions').forEach(btn => {
            btn.addEventListener('click', () => openVersionsModal(btn.dataset.uuid));
        });
        document.querySelectorAll('.js-delete').forEach(btn => {
            btn.addEventListener('click', async () => {
                const ok = await confirmAction({
                    title: 'Move to Recycle Bin',
                    message: 'Move "' + btn.dataset.title + '" to Recycle Bin? It will still count toward storage until permanently deleted.',
                    confirmText: 'Move to Bin',
                    confirmClass: 'btn-danger'
                });
                if (!ok) return;
                try {
                    await apiFetch('/api/documents/' + encodeURIComponent(btn.dataset.uuid), { method: 'DELETE' });
                    showToast('Document moved to Recycle Bin.', 'success');
                    loadDocuments();
                } catch (err) { showToast(err.message, 'danger'); }
            });
        });
    }

    async function openShareModal(docUuid) {
        document.getElementById('shareDocUuid').value = docUuid;
        document.getElementById('shareLookupStatus').textContent = '';
        bootstrap.Modal.getOrCreateInstance(document.getElementById('shareDocModal')).show();
        await loadShareList(docUuid);
    }

    async function loadShareList(docUuid) {
        const div = document.getElementById('shareCurrentList');
        try {
            const items = await apiFetch('/api/shares/document/' + encodeURIComponent(docUuid));
            if (!items.length) {
                div.innerHTML = '<div class="text-muted small">Not currently shared with anyone.</div>';
                return;
            }
            div.innerHTML = items.map(p => {
                const statusBadge = p.revoked ? '<span class="sv-pill danger">Revoked</span>'
                    : p.expired ? '<span class="sv-pill warning">Expired</span>'
                    : '<span class="sv-pill success">' + escapeHtml(p.permissionType) + '</span>';
                return '<div class="d-flex flex-wrap justify-content-between align-items-center gap-2 py-2 border-bottom">' +
                    '<div><div class="fw-medium">' + escapeHtml(p.sharedWithName) + ' <span class="text-muted">(' + escapeHtml(p.sharedWithEmail) + ')</span></div>' +
                    '<div class="small text-muted">' + statusBadge + (p.expiresAt ? ' &bull; Expires ' + escapeHtml(formatDate(p.expiresAt)) : ' &bull; No expiration') + '</div></div>' +
                    (!p.revoked ? '<button class="btn btn-sm btn-outline-danger js-revoke-share" data-puuid="' + escapeHtml(p.permissionUuid) + '">Revoke</button>' : '') +
                    '</div>';
            }).join('');
            div.querySelectorAll('.js-revoke-share').forEach(btn => {
                btn.addEventListener('click', async () => {
                    try {
                        await apiFetch('/api/shares/' + encodeURIComponent(btn.dataset.puuid), { method: 'DELETE' });
                        showToast('Access revoked.', 'success');
                        loadShareList(docUuid);
                    } catch (err) { showToast(err.message, 'danger'); }
                });
            });
        } catch (err) {
            div.innerHTML = '<div class="text-danger small">' + escapeHtml(err.message) + '</div>';
        }
    }

    async function openVersionsModal(docUuid) {
        document.getElementById('verDocUuid').value = docUuid;
        bootstrap.Modal.getOrCreateInstance(document.getElementById('versionsModal')).show();
        await loadVersionsList(docUuid);
    }

    async function loadVersionsList(docUuid) {
        const div = document.getElementById('versionsList');
        try {
            const versions = await apiFetch('/api/documents/' + encodeURIComponent(docUuid) + '/versions');
            div.innerHTML = versions.map((v, idx) =>
                '<div class="p-3 mb-2 rounded border" style="border-color:var(--sv-border)">' +
                '<div class="d-flex flex-wrap justify-content-between align-items-start gap-2">' +
                '<div>' +
                '<span class="sv-pill ' + (idx === 0 ? 'primary' : 'neutral') + ' me-1">v' + v.versionNumber + (idx === 0 ? ' Current' : '') + '</span>' +
                '<strong class="small">' + escapeHtml(v.originalFilename) + '</strong>' +
                '<div class="small text-muted mt-1">' + escapeHtml(v.formattedSize) + ' &bull; ' + escapeHtml(formatDate(v.createdAt)) + ' &bull; Key: ' + escapeHtml(v.masterKeyVersion) + '</div>' +
                '<div class="small mt-1">' + escapeHtml(v.changeDescription || '') + '</div>' +
                '<div class="sv-hash-mono text-muted mt-1">SHA-256: ' + escapeHtml(v.sha256Checksum) + '</div>' +
                '</div>' +
                '<div class="d-flex gap-1">' +
                '<a class="btn btn-sm btn-outline-primary" href="/api/documents/' + encodeURIComponent(docUuid) + '/versions/' + v.versionNumber + '/download" title="Download version"><i data-lucide="download" style="width:14px;height:14px"></i></a>' +
                (idx > 0 ? '<button class="btn btn-sm btn-outline-success js-restore-ver" data-ver="' + v.versionNumber + '">Restore</button>' : '') +
                '</div></div></div>'
            ).join('');
            div.querySelectorAll('.js-restore-ver').forEach(btn => {
                btn.addEventListener('click', async () => {
                    try {
                        await apiFetch('/api/documents/' + encodeURIComponent(docUuid) + '/versions/' + btn.dataset.ver + '/restore', { method: 'POST' });
                        showToast('Version v' + btn.dataset.ver + ' restored as new current version.', 'success');
                        loadVersionsList(docUuid);
                        loadDocuments();
                    } catch (err) { showToast(err.message, 'danger'); }
                });
            });
            refreshIcons();
        } catch (err) {
            div.innerHTML = '<div class="text-danger small">' + escapeHtml(err.message) + '</div>';
        }
    }

    function initForms() {
        // Upload form
        const drop = document.getElementById('docDropzone');
        const input = document.getElementById('docFileInput');
        const selectedList = document.getElementById('docSelectedList');
        const uploadForm = document.getElementById('uploadForm');
        if (drop && input && uploadForm) {
            const showFiles = () => {
                const files = Array.from(input.files || []);
                selectedList.innerHTML = files.map(f => '<div>&bull; ' + escapeHtml(f.name) + '</div>').join('');
            };
            drop.addEventListener('click', () => input.click());
            input.addEventListener('change', showFiles);
            drop.addEventListener('dragover', e => { e.preventDefault(); drop.classList.add('dragover'); });
            drop.addEventListener('dragleave', () => drop.classList.remove('dragover'));
            drop.addEventListener('drop', e => {
                e.preventDefault();
                drop.classList.remove('dragover');
                if (e.dataTransfer.files.length) {
                    input.files = e.dataTransfer.files;
                    showFiles();
                }
            });
            uploadForm.addEventListener('submit', async e => {
                e.preventDefault();
                const files = Array.from(input.files || []);
                if (!files.length) { showToast('Select at least one file.', 'warning'); return; }
                const btn = document.getElementById('docUploadSubmitBtn');
                const pWrap = document.getElementById('docUploadProgressWrap');
                const pBar = document.getElementById('docUploadProgressBar');
                const pText = document.getElementById('docUploadProgressText');
                btn.disabled = true;
                pWrap.classList.remove('d-none');

                const customTitle = document.getElementById('uploadTitleInput').value.trim();
                let ok = 0;
                for (let i = 0; i < files.length; i++) {
                    const fd = new FormData();
                    fd.append('file', files[i]);
                    if (state.folderUuid) fd.append('folderUuid', state.folderUuid);
                    if (files.length === 1 && customTitle) fd.append('title', customTitle);
                    pText.textContent = 'Encrypting & uploading ' + (i + 1) + '/' + files.length + ': ' + files[i].name;
                    try {
                        await uploadFileWithProgress('/api/documents', fd, pct => { pBar.style.width = pct + '%'; });
                        ok++;
                    } catch (err) { showToast(files[i].name + ': ' + err.message, 'danger'); }
                }
                btn.disabled = false;
                pWrap.classList.add('d-none');
                pBar.style.width = '0%';
                if (ok > 0) {
                    showToast(ok + ' document(s) encrypted and uploaded.', 'success');
                    bootstrap.Modal.getInstance(document.getElementById('uploadModal')).hide();
                    uploadForm.reset();
                    selectedList.innerHTML = '';
                    loadAll();
                }
            });
        }

        // Folder creation
        document.getElementById('newFolderForm')?.addEventListener('submit', async e => {
            e.preventDefault();
            const name = document.getElementById('newFolderName').value.trim();
            try {
                await apiFetch('/api/folders', {
                    method: 'POST',
                    body: JSON.stringify({ name, parentUuid: state.folderUuid || null })
                });
                showToast('Folder created.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('newFolderModal')).hide();
                e.target.reset();
                loadSubfolders();
            } catch (err) { showToast(err.message, 'danger'); }
        });

        // Rename
        document.getElementById('renameDocForm')?.addEventListener('submit', async e => {
            e.preventDefault();
            const uuid = document.getElementById('renameDocUuid').value;
            const title = document.getElementById('renameDocTitle').value.trim();
            try {
                await apiFetch('/api/documents/' + encodeURIComponent(uuid) + '/rename', {
                    method: 'PUT', body: JSON.stringify({ title })
                });
                showToast('Document renamed.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('renameDocModal')).hide();
                loadDocuments();
            } catch (err) { showToast(err.message, 'danger'); }
        });

        // Move
        document.getElementById('moveDocForm')?.addEventListener('submit', async e => {
            e.preventDefault();
            const uuid = document.getElementById('moveDocUuid').value;
            const targetFolderUuid = document.getElementById('moveFolderSelect').value || null;
            try {
                await apiFetch('/api/documents/' + encodeURIComponent(uuid) + '/move', {
                    method: 'PUT', body: JSON.stringify({ targetFolderUuid })
                });
                showToast('Document moved.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('moveDocModal')).hide();
                loadDocuments();
            } catch (err) { showToast(err.message, 'danger'); }
        });

        // Share lookup & submit
        document.getElementById('shareLookupBtn')?.addEventListener('click', async () => {
            const email = document.getElementById('shareEmailInput').value.trim();
            const status = document.getElementById('shareLookupStatus');
            if (!email) return;
            try {
                const user = await apiFetch('/api/users/lookup?email=' + encodeURIComponent(email));
                status.className = 'form-text text-success';
                status.textContent = 'Verified: ' + user.fullName;
            } catch (_) {
                status.className = 'form-text text-danger';
                status.textContent = 'No active user found with that exact email.';
            }
        });

        document.getElementById('shareDocForm')?.addEventListener('submit', async e => {
            e.preventDefault();
            const docUuid = document.getElementById('shareDocUuid').value;
            const email = document.getElementById('shareEmailInput').value.trim();
            const permissionType = document.getElementById('sharePermissionSelect').value;
            const expVal = document.getElementById('shareExpiresInput').value;
            const expiresAt = expVal ? new Date(expVal + ':00Z').toISOString() : null;
            try {
                await apiFetch('/api/shares/document/' + encodeURIComponent(docUuid), {
                    method: 'POST',
                    body: JSON.stringify({ recipientEmail: email, permissionType, expiresAt })
                });
                showToast('Document shared successfully.', 'success');
                document.getElementById('shareEmailInput').value = '';
                document.getElementById('shareLookupStatus').textContent = '';
                loadShareList(docUuid);
            } catch (err) { showToast(err.message, 'danger'); }
        });

        // Version upload
        document.getElementById('uploadVersionForm')?.addEventListener('submit', async e => {
            e.preventDefault();
            const docUuid = document.getElementById('verDocUuid').value;
            const fileInput = document.getElementById('verFileInput');
            if (!fileInput.files.length) return;
            const fd = new FormData();
            fd.append('file', fileInput.files[0]);
            const desc = document.getElementById('verChangeDesc').value.trim();
            if (desc) fd.append('changeDescription', desc);
            try {
                await uploadFileWithProgress('/api/documents/' + encodeURIComponent(docUuid) + '/versions', fd);
                showToast('New encrypted version uploaded.', 'success');
                e.target.reset();
                loadVersionsList(docUuid);
                loadDocuments();
            } catch (err) { showToast(err.message, 'danger'); }
        });
    }

    function initFilters() {
        const qInput = document.getElementById('filterQuery');
        if (qInput && state.query) qInput.value = state.query;
        let timer;
        qInput?.addEventListener('input', () => {
            clearTimeout(timer);
            timer = setTimeout(() => { state.query = qInput.value.trim(); state.page = 0; loadAll(); }, 250);
        });
        document.getElementById('filterCategory')?.addEventListener('change', e => { state.category = e.target.value; state.page = 0; loadAll(); });
        document.getElementById('filterFromDate')?.addEventListener('change', e => { state.fromDate = e.target.value; state.page = 0; loadAll(); });
        document.getElementById('filterToDate')?.addEventListener('change', e => { state.toDate = e.target.value; state.page = 0; loadAll(); });
        document.getElementById('filterSort')?.addEventListener('change', e => {
            const [by, dir] = e.target.value.split(':');
            state.sortBy = by; state.sortDir = dir; state.page = 0; loadDocuments();
        });
        document.getElementById('docPrevPage')?.addEventListener('click', () => { if (state.page > 0) { state.page--; loadDocuments(); } });
        document.getElementById('docNextPage')?.addEventListener('click', () => { state.page++; loadDocuments(); });

        const listBtn = document.getElementById('viewListBtn');
        const gridBtn = document.getElementById('viewGridBtn');
        listBtn?.addEventListener('click', () => {
            state.view = 'list';
            listBtn.classList.add('active'); gridBtn.classList.remove('active');
            document.getElementById('docListView').classList.remove('d-none');
            document.getElementById('docGridView').classList.add('d-none');
        });
        gridBtn?.addEventListener('click', () => {
            state.view = 'grid';
            gridBtn.classList.add('active'); listBtn.classList.remove('active');
            document.getElementById('docGridView').classList.remove('d-none');
            document.getElementById('docListView').classList.add('d-none');
        });
    }

    document.addEventListener('DOMContentLoaded', () => {
        initFilters();
        initForms();
        loadAll();
    });
})();
