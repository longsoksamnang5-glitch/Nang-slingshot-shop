document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll("[data-password-toggle]").forEach(function (button) {
        button.addEventListener("click", function () {
            var input = document.getElementById(button.dataset.passwordToggle);
            if (!input) return;
            var visible = input.type === "password";
            input.type = visible ? "text" : "password";
            button.setAttribute("aria-pressed", String(visible));
            button.setAttribute("aria-label", visible ? "Hide password" : "Show password");
            button.innerHTML = '<i class="fa-solid ' + (visible ? "fa-eye-slash" : "fa-eye")
                + '" aria-hidden="true"></i>';
        });
    });

    document.querySelectorAll("form").forEach(function (form) {
        form.addEventListener("submit", function () {
            var button = form.querySelector(".auth-submit");
            if (!button) return;
            button.disabled = true;
            var label = button.querySelector(".auth-submit-label");
            var loading = button.querySelector(".auth-submit-loading");
            if (label) label.classList.add("d-none");
            if (loading) loading.classList.remove("d-none");
        });
    });

});
