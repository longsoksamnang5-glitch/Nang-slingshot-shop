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

    var expiry = document.querySelector("[data-code-expiry]");
    if (expiry) {
        var countdown = expiry.querySelector("[data-countdown]");
        var expiresAt = Number(expiry.dataset.expiresAt);
        window.setInterval(function () {
            var seconds = Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000));
            if (countdown) {
                countdown.textContent = Math.floor(seconds / 60) + ":"
                    + String(seconds % 60).padStart(2, "0");
            }
            if (seconds === 0) {
                expiry.classList.add("text-warning");
                expiry.setAttribute("aria-label", "The code has expired");
            }
        }, 1000);
    }

    var resend = document.querySelector("[data-resend-button]");
    if (resend) {
        var resendInfo = document.querySelector("[data-resend-countdown]");
        var availableAt = Number(resend.dataset.availableAt);
        window.setInterval(function () {
            var seconds = Math.max(0, Math.ceil((availableAt - Date.now()) / 1000));
            resend.disabled = seconds > 0;
            if (resendInfo) {
                resendInfo.textContent = seconds > 0
                    ? "You can request another code in " + seconds + "s."
                    : "";
            }
        }, 1000);
    }
});
