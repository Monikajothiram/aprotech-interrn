(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, refreshIcons, uploadFileWithProgress, openPreviewModal } = window.SmartVault;

    let storageChart, categoryChart, weeklyChart;
    let lastData = null;

    function chartColors() {
        const isDark = document.documentElement.getAttribute('data-theme') === 'dark';
        return {
            text: isDark ? '#CBD5E1' : '#475569',
            grid: isDark ? 'rgba(255,255,255,0.08)' : 'rgba(15,23,42,0.07)'
        };
    }

    async function loadDashboard() {
        try {
            const data = await apiFetch('/api/dashboard');
            lastData = data;
            renderStats(data);
            renderCharts(data);
            renderRecentDocs(data.recentDocuments || []);
            renderActivity(data.recentActivities || []);
        } catch (err) {
            showToast(err.message || 'Failed to load dashboard.', 'danger');
        }
    }

    function renderStats(d) {
        document.getElementById('statTotalDocs').textContent = d.totalDocuments;
        document.getElementById('statRecentUploads').textContent = d.recentUploadsCount;
        document.getElementById('statTotalFolders').textContent = d.totalFolders;
        document.getElementById('statFavorites').textContent = d.favoriteCount;
        document.getElementById('statRecycle').textContent = d.recycleBinCount;
        document.getElementById('statShared').textContent = d.sharedByMeCount + d.sharedWithMeCount;
        document.getElementById('statSharedByMe').textContent = d.sharedByMeCount;
        document.getElementById('statSharedWithMe').textContent = d.sharedWithMeCount;
        document.getElementById('statRemaining').textContent = d.formattedRemaining;
        document.getElementById('statDownloads').textContent = d.recentDownloadsCount;

        document.getElementById('dashStorageSummary').textContent =
            d.formattedUsed + ' used of ' + d.formattedQuota + ' (' + d.usagePercentage + '%)';
        const bar = document.getElementById('dashStorageBar');
        bar.style.width = Math.min(100, d.usagePercentage) + '%';
        bar.className = 'progress-bar ' + (d.usagePercentage >= 90 ? 'bg-danger' : d.usagePercentage >= 75 ? 'bg-warning' : 'bg-primary');
    }

    function renderCharts(d) {
        const c = chartColors();
        if (storageChart) storageChart.destroy();
        if (categoryChart) categoryChart.destroy();
        if (weeklyChart) weeklyChart.destroy();

        storageChart = new Chart(document.getElementById('chartStorageDoughnut'), {
            type: 'doughnut',
            data: {
                labels: ['Used Storage', 'Remaining Quota'],
                datasets: [{
                    data: [d.usedBytes, d.remainingBytes],
                    backgroundColor: ['#2563EB', '#E2E8F0'],
                    borderWidth: 0
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '68%',
                plugins: {
                    legend: { position: 'bottom', labels: { color: c.text } }
                }
            }
        });

        const cats = d.categoryStats || [];
        categoryChart = new Chart(document.getElementById('chartCategories'), {
            type: 'doughnut',
            data: {
                labels: cats.length ? cats.map(x => x.label) : ['No Documents'],
                datasets: [{
                    data: cats.length ? cats.map(x => x.count) : [1],
                    backgroundColor: cats.length
                        ? ['#2563EB', '#059669', '#D97706', '#7C3AED', '#0284C7', '#DC2626']
                        : ['#CBD5E1'],
                    borderWidth: 0
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '60%',
                plugins: {
                    legend: { position: 'bottom', labels: { color: c.text, boxWidth: 12 } }
                }
            }
        });

        const weekly = d.weeklyUploads || [];
        weeklyChart = new Chart(document.getElementById('chartWeeklyUploads'), {
            type: 'bar',
            data: {
                labels: weekly.map(x => x.label),
                datasets: [{
                    label: 'Uploads',
                    data: weekly.map(x => x.count),
                    backgroundColor: '#2563EB',
                    borderRadius: 6
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: { legend: { display: false } },
                scales: {
                    y: { beginAtZero: true, ticks: { stepSize: 1, color: c.text }, grid: { color: c.grid } },
                    x: { ticks: { color: c.text }, grid: { display: false } }
                }
            }
        });
    }

    function renderRecentDocs(docs) {
        const tbody = document.getElementById('dashRecentDocsBody');
        if (!docs.length) {
            tbody.innerHTML = '<tr><td colspan="5" class="text-center py-4 text-muted">No documents uploaded yet. Use Quick Upload to secure your first file.</td></tr>';
            return;
        }
        tbody.innerHTML = docs.map(doc => {
            const ext = escapeHtml(doc.fileExtension);
            return '<tr>' +
                '<td><div class="d-flex align-items-center gap-2">' +
                '<span class="sv-file-icon ' + ext + '">' + ext + '</span>' +
                '<div class="min-w-0"><div class="fw-medium text-truncate" style="max-width:210px">' + escapeHtml(doc.title) + '</div>' +
                '<div class="text-muted small">v' + doc.currentVersionNumber + '</div></div></div></td>' +
                '<td><span class="sv-pill neutral">' + escapeHtml(doc.category) + '</span></td>' +
                '<td class="small">' + escapeHtml(doc.formattedSize) + '</td>' +
                '<td class="small text-muted">' + escapeHtml(formatDate(doc.createdAt)) + '</td>' +
                '<td class="text-end">' +
                '<button type="button" class="btn btn-sm btn-outline-secondary me-1 js-preview-doc" data-uuid="' + escapeHtml(doc.documentUuid) + '" data-title="' + escapeHtml(doc.title) + '" data-ext="' + ext + '" title="Preview"><i data-lucide="eye" style="width:14px;height:14px"></i></button>' +
                '<a href="/api/documents/' + encodeURIComponent(doc.documentUuid) + '/download" class="btn btn-sm btn-outline-primary" title="Download"><i data-lucide="download" style="width:14px;height:14px"></i></a>' +
                '</td></tr>';
        }).join('');
        tbody.querySelectorAll('.js-preview-doc').forEach(btn => {
            btn.addEventListener('click', () => openPreviewModal(btn.dataset.uuid, btn.dataset.title, btn.dataset.ext, true));
        });
        refreshIcons();
    }

    function renderActivity(logs) {
        const list = document.getElementById('dashActivityList');
        if (!logs.length) {
            list.innerHTML = '<div class="text-center py-4 text-muted small">No recent activity recorded yet.</div>';
            return;
        }
        list.innerHTML = logs.slice(0, 8).map(a => {
            const cls = a.result === 'SUCCESS' ? 'success' : 'danger';
            return '<div class="list-group-item px-3 py-2 bg-transparent" style="border-color:var(--sv-border)">' +
                '<div class="d-flex justify-content-between align-items-center gap-2">' +
                '<span class="sv-pill ' + cls + '" style="font-size:10px">' + escapeHtml(a.action.replace(/_/g, ' ')) + '</span>' +
                '<span class="text-muted" style="font-size:11px">' + escapeHtml(formatDate(a.createdAt)) + '</span></div>' +
                '<div class="small mt-1" style="color:var(--sv-text-secondary)">' + escapeHtml(a.description) + '</div></div>';
        }).join('');
    }

    function initQuickUpload() {
        const dropzone = document.getElementById('dashDropzone');
        const input = document.getElementById('dashFileInput');
        const selectedDiv = document.getElementById('dashSelectedFiles');
        const form = document.getElementById('dashUploadForm');
        const progressWrap = document.getElementById('dashUploadProgressWrap');
        const progressBar = document.getElementById('dashUploadProgressBar');
        const progressText = document.getElementById('dashUploadProgressText');

        const updateSelected = () => {
            const files = Array.from(input.files || []);
            selectedDiv.textContent = files.length ? files.map(f => f.name).join(', ') : '';
        };

        dropzone.addEventListener('click', () => input.click());
        input.addEventListener('change', updateSelected);
        dropzone.addEventListener('dragover', e => { e.preventDefault(); dropzone.classList.add('dragover'); });
        dropzone.addEventListener('dragleave', () => dropzone.classList.remove('dragover'));
        dropzone.addEventListener('drop', e => {
            e.preventDefault();
            dropzone.classList.remove('dragover');
            if (e.dataTransfer.files.length) {
                input.files = e.dataTransfer.files;
                updateSelected();
            }
        });

        form.addEventListener('submit', async e => {
            e.preventDefault();
            const files = Array.from(input.files || []);
            if (!files.length) {
                showToast('Please select at least one file.', 'warning');
                return;
            }
            const btn = document.getElementById('dashUploadBtn');
            btn.disabled = true;
            progressWrap.classList.remove('d-none');

            let successCount = 0;
            for (let i = 0; i < files.length; i++) {
                const fd = new FormData();
                fd.append('file', files[i]);
                progressText.textContent = 'Encrypting & uploading ' + (i + 1) + ' of ' + files.length + ': ' + files[i].name;
                try {
                    await uploadFileWithProgress('/api/documents', fd, pct => {
                        progressBar.style.width = pct + '%';
                    });
                    successCount++;
                } catch (err) {
                    showToast(files[i].name + ': ' + err.message, 'danger');
                }
            }
            btn.disabled = false;
            progressWrap.classList.add('d-none');
            progressBar.style.width = '0%';
            if (successCount > 0) {
                showToast(successCount + ' file(s) encrypted and uploaded successfully.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('dashUploadModal')).hide();
                form.reset();
                selectedDiv.textContent = '';
                loadDashboard();
            }
        });
    }

    function initQuickFolder() {
        const form = document.getElementById('dashFolderForm');
        form.addEventListener('submit', async e => {
            e.preventDefault();
            const name = document.getElementById('dashFolderName').value.trim();
            try {
                await apiFetch('/api/folders', { method: 'POST', body: JSON.stringify({ name }) });
                showToast('Folder created.', 'success');
                bootstrap.Modal.getInstance(document.getElementById('dashFolderModal')).hide();
                form.reset();
                loadDashboard();
            } catch (err) {
                showToast(err.message, 'danger');
            }
        });
    }

    window.addEventListener('sv-theme-changed', () => { if (lastData) renderCharts(lastData); });

    document.addEventListener('DOMContentLoaded', () => {
        loadDashboard();
        initQuickUpload();
        initQuickFolder();
    });
})();
