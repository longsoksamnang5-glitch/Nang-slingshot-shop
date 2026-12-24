(function () {
    'use strict';

    var STORAGE_KEY = 'nang-theme';

    function getSavedTheme() {
        try {
            var saved = localStorage.getItem(STORAGE_KEY);
            return saved === 'light' || saved === 'dark' ? saved : null;
        } catch (e) {
            return null;
        }
    }

    function getInitialTheme() {
        return getSavedTheme() ||
            (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');
    }

    function applyTheme(theme, persist) {
        document.documentElement.setAttribute('data-theme', theme);

        var nav = document.querySelector('.shop-nav');
        if (nav) nav.setAttribute('data-bs-theme', theme);

        document.querySelectorAll('.theme-toggle').forEach(function (button) {
            var dark = theme === 'dark';
            var icon = button.querySelector('.theme-toggle-icon');
            button.setAttribute('aria-pressed', String(dark));
            button.setAttribute('aria-label', dark ? 'Switch to light theme' : 'Switch to dark theme');
            button.title = dark ? 'Switch to light theme' : 'Switch to dark theme';
            if (icon) {
                icon.className = 'theme-toggle-icon fa-solid ' + (dark ? 'fa-sun' : 'fa-moon');
            }
        });

        if (persist) {
            try {
                localStorage.setItem(STORAGE_KEY, theme);
            } catch (e) {}
        }

        window.dispatchEvent(new CustomEvent('nang-theme-change', { detail: { theme: theme } }));
    }

    var initialTheme = getInitialTheme();
    applyTheme(initialTheme, false);

    document.querySelectorAll('.theme-toggle').forEach(function (button) {
        button.addEventListener('click', function () {
            var next = document.documentElement.getAttribute('data-theme') === 'dark' ? 'light' : 'dark';
            applyTheme(next, true);
        });
    });

    window.ShopTheme = {
        getTheme: function () { return document.documentElement.getAttribute('data-theme') || 'light'; },
        setTheme: function (theme) {
            if (theme === 'light' || theme === 'dark') applyTheme(theme, true);
        }
    };
}());
