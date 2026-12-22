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
            if (form.hasAttribute("data-otp-form")) return;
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

    var passwordPanel = document.getElementById("passwordLoginPanel");
    var passwordToggle = document.getElementById("togglePasswordLogin");
    if (passwordPanel && passwordToggle) {
        var passwordPanelOpen = passwordPanel.dataset.open === "true";
        passwordToggle.setAttribute("aria-expanded", String(passwordPanelOpen));
        passwordToggle.textContent = passwordPanelOpen
            ? "Hide password sign-in"
            : "Use email/username and password instead";
        passwordToggle.addEventListener("click", function () {
            passwordPanelOpen = !passwordPanelOpen;
            passwordPanel.classList.toggle("d-none", !passwordPanelOpen);
            passwordToggle.setAttribute("aria-expanded", String(passwordPanelOpen));
            passwordToggle.textContent = passwordPanelOpen
                ? "Hide password sign-in"
                : "Use email/username and password instead";
        });
    }

    var sendCodeForm = document.getElementById("otpSendForm");
    var verifyCodeForm = document.getElementById("otpVerifyForm");
    var resendCodeForm = document.getElementById("otpResendForm");
    var emailStep = document.getElementById("otpEmailStep");
    var codeStep = document.getElementById("otpCodeStep");
    var feedback = document.getElementById("otpFeedback");
    var emailInput = document.getElementById("otpEmail");
    var emailLabel = document.getElementById("otpEmailLabel");
    var verifyEmailInput = document.getElementById("otpVerifyEmail");
    var resendEmailInput = document.getElementById("otpResendEmail");
    var codeInput = document.getElementById("otpCode");
    var resendButton = document.getElementById("resendCodeButton");
    var resendCountdown = document.getElementById("resendCountdown");
    var changeEmailButton = document.getElementById("changeOtpEmail");
    var resendTimer = null;

    function showOtpFeedback(message, kind) {
        if (!feedback) return;
        feedback.textContent = message;
        feedback.className = "alert py-2 alert-" + kind;
    }

    function hideOtpFeedback() {
        if (!feedback) return;
        feedback.textContent = "";
        feedback.className = "alert py-2 d-none";
    }

    function updateResendCountdown(seconds) {
        if (!resendButton || !resendCountdown) return;
        var availableAt = Date.now() + Math.max(0, seconds) * 1000;

        function update() {
            var remaining = Math.max(0, Math.ceil((availableAt - Date.now()) / 1000));
            resendButton.disabled = remaining > 0;
            resendCountdown.textContent = remaining > 0
                ? "Available in " + remaining + "s"
                : "You can request another code.";
            if (remaining === 0 && resendTimer !== null) {
                window.clearInterval(resendTimer);
                resendTimer = null;
            }
        }

        if (resendTimer !== null) window.clearInterval(resendTimer);
        update();
        if (seconds > 0) resendTimer = window.setInterval(update, 1000);
    }

    async function postOtpForm(form, onSuccess) {
        var submitButton = form.querySelector('button[type="submit"]');
        var label = submitButton ? submitButton.querySelector(".auth-submit-label") : null;
        var loading = submitButton ? submitButton.querySelector(".auth-submit-loading") : null;
        if (submitButton) submitButton.disabled = true;
        if (label) label.classList.add("d-none");
        if (loading) loading.classList.remove("d-none");

        try {
            var response = await fetch(form.action, {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    "Accept": "application/json",
                    "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8"
                },
                body: new URLSearchParams(new FormData(form)).toString()
            });
            var result;
            try {
                result = await response.json();
            } catch (parseError) {
                result = {};
            }
            if (!response.ok) {
                throw new Error(result.message || "The request could not be completed. Please try again.");
            }
            onSuccess(result);
        } catch (error) {
            showOtpFeedback(error.message || "Unable to connect. Please try again.", "danger");
        } finally {
            if (submitButton) {
                submitButton.disabled = form === resendCodeForm && resendTimer !== null;
            }
            if (label) label.classList.remove("d-none");
            if (loading) loading.classList.add("d-none");
        }
    }

    if (sendCodeForm && emailStep && codeStep) {
        sendCodeForm.addEventListener("submit", function (event) {
            event.preventDefault();
            postOtpForm(sendCodeForm, function (result) {
                var email = emailInput.value.trim();
                verifyEmailInput.value = email;
                resendEmailInput.value = email;
                emailLabel.textContent = email;
                emailStep.classList.add("d-none");
                codeStep.classList.remove("d-none");
                showOtpFeedback(result.message, "success");
                updateResendCountdown(result.retryAfterSeconds || 60);
                codeInput.focus();
            });
        });
    }

    if (verifyCodeForm) {
        verifyCodeForm.addEventListener("submit", function (event) {
            event.preventDefault();
            postOtpForm(verifyCodeForm, function (result) {
                window.location.assign(result.redirectUrl || "/");
            });
        });
    }

    if (resendCodeForm) {
        resendCodeForm.addEventListener("submit", function (event) {
            event.preventDefault();
            postOtpForm(resendCodeForm, function (result) {
                showOtpFeedback(result.message, "success");
                updateResendCountdown(result.retryAfterSeconds || 60);
            });
        });
    }

    if (changeEmailButton && emailStep && codeStep) {
        changeEmailButton.addEventListener("click", function () {
            codeStep.classList.add("d-none");
            emailStep.classList.remove("d-none");
            codeInput.value = "";
            if (resendTimer !== null) {
                window.clearInterval(resendTimer);
                resendTimer = null;
            }
            hideOtpFeedback();
            emailInput.focus();
        });
    }
});
