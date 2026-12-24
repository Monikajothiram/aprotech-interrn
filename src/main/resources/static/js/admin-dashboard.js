(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast } = window.SmartVault;
    let charts = [];
    let lastData = null;

    function colors() {
        const dark = document.documentElement.getAttribute('data-theme') === 'dark';
        return { text: dark ? '#CBD5E1' : '#475569', grid: dark ? 'rgba(255,255,255,0.08)' : 'rgba(15,23,42,0.07)' };
    }

    async function load() {
        try {
            const d = await apiFetch('/api/admin/dashboard');
            lastData = d;
            document.getElementById('admTotalUsers').textContent = d.totalUsers;
            document.getElementById('admActiveUsers').textContent = d.activeUsers;
            document.getElementById('admDisabledUsers').textContent = d.disabledUsers;
            document.getElementById('admTotalDocs').textContent = d.totalDocuments;
            document.getElementById('admDeletedDocs').textContent = d.deletedDocuments;
            document.getElementById('admStorageUsed').textContent = d.formattedTotalUsed;
            document.getElementById('admStorageQuota').textContent = d.formattedTotalQuota;
            document.getElementById('admFailed24').textContent = d.failedLoginsLast24h;
            document.getElementById('admFailed7d').textContent = d.failedLoginsLast7d;
            document.getElementById('admUnauth7d').textContent = d.unauthorizedAccessLast7d;

            renderCharts(d);

            const tbody = document.getElementById('admSecurityEventsBody');
            const ev = d.recentSecurityEvents || [];
            if (!ev.length) {
                tbody.innerHTML = '<tr><td colspan="4" class="text-center py-4 text-muted">No security events recorded.</td></tr>';
            } else {
                tbody.innerHTML = ev.slice(0, 10).map(a =>
                    '<tr>' +
                    '<td class="small text-muted text-nowrap">' + escapeHtml(formatDate(a.createdAt)) + '</td>' +
                    '<td class="small">' + escapeHtml(a.userEmail || 'anonymous') + '</td>' +
                    '<td><span class="sv-pill neutral">' + escapeHtml(a.action.replace(/_/g, ' ')) + '</span></td>' +
                    '<td><span class="sv-pill ' + (a.result === 'SUCCESS' ? 'success' : 'danger') + '">' + escapeHtml(a.result) + '</span></td></tr>'
                ).join('');
            }
        } catch (err) { showToast(err.message, 'danger'); }
    }

    function renderCharts(d) {
        charts.forEach(c => c.destroy());
        charts = [];
        const c = colors();

        charts.push(new Chart(document.getElementById('admUploadsChart'), {
            type: 'line',
            data: {
                labels: (d.dailyUploads || []).map(x => x.label),
                datasets: [{
                    label: 'Uploads',
                    data: (d.dailyUploads || []).map(x => x.count),
                    borderColor: '#2563EB', backgroundColor: 'rgba(37,99,235,0.12)',
                    fill: true, tension: 0.35
                }]
            },
            options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
                scales: { y: { beginAtZero: true, ticks: { stepSize: 1, color: c.text }, grid: { color: c.grid } },
                          x: { ticks: { color: c.text }, grid: { display: false } } } }
        }));

        charts.push(new Chart(document.getElementById('admFailedChart'), {
            type: 'bar',
            data: {
                labels: (d.dailyFailedLogins || []).map(x => x.label),
                datasets: [{
                    label: 'Failed Logins',
                    data: (d.dailyFailedLogins || []).map(x => x.count),
                    backgroundColor: '#DC2626', borderRadius: 6
                }]
            },
            options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
                scales: { y: { beginAtZero: true, ticks: { stepSize: 1, color: c.text }, grid: { color: c.grid } },
                          x: { ticks: { color: c.text }, grid: { display: false } } } }
        }));

        const us = d.userStorageDistribution || [];
        charts.push(new Chart(document.getElementById('admUserStorageChart'), {
            type: 'bar',
            data: {
                labels: us.map(x => x.fullName),
                datasets: [{
                    label: 'Used (MB)',
                    data: us.map(x => +(x.usedBytes / (1024 * 1024)).toFixed(2)),
                    backgroundColor: '#059669', borderRadius: 6
                }]
            },
            options: { indexAxis: 'y', responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } },
                scales: { x: { beginAtZero: true, ticks: { color: c.text }, grid: { color: c.grid } },
                          y: { ticks: { color: c.text }, grid: { display: false } } } }
        }));
    }

    window.addEventListener('sv-theme-changed', () => { if (lastData) renderCharts(lastData); });
    document.addEventListener('DOMContentLoaded', load);
})();
