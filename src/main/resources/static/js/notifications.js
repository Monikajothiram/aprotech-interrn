(function () {
    "use strict";
    const { apiFetch, escapeHtml, formatDate, showToast, refreshNotificationBadge } = window.SmartVault;

    async function load() {
        const container = document.getElementById('notifList');
        try {
            const res = await apiFetch('/api/notifications?size=50');
            const items = res.content || [];
            if (!items.length) {
                container.innerHTML = '<div class="text-center py-5 text-muted">You have no notifications yet.</div>';
                return;
            }
            container.innerHTML = items.map(n =>
                '<div class="list-group-item px-4 py-3 d-flex flex-wrap justify-content-between align-items-start gap-3 ' + (n.read ? 'bg-transparent' : 'bg-light') + '" style="border-color:var(--sv-border)">' +
                '<div>' +
                '<div class="d-flex align-items-center gap-2 mb-1">' +
                '<span class="fw-semibold">' + escapeHtml(n.title) + '</span>' +
                (!n.read ? '<span class="sv-pill primary">Unread</span>' : '') +
                '</div>' +
                '<div class="small" style="color:var(--sv-text-secondary)">' + escapeHtml(n.message) + '</div>' +
                '<div class="text-muted mt-1" style="font-size:11.5px">' + escapeHtml(formatDate(n.createdAt)) + '</div>' +
                '</div>' +
                (!n.read ? '<button class="btn btn-sm btn-outline-secondary js-mark-read" data-uuid="' + escapeHtml(n.notificationUuid) + '">Mark read</button>' : '') +
                '</div>'
            ).join('');
            container.querySelectorAll('.js-mark-read').forEach(btn => {
                btn.addEventListener('click', async () => {
                    await apiFetch('/api/notifications/' + encodeURIComponent(btn.dataset.uuid) + '/read', { method: 'PUT' });
                    refreshNotificationBadge();
                    load();
                });
            });
        } catch (err) { showToast(err.message, 'danger'); }
    }

    document.addEventListener('DOMContentLoaded', () => {
        load();
        document.getElementById('markAllReadBtn').addEventListener('click', async () => {
            await apiFetch('/api/notifications/read-all', { method: 'PUT' });
            showToast('All notifications marked as read.', 'success');
            refreshNotificationBadge();
            load();
        });
    });
})();
