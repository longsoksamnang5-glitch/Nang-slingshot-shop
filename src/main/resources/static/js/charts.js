(function () {
    'use strict';

    if (typeof Chart === 'undefined') {
        return;
    }

    Chart.defaults.color = '#c9cbd6';
    Chart.defaults.borderColor = 'rgba(255, 255, 255, 0.08)';
    Chart.defaults.font.family = '"Segoe UI", system-ui, sans-serif';

    var GOLD = 'rgba(212, 160, 23, 0.85)';
    var GREEN = 'rgba(46, 204, 113, 0.85)';
    var RED = 'rgba(255, 107, 122, 0.85)';
    var PALETTE = ['#D4A017', '#4dabf7', '#2ecc71', '#ff6b7a', '#b197fc', '#ffa94d', '#63e6be', '#f783ac', '#adb5bd'];

    function money(value) {
        return '$' + Number(value).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    }

    function hasData() {
        for (var i = 0; i < arguments.length; i++) {
            var list = arguments[i] || [];
            for (var j = 0; j < list.length; j++) {
                if (Number(list[j]) !== 0) { return true; }
            }
        }
        return false;
    }

    /** Returns the drawing context, or shows a message and returns null when there is nothing to draw. */
    function context(id, hasAny) {
        var canvas = document.getElementById(id);
        if (!canvas) { return null; }
        if (!hasAny) {
            canvas.parentElement.innerHTML =
                '<div class="chart-empty"><i class="fa-regular fa-chart-bar me-2"></i>No data for this period</div>';
            return null;
        }
        return canvas.getContext('2d');
    }

    function moneyAxis() {
        return { beginAtZero: true, ticks: { callback: function (v) { return '$' + v; } } };
    }

    /** One series of money values as bars. */
    function bars(id, labels, values, label) {
        var ctx = context(id, Array.isArray(labels) && labels.length > 0);
        if (!ctx) { return; }
        new Chart(ctx, {
            type: 'bar',
            data: { labels: labels, datasets: [{ label: label, data: values, backgroundColor: GOLD, borderRadius: 4 }] },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: { display: false },
                    tooltip: { callbacks: { label: function (c) { return ' ' + label + ': ' + money(c.parsed.y); } } }
                },
                scales: {
                    x: { grid: { display: false }, ticks: { autoSkip: true, maxTicksLimit: 12, maxRotation: 0 } },
                    y: moneyAxis()
                }
            }
        });
    }

    /** Revenue and net profit side by side. Negative profit is drawn in red. */
    function revenueProfit(id, labels, revenue, profit) {
        var ctx = context(id, hasData(revenue, profit));
        if (!ctx) { return; }
        new Chart(ctx, {
            type: 'bar',
            data: {
                labels: labels,
                datasets: [
                    { label: 'Revenue', data: revenue, backgroundColor: GOLD, borderRadius: 4 },
                    {
                        label: 'Net profit', data: profit, borderRadius: 4,
                        backgroundColor: function (c) { return Number(c.raw) < 0 ? RED : GREEN; }
                    }
                ]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: { position: 'bottom' },
                    tooltip: { callbacks: { label: function (c) { return ' ' + c.dataset.label + ': ' + money(c.parsed.y); } } }
                },
                scales: { x: { grid: { display: false } }, y: moneyAxis() }
            }
        });
    }

    /** Whole numbers as horizontal bars (units sold per product). */
    function horizontalBars(id, labels, values, label) {
        var ctx = context(id, hasData(values));
        if (!ctx) { return; }
        new Chart(ctx, {
            type: 'bar',
            data: { labels: labels, datasets: [{ label: label, data: values, backgroundColor: GOLD, borderRadius: 4 }] },
            options: {
                indexAxis: 'y',
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: { display: false },
                    tooltip: { callbacks: { label: function (c) { return ' ' + c.parsed.x + ' ' + label.toLowerCase(); } } }
                },
                scales: { x: { beginAtZero: true, ticks: { precision: 0 } }, y: { grid: { display: false } } }
            }
        });
    }

    /** Share of a total. asMoney formats the tooltip as dollars, otherwise as a count. */
    function doughnut(id, labels, values, colors, asMoney) {
        var ctx = context(id, hasData(values));
        if (!ctx) { return; }
        new Chart(ctx, {
            type: 'doughnut',
            data: {
                labels: labels,
                datasets: [{ data: values, backgroundColor: colors || PALETTE, borderColor: '#171A29', borderWidth: 2 }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                cutout: '60%',
                plugins: {
                    legend: { position: 'bottom' },
                    tooltip: {
                        callbacks: {
                            label: function (c) {
                                return ' ' + c.label + ': ' + (asMoney ? money(c.parsed) : c.parsed);
                            }
                        }
                    }
                }
            }
        });
    }

    window.ShopCharts = {
        bars: bars,
        revenueProfit: revenueProfit,
        horizontalBars: horizontalBars,
        doughnut: doughnut
    };
})();