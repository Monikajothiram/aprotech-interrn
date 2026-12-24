(function () {
    "use strict";
    const { apiFetch, showToast } = window.SmartVault;

    document.addEventListener('DOMContentLoaded', async () => {
        try {
            const me = await apiFetch('/api/users/me');
            document.getElementById('profEmail').value = me.email || '';
            document.getElementById('profName').value = me.fullName || '';
            document.getElementById('profTheme').value = me.theme || 'light';
            document.getElementById('profView').value = me.defaultView || 'list';
            document.getElementById('profItems').value = me.itemsPerPage || 20;
            document.getElementById('profTimezone').value = me.timezone || 'UTC';
        } catch (err) { showToast(err.message, 'danger'); }

        document.getElementById('profileForm').addEventListener('submit', async e => {
            e.preventDefault();
            try {
                const payload = {
                    fullName: document.getElementById('profName').value.trim(),
                    theme: document.getElementById('profTheme').value,
                    defaultView: document.getElementById('profView').value,
                    itemsPerPage: parseInt(document.getElementById('profItems').value, 10) || 20,
                    timezone: document.getElementById('profTimezone').value.trim() || 'UTC'
                };
                const updated = await apiFetch('/api/users/me', { method: 'PUT', body: JSON.stringify(payload) });
                document.documentElement.setAttribute('data-theme', updated.theme);
                showToast('Profile and preferences saved.', 'success');
            } catch (err) { showToast(err.message, 'danger'); }
        });

        document.getElementById('passwordForm').addEventListener('submit', async e => {
            e.preventDefault();
            try {
                await apiFetch('/api/users/me/password', {
                    method: 'POST',
                    body: JSON.stringify({
                        currentPassword: document.getElementById('pwCurrent').value,
                        newPassword: document.getElementById('pwNew').value,
                        confirmPassword: document.getElementById('pwConfirm').value
                    })
                });
                e.target.reset();
                showToast('Password updated successfully.', 'success');
            } catch (err) { showToast(err.message, 'danger'); }
        });
    });
})();
