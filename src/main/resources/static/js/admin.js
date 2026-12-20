document.addEventListener('DOMContentLoaded', function () {

    // ----- Sidebar toggle (mobile) -----
    const sidebar = document.getElementById('sidebar');
    const backdrop = document.getElementById('sidebarBackdrop');
    const toggle = document.getElementById('sidebarToggle');

    function closeSidebar() {
        sidebar.classList.remove('open');
        backdrop.classList.remove('show');
    }
    if (toggle) {
        toggle.addEventListener('click', function () {
            sidebar.classList.toggle('open');
            backdrop.classList.toggle('show');
        });
    }
    if (backdrop) backdrop.addEventListener('click', closeSidebar);

    // ----- Toast notifications -----
    document.querySelectorAll('.toast').forEach(function (el) {
        new bootstrap.Toast(el, { delay: 4000 }).show();
    });

    // ----- Loading overlay -----
    const overlay = document.getElementById('loadingOverlay');
    function showLoading() { if (overlay) overlay.classList.add('show'); }

    // ----- SweetAlert confirmation: <form data-confirm="Are you sure?"> -----
    document.querySelectorAll('form[data-confirm]').forEach(function (form) {
        form.addEventListener('submit', function (e) {
            e.preventDefault();
            Swal.fire({
                title: 'Are you sure?',
                text: form.dataset.confirm,
                icon: 'warning',
                showCancelButton: true,
                confirmButtonText: 'Yes, continue',
                cancelButtonText: 'Cancel',
                confirmButtonColor: '#D4A017',
                cancelButtonColor: '#444a63',
                background: '#171A29',
                color: '#ffffff'
            }).then(function (result) {
                if (result.isConfirmed) {
                    showLoading();
                    form.submit();   // submit() does not fire the submit event again
                }
            });
        });
    });

    // ----- Loading indicator on normal forms -----
    document.querySelectorAll('form:not([data-confirm])').forEach(function (form) {
        form.addEventListener('submit', function () {
            if (form.checkValidity()) showLoading();
        });
    });
});